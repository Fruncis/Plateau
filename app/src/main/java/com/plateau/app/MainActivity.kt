package com.plateau.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.Alignment
import com.plateau.app.ui.theme.Motion
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.plateau.app.domain.service.SharedContent
import com.plateau.app.domain.service.SharedContentExtractor
import com.plateau.app.notification.RotationNotifier
import com.plateau.app.work.RotationScheduler
import com.plateau.app.ui.components.BottomNavBar
import com.plateau.app.ui.discover.DiscoverScreen
import com.plateau.app.ui.discover.DiscoverViewModel
import com.plateau.app.ui.home.HomeScreen
import com.plateau.app.ui.home.HomeViewModel
import com.plateau.app.ui.importreview.ImportReviewRoute
import com.plateau.app.ui.importreview.ImportReviewViewModel
import com.plateau.app.ui.navigation.Destination
import com.plateau.app.ui.photo.PhotoScreen
import com.plateau.app.ui.photo.PhotoViewModel
import com.plateau.app.ui.plans.ImportEntryEvent
import com.plateau.app.ui.plans.ImportEntrySheet
import com.plateau.app.ui.plans.ImportEntryViewModel
import com.plateau.app.ui.plans.PlanEditorScreen
import com.plateau.app.ui.plans.GeneratorWizard
import com.plateau.app.ui.plans.GeneratorViewModel
import com.plateau.app.ui.plans.PlanEditorViewModel
import com.plateau.app.ui.plans.PlansActions
import com.plateau.app.ui.plans.PlansScreen
import com.plateau.app.ui.plans.PlansViewModel
import com.plateau.app.ui.progress.ProgressScreen
import com.plateau.app.ui.progress.GoalViewModel
import com.plateau.app.ui.components.GoalToggle
import com.plateau.app.ui.theme.Spacing
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.plateau.app.ui.profile.ProfileGateViewModel
import com.plateau.app.ui.profile.ProfileSetupScreen
import com.plateau.app.ui.profile.ProfileSetupViewModel
import com.plateau.app.ui.progress.ProgressViewModel
import com.plateau.app.ui.session.SessionScreen
import com.plateau.app.ui.session.SessionViewModel
import com.plateau.app.ui.theme.PlateauTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val shared = mutableStateOf<SharedContent?>(null)
    private val openPlans = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        SharedContentExtractor.extract(intent)?.let { shared.value = it }
        if (intent.getStringExtra(RotationNotifier.EXTRA_OPEN) == RotationNotifier.OPEN_PLANS) openPlans.value = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            shared.value = SharedContentExtractor.extract(intent)
            openPlans.value = intent?.getStringExtra(RotationNotifier.EXTRA_OPEN) == RotationNotifier.OPEN_PLANS
        }
        RotationScheduler.ensureScheduled(applicationContext)
        enableEdgeToEdge()
        setContent {
            PlateauTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppNavHost(
                        shared = shared.value,
                        onSharedHandled = { shared.value = null },
                        openPlans = openPlans.value,
                        onOpenPlansHandled = { openPlans.value = false }
                    )
                }
            }
        }
    }
}

