package com.vellum.reader.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vellum.reader.di.AppContainer
import com.vellum.reader.ui.components.VellumBackground
import com.vellum.reader.ui.screens.discover.DiscoverScreen
import com.vellum.reader.ui.screens.home.HomeScreen
import com.vellum.reader.ui.screens.library.LibraryScreen
import com.vellum.reader.ui.screens.profile.ProfileScreen
import com.vellum.reader.ui.screens.summaries.SummariesScreen
import com.vellum.reader.ui.theme.VellumColors

@Composable
fun VellumApp(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    VellumBackground {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentColor = VellumColors.Ivory,
            bottomBar = {
                VellumBottomBar(
                    destinations = VellumDestination.entries,
                    currentRoute = currentRoute,
                    onSelect = { destination -> navController.navigateToTab(destination) },
                )
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = VellumDestination.Home.route,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                enterTransition = { fadeIn(tween(220)) },
                exitTransition = { fadeOut(tween(180)) },
                popEnterTransition = { fadeIn(tween(220)) },
                popExitTransition = { fadeOut(tween(180)) },
            ) {
                composable(VellumDestination.Home.route) {
                    HomeScreen(
                        container = container,
                        onOpenLibrary = { navController.navigateToTab(VellumDestination.Library) },
                        onOpenDiscover = { navController.navigateToTab(VellumDestination.Discover) },
                    )
                }
                composable(VellumDestination.Discover.route) {
                    DiscoverScreen()
                }
                composable(VellumDestination.Library.route) {
                    LibraryScreen(container = container)
                }
                composable(VellumDestination.Summaries.route) {
                    SummariesScreen()
                }
                composable(VellumDestination.Profile.route) {
                    ProfileScreen()
                }
            }
        }
    }
}

/** Tab switch that keeps each tab's back stack, scroll position and UI state intact. */
private fun NavHostController.navigateToTab(destination: VellumDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
