package com.plateau.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.ui.components.BottomNavBar
import com.plateau.app.ui.components.TabBarScrim
import com.plateau.app.ui.components.SplashOverlay
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.plateau.app.ui.components.TabDestinations
import com.plateau.app.ui.discover.DiscoverScreen
import com.plateau.app.ui.discover.DiscoverViewModel
import com.plateau.app.ui.home.HomeScreen
import com.plateau.app.ui.home.HomeViewModel
import com.plateau.app.ui.importreview.ImportReviewRoute
import com.plateau.app.ui.importreview.ImportReviewViewModel
import com.plateau.app.ui.navigation.Destination
import com.plateau.app.ui.photo.PhotoScreen
import com.plateau.app.ui.photo.PhotoViewModel
import com.plateau.app.ui.photo.capture.PhotoCaptureScreen
import com.plateau.app.ui.photo.capture.PhotoCaptureViewModel
import com.plateau.app.ui.exercise.ExerciseDetailScreen
import com.plateau.app.ui.exercise.ExerciseDetailViewModel
import com.plateau.app.ui.plans.NewPlanScreen
import com.plateau.app.ui.plans.NewPlanViewModel
import com.plateau.app.ui.plans.PlanDetailScreen
import com.plateau.app.ui.plans.PlanDetailViewModel
import com.plateau.app.ui.plans.PlanEditorScreen
import com.plateau.app.ui.plans.PlanEditorViewModel
import com.plateau.app.ui.plans.PlansScreen
import com.plateau.app.ui.plans.PlansViewModel
import com.plateau.app.ui.progress.ProgressScreen
import com.plateau.app.ui.progress.ProgressViewModel
import com.plateau.app.ui.session.SessionScreen
import com.plateau.app.ui.session.SessionViewModel
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.PlateauTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PlateauTheme {
                // Splash del brand una sola volta per avvio: il masso sale e si posa, poi dissolve sulla Home
                var showSplash by rememberSaveable { mutableStateOf(true) }
                Box(Modifier.fillMaxSize()) {
                    AppNavHost()
                    if (showSplash) SplashOverlay(onFinished = { showSplash = false })
                }
            }
        }
    }
}

/** Cambio tab: sostituisce la tab corrente tenendo "home" come base, così il tasto indietro torna a Oggi. */
private fun NavHostController.openTab(dest: Destination) =
    navigate(dest.route) { popUpTo("home") { inclusive = false; saveState = true }; launchSingleTop = true; restoreState = true }

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val lastTab = remember { mutableStateOf<Destination>(Destination.Home) }
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    // La tab attiva segue la rotta reale (anche col tasto indietro); sulle schermate figlie resta l'ultima tab.
    val activeTab = TabDestinations.firstOrNull { it.route == route } ?: lastTab.value
    val showTabs = route == null || TabDestinations.any { it.route == route }
    val goTab: (Destination) -> Unit = { dest -> lastTab.value = dest; navController.openTab(dest) }

    Box(Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = "home",
            enterTransition = Motion.tabEnter,
            exitTransition = Motion.tabExit,
            popEnterTransition = Motion.tabEnter,
            popExitTransition = Motion.tabExit,
        ) {
            composable("home") {
                HomeScreen(
                    viewModel = hiltViewModel<HomeViewModel>(),
                    onStartSession = { navController.navigate(Destination.Session.route) },
                    onNewPlan = { navController.navigate(Destination.NewPlan.route) },
                )
            }
            composable("plans") {
                PlansScreen(
                    viewModel = hiltViewModel<PlansViewModel>(),
                    onOpenPlan = { id -> navController.navigate(Destination.PlanDetail(id).route) },
                    onEditPlan = { id -> navController.navigate(Destination.PlanEdit(id).route) },
                    onNewPlan = { navController.navigate(Destination.NewPlan.route) },
                )
            }
            composable("discover") {
                DiscoverScreen(
                    viewModel = hiltViewModel<DiscoverViewModel>(),
                    onOpenExercise = { id -> navController.navigate(Destination.ExerciseDetail(id).route) },
                )
            }
            composable("progress") {
                ProgressScreen(viewModel = hiltViewModel<ProgressViewModel>())
            }
            composable("photo") { entry ->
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
                    onOpenDiscover = { goTab(Destination.Discover) },
                    onTakePhoto = { pose -> navController.navigate(Destination.PhotoCapture(pose).route) },
                )
            }
            // Schermate figlie: entrano da destra, la tab bar scende.
            composable(
                route = Destination.Session.route,
                enterTransition = Motion.pushEnter,
                exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter,
                popExitTransition = Motion.popExit,
            ) {
                SessionScreen(
                    viewModel = hiltViewModel<SessionViewModel>(),
                    onBack = { navController.popBackStack() },
                )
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
                PlanEditorScreen(viewModel = hiltViewModel<PlanEditorViewModel>(), onDone = { navController.popBackStack() })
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
                    onImport = { text -> navController.navigate(Destination.ImportReview(text).route) },
                )
            }
            composable(
                route = Destination.photoCapturePattern,
                arguments = listOf(
                    navArgument(PhotoCaptureViewModel.ARG_POSE) { type = NavType.StringType; defaultValue = CapturePose.FRONT.name },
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
                arguments = listOf(navArgument("input") { type = NavType.StringType }),
                enterTransition = Motion.pushEnter,
                exitTransition = Motion.pushExit,
                popEnterTransition = Motion.popEnter,
                popExitTransition = Motion.popExit,
            ) { backStackEntry ->
                ImportReviewRoute(
                    viewModel = hiltViewModel<ImportReviewViewModel>(),
                    input = backStackEntry.arguments?.getString("input").orEmpty(),
                    onCancel = { navController.popBackStack() },
                    onImported = { navController.popBackStack("plans", inclusive = false) },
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
                TabBarScrim(Modifier.fillMaxWidth().height(Size.tabBarHeight + Spacing.xxxl))
                BottomNavBar(currentDestination = activeTab, onDestinationClick = goTab)
            }
        }
    }
}