@Composable
fun AppNavHost(
    shared: SharedContent? = null,
    onSharedHandled: () -> Unit = {},
    openPlans: Boolean = false,
    onOpenPlansHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val importEntry: ImportEntryViewModel = hiltViewModel()
    val entryState by importEntry.uiState.collectAsStateWithLifecycle()
    var showImportSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(shared) {
        shared?.let {
            importEntry.onShared(it)
            onSharedHandled()
        }
    }
    LaunchedEffect(importEntry) {
        importEntry.events.collect { event ->
            when (event) {
                is ImportEntryEvent.NavigateToReview -> {
                    showImportSheet = false
                    navController.navigate(Destination.ImportReview(event.importId).route)
                }
            }
        }
    }

    // Primo avvio senza profilo: si apre il setup (Fase 2, Task 9).
    val gate: ProfileGateViewModel = hiltViewModel()
    val hasProfile by gate.hasProfile.collectAsStateWithLifecycle()
    LaunchedEffect(hasProfile) {
        if (hasProfile == false && navController.currentDestination?.route != Destination.Profile.route) {
            navController.navigate(Destination.Profile.route) {
                popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val selectedTab = Destination.tabFor(backStackEntry?.destination?.route)
    val navigateToTab: (Destination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // NavHost a tutto schermo; la tab bar di vetro galleggia sopra, una sola volta (l'orb ricorda da dove parte).
    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Destination.Home.route,
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            enterTransition = Motion.tabEnter,
            exitTransition = Motion.tabExit,
            popEnterTransition = Motion.tabEnter,
            popExitTransition = Motion.tabExit
        ) {
            composable(Destination.Home.route) {
                HomeScreen(
                    viewModel = hiltViewModel<HomeViewModel>(),
                    onStartWorkout = { planDayId -> navController.navigate(Destination.sessionRoute(planDayId)) },
                    onOpenPlans = { navigateToTab(Destination.Plans) }
                )
            }
            composable(
                route = Destination.SESSION_PATTERN,
                arguments = listOf(navArgument(SessionViewModel.ARG_PLAN_DAY_ID) { type = NavType.StringType })
            ) {
                SessionScreen(viewModel = hiltViewModel<SessionViewModel>(), onExit = { navController.popBackStack() })
            }
            composable(Destination.Plans.route) {
                PlansScreen(
                    viewModel = hiltViewModel<PlansViewModel>(),
                    actions = PlansActions(
                        onNewPlan = { navController.navigate(Destination.PlanEditor.route) },
                        onImport = { importEntry.clearError(); showImportSheet = true },
                        onGenerate = { navController.navigate(Destination.Generator.route) }
                    )
                )
            }
            composable(Destination.Generator.route) {
                GeneratorWizard(viewModel = hiltViewModel<GeneratorViewModel>(), onDone = { navController.popBackStack() })
            }
            composable(Destination.PlanEditor.route) {
                PlanEditorScreen(viewModel = hiltViewModel<PlanEditorViewModel>(), onDone = { navController.popBackStack() })
            }
            composable(
                route = Destination.DISCOVER_PATTERN,
                arguments = listOf(navArgument(DiscoverViewModel.ARG_MUSCLE) { type = NavType.StringType; nullable = true; defaultValue = null })
            ) {
                DiscoverScreen(viewModel = hiltViewModel<DiscoverViewModel>(), onCreatePlan = { navigateToTab(Destination.Plans) })
            }
            composable(Destination.Progress.route) {
                val goalVm = hiltViewModel<GoalViewModel>()
                val goal by goalVm.goal.collectAsStateWithLifecycle()
                ProgressScreen(
                    viewModel = hiltViewModel<ProgressViewModel>(),
                    onOpenProfile = { navController.navigate(Destination.Profile.route) },
                    top = {
                        GoalToggle(goal, goalVm::select, Modifier.fillMaxWidth().padding(horizontal = Spacing.xl))
                    }
                )
            }
            composable(Destination.Profile.route) {
                ProfileSetupScreen(viewModel = hiltViewModel<ProfileSetupViewModel>(), onDone = {
                    if (!navController.popBackStack()) navController.navigate(Destination.Home.route)
                })
            }
            composable(Destination.Photo.route) {
                val goalVm = hiltViewModel<GoalViewModel>()
                val goal by goalVm.goal.collectAsStateWithLifecycle()
                PhotoScreen(
                    viewModel = hiltViewModel<PhotoViewModel>(),
                    goalToggle = { GoalToggle(goal, goalVm::select, Modifier.fillMaxWidth()) },
                    onOpenDiscover = { muscle -> navController.navigate(Destination.discoverRoute(muscle)) }
                )
            }
            composable(
                route = Destination.importReviewPattern,
                arguments = listOf(navArgument(Destination.IMPORT_ID) { type = NavType.StringType })
            ) { entry ->
                ImportReviewRoute(
                    viewModel = hiltViewModel<ImportReviewViewModel>(),
                    importId = entry.arguments?.getString(Destination.IMPORT_ID).orEmpty(),
                    onCancel = { navController.popBackStack() },
                    onImported = { navigateToTab(Destination.Plans) },
                    onBackToImport = { navController.popBackStack(); importEntry.clearError(); showImportSheet = true }
                )
            }
        }
        AnimatedVisibility(
            visible = selectedTab != null,
            enter = Motion.riseIn,
            exit = Motion.sinkOut,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
        ) {
            BottomNavBar(selectedTab, navigateToTab)
        }
    }

    LaunchedEffect(openPlans, hasProfile) {
        if (openPlans && hasProfile == true) {
            navigateToTab(Destination.Plans)
            onOpenPlansHandled()
        }
    }

    if (showImportSheet) {
        ImportEntrySheet(
            state = entryState,
            onFile = importEntry::onFilePicked,
            onPaste = importEntry::onPastedText,
            onDismiss = { showImportSheet = false }
        )
    }
    // Errori di un contenuto condiviso da un'altra app: mostrati nello stesso foglio.
    LaunchedEffect(entryState.error) { if (entryState.error != null) showImportSheet = true }
}
