package com.plateau.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.domain.service.SharedContent
import com.plateau.app.domain.service.SharedContentExtractor
import com.plateau.app.notification.RotationNotifier
import com.plateau.app.ui.components.BottomNavBar
import com.plateau.app.ui.components.SplashOverlay
import com.plateau.app.ui.components.TabBarScrim
import com.plateau.app.ui.components.ActiveWorkoutBar
import com.plateau.app.ui.components.TabDestinations
import com.plateau.app.ui.discover.DiscoverScreen
import com.plateau.app.ui.discover.DiscoverViewModel
import com.plateau.app.ui.exercise.ExerciseDetailScreen
import com.plateau.app.ui.exercise.ExerciseDetailViewModel
import com.plateau.app.ui.home.HomeScreen
import com.plateau.app.ui.home.HomeViewModel
import com.plateau.app.ui.importreview.ImportReviewRoute
import com.plateau.app.ui.importreview.ImportReviewViewModel
import com.plateau.app.ui.navigation.Destination
import com.plateau.app.ui.photo.PhotoScreen
import com.plateau.app.ui.photo.PhotoViewModel
import com.plateau.app.ui.photo.capture.PhotoCaptureScreen
import com.plateau.app.ui.photo.gallery.PhotoGalleryScreen
import com.plateau.app.ui.photo.gallery.PhotoGalleryViewModel
import com.plateau.app.ui.photo.gallery.PhotoViewerScreen
import com.plateau.app.ui.photo.capture.PhotoCaptureViewModel
import com.plateau.app.ui.plans.GeneratorViewModel
import com.plateau.app.ui.plans.GeneratorWizard
import com.plateau.app.ui.plans.ImportEntryEvent
import com.plateau.app.ui.plans.ImportEntrySheet
import com.plateau.app.ui.plans.ImportEntryViewModel
import com.plateau.app.ui.plans.ManualPlanEditorScreen
import com.plateau.app.ui.plans.NewPlanActions
import com.plateau.app.ui.plans.NewPlanScreen
import com.plateau.app.ui.plans.NewPlanViewModel
import com.plateau.app.ui.plans.PlanDetailScreen
import com.plateau.app.ui.plans.PlanDetailViewModel
import com.plateau.app.ui.plans.PlanEditViewModel
import com.plateau.app.ui.plans.PlanEditorScreen
import com.plateau.app.ui.plans.PlanEditorViewModel
import com.plateau.app.ui.plans.PlansScreen
import com.plateau.app.ui.plans.PlansViewModel
import com.plateau.app.ui.profile.ProfileGateViewModel
import com.plateau.app.ui.profile.ProfileSetupScreen
import com.plateau.app.ui.profile.ProfileSetupViewModel
import com.plateau.app.ui.progress.GoalViewModel
import com.plateau.app.ui.progress.ProgressScreen
import com.plateau.app.ui.progress.ProgressViewModel
import com.plateau.app.ui.session.SessionScreen
import com.plateau.app.ui.session.SessionViewModel
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.work.RotationScheduler
import com.plateau.app.notification.WorkoutReminderNotifier
import com.plateau.app.notification.WorkoutNotifier
import com.plateau.app.ui.session.ActiveSessionViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val shared = mutableStateOf<SharedContent?>(null)
    private val openPlans = mutableStateOf(false)
    private val openHome = mutableStateOf(false)
    private val openSession = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        SharedContentExtractor.extract(intent)?.let { shared.value = it }
        if (intent.getStringExtra(RotationNotifier.EXTRA_OPEN) == RotationNotifier.OPEN_PLANS) openPlans.value = true
        if (intent.getStringExtra(RotationNotifier.EXTRA_OPEN) == WorkoutReminderNotifier.OPEN_HOME) openHome.value = true
        if (intent.getStringExtra(RotationNotifier.EXTRA_OPEN) == WorkoutNotifier.OPEN_SESSION) openSession.value = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            shared.value = SharedContentExtractor.extract(intent)
            openPlans.value = intent?.getStringExtra(RotationNotifier.EXTRA_OPEN) == RotationNotifier.OPEN_PLANS
            openHome.value = intent?.getStringExtra(RotationNotifier.EXTRA_OPEN) == WorkoutReminderNotifier.OPEN_HOME
            openSession.value = intent?.getStringExtra(RotationNotifier.EXTRA_OPEN) == WorkoutNotifier.OPEN_SESSION
        }
        RotationScheduler.ensureScheduled(applicationContext)
        enableEdgeToEdge()
        setContent {
            PlateauTheme {
                // Splash del brand una sola volta per avvio: il masso sale e si posa, poi dissolve sulla Home
                var showSplash by rememberSaveable { mutableStateOf(true) }
                Box(Modifier.fillMaxSize()) {
                    AppNavHost(
                        shared = shared.value,
                        onSharedHandled = { shared.value = null },
                        openPlans = openPlans.value,
                        onOpenPlansHandled = { openPlans.value = false },
                        openHome = openHome.value,
                        onOpenHomeHandled = { openHome.value = false },
                        openSession = openSession.value,
                        onOpenSessionHandled = { openSession.value = false },
                    )
                    if (showSplash) SplashOverlay(onFinished = { showSplash = false })
                }
            }
        }
    }
}

