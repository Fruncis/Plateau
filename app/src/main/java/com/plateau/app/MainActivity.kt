package com.plateau.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.plateau.app.ui.components.BottomNavBar
import androidx.navigation.navArgument
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.home.HomeScreen
import com.plateau.app.ui.session.SessionScreen
import com.plateau.app.ui.plans.PlansScreen
import com.plateau.app.ui.discover.DiscoverScreen
import com.plateau.app.ui.progress.ProgressScreen
import com.plateau.app.ui.photo.PhotoScreen
import com.plateau.app.ui.navigation.Destination
import com.plateau.app.ui.home.HomeViewModel
import com.plateau.app.ui.session.SessionViewModel
import com.plateau.app.ui.plans.PlansViewModel
import com.plateau.app.ui.plans.PlansActions
import com.plateau.app.ui.plans.PlanEditorScreen
import com.plateau.app.ui.plans.PlanEditorViewModel
import com.plateau.app.ui.discover.DiscoverViewModel
import com.plateau.app.ui.progress.ProgressViewModel
import com.plateau.app.ui.photo.PhotoViewModel
import com.plateau.app.ui.importreview.ImportReviewRoute
import com.plateau.app.ui.importreview.LimitedSharedText
import com.plateau.app.ui.importreview.limitSharedText
import com.plateau.app.ui.importreview.ImportReviewViewModel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val sharedText = mutableStateOf<LimitedSharedText?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractSharedText(intent)?.let { sharedText.value = it }
    }

    /** Shared text, capped by [limitSharedText] because it travels in the nav route (saved state). */
    private fun extractSharedText(intent: Intent?): LimitedSharedText? =
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let(::limitSharedText)
        } else null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) sharedText.value = extractSharedText(intent)
        enableEdgeToEdge()
        setContent {
            PlateauTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavHost(
                        sharedText = sharedText.value,
                        onSharedTextHandled = { sharedText.value = null }
                    )
                }
            }
        }
    }
}

@Composable
fun AppNavHost(sharedText: LimitedSharedText? = null, onSharedTextHandled: () -> Unit = {}) {
    val navController = rememberNavController()
    LaunchedEffect(sharedText) {
        sharedText?.let {
            navController.navigate(Destination.ImportReview(it.text, it.truncated).route)
            onSharedTextHandled()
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

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        NavHost(
            navController = navController,
            startDestination = Destination.Home.route,
            modifier = Modifier.weight(1f)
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
                    actions = PlansActions(onNewPlan = { navController.navigate(Destination.PlanEditor.route) })
                )
            }
            composable(Destination.PlanEditor.route) {
                PlanEditorScreen(viewModel = hiltViewModel<PlanEditorViewModel>(), onDone = { navController.popBackStack() })
            }
            composable(Destination.Discover.route) {
                DiscoverScreen(viewModel = hiltViewModel<DiscoverViewModel>())
            }
            composable(Destination.Progress.route) {
                ProgressScreen(viewModel = hiltViewModel<ProgressViewModel>())
            }
            composable(Destination.Photo.route) {
                PhotoScreen(viewModel = hiltViewModel<PhotoViewModel>())
            }
            composable(
                route = Destination.importReviewPattern,
                arguments = listOf(
                    navArgument("input") { type = NavType.StringType },
                    navArgument("truncated") { type = NavType.BoolType; defaultValue = false }
                )
            ) { entry ->
                ImportReviewRoute(
                    viewModel = hiltViewModel<ImportReviewViewModel>(),
                    input = entry.arguments?.getString("input").orEmpty(),
                    truncated = entry.arguments?.getBoolean("truncated") ?: false,
                    onCancel = { navController.popBackStack() },
                    onImported = { navController.popBackStack(Destination.Home.route, inclusive = false) }
                )
            }
        }
        if (selectedTab != null) BottomNavBar(selectedTab, navigateToTab)
    }
}