/** Cambio tab: sostituisce la tab corrente tenendo "home" come base, così il tasto indietro torna a Oggi. */
private fun NavHostController.openTab(dest: Destination) =
    navigate(dest.route) { popUpTo(Destination.Home.route) { inclusive = false; saveState = true }; launchSingleTop = true; restoreState = true }

@Composable
fun AppNavHost(
    shared: SharedContent? = null,
    onSharedHandled: () -> Unit = {},
    openPlans: Boolean = false,
    onOpenPlansHandled: () -> Unit = {},
    openHome: Boolean = false,
    onOpenHomeHandled: () -> Unit = {},
    openSession: Boolean = false,
    onOpenSessionHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val lastTab = remember { mutableStateOf<Destination>(Destination.Home) }
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    // La tab attiva segue la rotta reale (anche col tasto indietro); sulle schermate figlie resta l'ultima tab.
    val activeTab = Destination.tabFor(route)?.let { tab -> TabDestinations.firstOrNull { it.route == tab.route } } ?: lastTab.value
    val gate: ProfileGateViewModel = hiltViewModel()
    val hasProfile by gate.hasProfile.collectAsState()
    val showTabs = (route == null || Destination.tabFor(route) != null) && !(route == Destination.Profile.route && hasProfile == false)
    val goTab: (Destination) -> Unit = { dest -> lastTab.value = dest; navController.openTab(dest) }
    // Seduta aperta in sottofondo (barra sopra la tab bar, ritorno dalla notifica)
    val activeSession: ActiveSessionViewModel = hiltViewModel()
    val active by activeSession.active.collectAsState()
    // a ogni ritorno nell'app: una seduta ferma da più di 6 ore si chiude (il timer non gira mentre il telefono dorme)
    androidx.lifecycle.compose.LifecycleStartEffect(Unit) { activeSession.checkStale(); onStopOrDispose { } }

    // Import da file, da testo incollato o condiviso da un'altra app: un solo foglio, poi la revisione
    val importEntry: ImportEntryViewModel = hiltViewModel()
    val entryState by importEntry.uiState.collectAsState()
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
    val openImport = { importEntry.clearError(); showImportSheet = true }

    // Primo avvio senza profilo: si apre il setup
    LaunchedEffect(hasProfile) {
        if (hasProfile == false && navController.currentDestination?.route != Destination.Profile.route) {
            navController.navigate(Destination.Profile.route) { popUpTo(Destination.Home.route) { inclusive = true } }
        }
    }

    val newPlan = NewPlanActions(
        onEmpty = { navController.navigate(Destination.NewPlan.route) },
        onCompose = { navController.navigate(Destination.PlanEditor.route) },
        onGenerate = { navController.navigate(Destination.Generator.route) },
        onImport = openImport,
    )

    // con la barra dell'allenamento visibile, le schermate con la tab bar lasciano più spazio in fondo
    androidx.compose.runtime.CompositionLocalProvider(com.plateau.app.ui.components.LocalWorkoutBarInset provides if (active != null) Size.workoutBarInset else 0.dp) {
    // Fondo del brand dietro le schermate: durante le transizioni non si vede mai il bianco della finestra
    com.plateau.app.ui.components.GlowBackdrop {
        NavHost(
            navController = navController,
            startDestination = Destination.Home.route,
            enterTransition = Motion.tabEnter,
            exitTransition = Motion.tabExit,
            popEnterTransition = Motion.tabEnter,
            popExitTransition = Motion.tabExit,
        ) {
            composable(Destination.Home.route) {
                HomeScreen(
                    viewModel = hiltViewModel<HomeViewModel>(),
                    onStartSession = { planDayId -> navController.navigate(Destination.sessionRoute(planDayId)) },
                    onNewPlan = { goTab(Destination.Plans) },
                )
            }
            composable(Destination.Plans.route) {
                PlansScreen(
                    viewModel = hiltViewModel<PlansViewModel>(),
                    onOpenPlan = { id -> navController.navigate(Destination.PlanDetail(id).route) },
                    onEditPlan = { id -> navController.navigate(Destination.PlanEdit(id).route) },
                    newPlan = newPlan,
                    onOpenDiscover = { navController.navigate(Destination.Discover.route) },
                )
            }
            composable(
                route = Destination.DISCOVER_PATTERN,
                arguments = listOf(navArgument(DiscoverViewModel.ARG_MUSCLE) { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) {
                DiscoverScreen(
                    viewModel = hiltViewModel<DiscoverViewModel>(),
                    onOpenExercise = { id -> navController.navigate(Destination.ExerciseDetail(id).route) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Destination.Progress.route) {
                val goalVm = hiltViewModel<GoalViewModel>()
                val goal by goalVm.goal.collectAsState()
                ProgressScreen(
                    viewModel = hiltViewModel<ProgressViewModel>(),
                    goal = goal,
                    onGoal = goalVm::select,
                )
            }
            composable(Destination.Photo.route) { entry ->
                val photoViewModel = hiltViewModel<PhotoViewModel>()
                // Al ritorno dallo scatto il report mostra la posa appena fotografata.
                LaunchedEffect(entry) {
                    entry.savedStateHandle.getStateFlow<String?>(Destination.capturedPoseKey, null).collect { name ->
                        val pose = CapturePose.entries.firstOrNull { it.name == name } ?: return@collect
                        photoViewModel.selectPose(pose)
                        entry.savedStateHandle.remove<String>(Destination.capturedPoseKey)
                    }
                }
                PhotoScreen(
                    viewModel = photoViewModel,
                    // "Allena in Scopri" dal dettaglio di una regione: Scopri già filtrato su quel muscolo
                    onOpenDiscover = { muscle -> navController.navigate(Destination.discoverRoute(muscle)) { launchSingleTop = true } },
                    onTakePhoto = { pose -> navController.navigate(Destination.PhotoCapture(pose).route) },
                    onOpenGallery = { navController.navigate(Destination.PhotoGallery.route) { launchSingleTop = true } },
                    onReplacePhoto = { id -> navController.navigate(Destination.PhotoViewer(id, replace = true).route) },
                )
            }
            composable(
                route = Destination.PhotoGallery.route,
                enterTransition = Motion.pushEnter, exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit,
            ) {
                PhotoGalleryScreen(
                    viewModel = hiltViewModel<PhotoGalleryViewModel>(),
                    onBack = { navController.popBackStack() },
                    onOpen = { id -> navController.navigate(Destination.PhotoViewer(id).route) },
                )
            }
            composable(
                route = Destination.photoViewerPattern,
                arguments = listOf(
                    navArgument(Destination.PHOTO_ID) { type = NavType.StringType },
                    navArgument(Destination.PHOTO_EDIT) { type = NavType.BoolType; defaultValue = false },
                ),
                enterTransition = Motion.pushEnter, exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit,
            ) { entry ->
                val photoId = entry.arguments?.getString(Destination.PHOTO_ID).orEmpty()
                PhotoViewerScreen(
                    viewModel = hiltViewModel<PhotoGalleryViewModel>(),
                    photoId = photoId,
                    openReplace = entry.arguments?.getBoolean(Destination.PHOTO_EDIT) == true,
                    onBack = { navController.popBackStack() },
                    onRetake = { id ->
                        // posa letta dal ViewModel di scatto: qui basta l'id
                        navController.navigate(Destination.PhotoCapture(CapturePose.FRONT, replaceId = id).route)
                    },
                )
            }
            // Schermate figlie: entrano da destra, la tab bar scende.
            composable(
                route = Destination.SESSION_PATTERN,
                arguments = listOf(navArgument(SessionViewModel.ARG_PLAN_DAY_ID) { type = NavType.StringType }),
                enterTransition = Motion.pushEnter, exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit,
            ) {
                SessionScreen(viewModel = hiltViewModel<SessionViewModel>(), onExit = { navController.popBackStack() })
            }
            composable(
                route = Destination.exerciseDetailPattern,
                arguments = listOf(navArgument("exerciseId") { type = NavType.StringType }),
                enterTransition = Motion.pushEnter, exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit,
            ) {
                ExerciseDetailScreen(
                    viewModel = hiltViewModel<ExerciseDetailViewModel>(),
                    onBack = { navController.popBackStack() },
                    onCreatePlan = { navController.navigate(Destination.NewPlan.route) },
                )
            }
            composable(
                route = Destination.planDetailPattern,
                arguments = listOf(navArgument("planId") { type = NavType.StringType }),
                enterTransition = Motion.pushEnter, exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit,
            ) {
                PlanDetailScreen(
                    viewModel = hiltViewModel<PlanDetailViewModel>(),
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Destination.PlanEdit(id).route) },
                    onOpenExercise = { id -> navController.navigate(Destination.ExerciseDetail(id).route) },
                )
            }
            composable(
                route = Destination.planEditPattern,
                arguments = listOf(navArgument("planId") { type = NavType.StringType }),
                enterTransition = Motion.pushEnter, exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit,
            ) {
                PlanEditorScreen(viewModel = hiltViewModel<PlanEditViewModel>(), onDone = { navController.popBackStack() })
            }
            composable(
                route = Destination.NewPlan.route,
                enterTransition = Motion.pushEnter, exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit,
            ) {
                NewPlanScreen(
                    viewModel = hiltViewModel<NewPlanViewModel>(),
                    onBack = { navController.popBackStack() },
                    // Dopo la creazione si apre subito Modifica scheda per aggiungere gli esercizi
                    onCreated = { id ->
                        navController.navigate(Destination.PlanEdit(id).route) { popUpTo(Destination.NewPlan.route) { inclusive = true } }
                    },
                    // Il testo incollato passa dall'import di main (analisi, abbinamento al catalogo, revisione)
                    onImport = { text -> importEntry.onPastedText(text) },
                )
            }
            composable(
                route = Destination.Generator.route,
                enterTransition = Motion.pushEnter, exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit,
            ) {
                GeneratorWizard(viewModel = hiltViewModel<GeneratorViewModel>(), onDone = { navController.popBackStack() })
            }
            composable(
                route = Destination.PlanEditor.route,
                enterTransition = Motion.pushEnter, exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit,
            ) {
                ManualPlanEditorScreen(viewModel = hiltViewModel<PlanEditorViewModel>(), onDone = { navController.popBackStack() })
            }
            composable(Destination.Profile.route) {
                // Primo avvio: a tutto schermo con "Inizia", poi alla Home. Dopo: è una tab, "Salva" resta qui.
                val firstLaunch = remember { hasProfile == false }
                ProfileSetupScreen(
                    viewModel = hiltViewModel<ProfileSetupViewModel>(),
                    onDone = {
                        if (firstLaunch) navController.navigate(Destination.Home.route) { popUpTo(Destination.Profile.route) { inclusive = true } }
                    },
                    asTab = !firstLaunch,
                )
            }
            composable(
                route = Destination.photoCapturePattern,
                arguments = listOf(
                    navArgument(PhotoCaptureViewModel.ARG_POSE) { type = NavType.StringType; defaultValue = CapturePose.FRONT.name },
                    navArgument(PhotoCaptureViewModel.ARG_REPLACE) { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
                enterTransition = Motion.pushEnter, exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit,
            ) { entry ->
                PhotoCaptureScreen(
                    viewModel = hiltViewModel<PhotoCaptureViewModel>(),
                    onBack = { navController.popBackStack() },
                    onCaptured = { pose ->
                        // solo se lo scatto è ancora in cima: un secondo Done non chiude anche il report
                        if (navController.currentBackStackEntry == entry) {
                            navController.previousBackStackEntry?.savedStateHandle?.set(Destination.capturedPoseKey, pose.name)
                            navController.popBackStack()
                        }
                    },
                )
            }
            composable(
                route = Destination.importReviewPattern,
                arguments = listOf(navArgument(Destination.IMPORT_ID) { type = NavType.StringType }),
                enterTransition = Motion.pushEnter, exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit,
            ) { entry ->
                ImportReviewRoute(
                    viewModel = hiltViewModel<ImportReviewViewModel>(),
                    importId = entry.arguments?.getString(Destination.IMPORT_ID).orEmpty(),
                    onCancel = { navController.popBackStack() },
                    onImported = { goTab(Destination.Plans) },
                    onBackToImport = { navController.popBackStack(); openImport() },
                )
            }
        }

        // Tab bar unica, sopra tutte le schermate: l'orb rotola da una tab all'altra
        AnimatedVisibility(
            visible = showTabs,
            enter = Motion.riseIn,
            exit = Motion.sinkOut,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(contentAlignment = Alignment.BottomCenter) {
                // Velo sotto la tab bar: il contenuto che scorre sfuma invece di passare dietro le icone
                TabBarScrim(Modifier.fillMaxWidth().height(Size.tabBarHeight + Spacing.xxxl + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()))
                // sopra i tasti di sistema: con i 3 tasti la barra finiva sotto
                Column(Modifier.navigationBarsPadding()) {
                    // Seduta aperta in sottofondo: la barra riporta alla Sessione
                    active?.let { a ->
                        val item = a.items.getOrNull(a.exerciseIndex)
                        ActiveWorkoutBar(
                            dayLabel = a.dayLabel,
                            exercise = a.exerciseIndex + 1,
                            total = a.items.size,
                            exerciseName = item?.exercise?.name ?: "",
                            muscleId = item?.exercise?.primaryMuscleId ?: "",
                            restEndsAt = a.restEndsAtMs?.let(java.time.Instant::ofEpochMilli),
                            onClick = { navController.navigate(Destination.sessionRoute(a.planDayId)) { launchSingleTop = true } },
                            modifier = Modifier.padding(bottom = Spacing.sm),
                        )
                    }
                    BottomNavBar(currentDestination = activeTab, onDestinationClick = goTab)
                }
            }
        }
    }
    }

    LaunchedEffect(openPlans, hasProfile) {
        if (openPlans && hasProfile == true) {
            goTab(Destination.Plans)
            onOpenPlansHandled()
        }
    }

    // Tocco sulla notifica della seduta: torna alla Sessione aperta
    val sessionRestored by activeSession.restored.collectAsState()
    LaunchedEffect(openSession, hasProfile, active, sessionRestored) {
        val open = active
        // a freddo si aspetta il ripristino della seduta, altrimenti il tocco sulla notifica andrebbe perso
        if (openSession && hasProfile == true && sessionRestored) {
            if (open != null && route != Destination.SESSION_PATTERN) navController.navigate(Destination.sessionRoute(open.planDayId)) { launchSingleTop = true }
            onOpenSessionHandled()
        }
    }

    // Tocco sul promemoria: torna a Oggi, dove la seduta del giorno è la card principale
    LaunchedEffect(openHome, hasProfile) {
        if (openHome && hasProfile == true) {
            goTab(Destination.Home)
            onOpenHomeHandled()
        }
    }

    if (showImportSheet) {
        ImportEntrySheet(
            state = entryState,
            onFile = importEntry::onFilePicked,
            onPaste = importEntry::onPastedText,
            onDismiss = { showImportSheet = false },
        )
    }
    // Errori di un contenuto condiviso o incollato: mostrati nello stesso foglio.
    LaunchedEffect(entryState.error) { if (entryState.error != null) showImportSheet = true }
}
