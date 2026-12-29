package com.vellum.reader.ui.navigation

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vellum.reader.di.AppContainer
import com.vellum.reader.ui.components.VellumBackground
import com.vellum.reader.ui.screens.book.BookDetailScreen
import com.vellum.reader.ui.screens.collection.CollectionDetailScreen
import com.vellum.reader.ui.screens.discover.DiscoverScreen
import com.vellum.reader.ui.screens.home.HomeScreen
import com.vellum.reader.ui.screens.library.LibraryScreen
import com.vellum.reader.ui.screens.profile.ProfileScreen
import com.vellum.reader.ui.screens.reader.ReaderScreen
import com.vellum.reader.ui.screens.summaries.SummariesScreen
import com.vellum.reader.ui.screens.summary.SummaryReaderScreen
import com.vellum.reader.ui.screens.zlib.ZlibLoginScreen
import com.vellum.reader.ui.screens.zlib.ZlibReaderScreen
import com.vellum.reader.ui.theme.VellumColors

@Composable
fun VellumApp(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentTabRoute = currentRoute?.substringBefore('?')
    val tabRoutes = remember { VellumDestination.entries.map { it.route }.toSet() }
    val showBottomBar = currentTabRoute == null || currentTabRoute in tabRoutes

    VellumBackground {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentColor = VellumColors.Ivory,
            bottomBar = {
                if (showBottomBar) {
                    VellumBottomBar(
                        destinations = VellumDestination.entries,
                        currentRoute = currentTabRoute,
                        onSelect = { destination -> navController.navigateToTab(destination) },
                    )
                }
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
                        onOpenProfile = { navController.navigateToTab(VellumDestination.Profile) },
                        onOpenSummaries = { navController.navigateToTab(VellumDestination.Summaries) },
                        onOpenBook = { navController.navigate("book/$it") },
                        onOpenReader = { navController.navigate("reader/$it") },
                        onOpenSummary = { navController.navigate("summary/$it") },
                    )
                }
                composable(
                    route = "discover?query={query}",
                    arguments = listOf(
                        navArgument("query") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                    ),
                ) { entry ->
                    val query = entry.arguments?.getString("query").orEmpty()
                    DiscoverScreen(
                        container = container,
                        initialQuery = query,
                        onOpenBook = { navController.navigate("book/$it") },
                        onOpenSummary = { navController.navigate("summary/$it") },
                        onOpenSummaries = { navController.navigateToTab(VellumDestination.Summaries) },
                    )
                }
                composable(VellumDestination.Library.route) {
                    LibraryScreen(
                        container = container,
                        onOpenBook = { navController.navigate("book/$it") },
                        onOpenCollection = { navController.navigate("collection/$it") },
                    )
                }
                composable(VellumDestination.Summaries.route) {
                    SummariesScreen(
                        container = container,
                        onOpenSummary = { navController.navigate("summary/$it") },
                        onOpenDiscover = { navController.navigateToTab(VellumDestination.Discover) },
                        onSearchAuthor = { navController.navigate("discover?query=${Uri.encode(it)}") },
                        onSearchBook = { navController.navigate("discover?query=${Uri.encode(it)}") },
                    )
                }
                composable(VellumDestination.Profile.route) {
                    ProfileScreen(
                        container = container,
                        onOpenZlibLogin = { navController.navigate("zlib_login") },
                    )
                }
                composable(
                    route = "book/{bookId}",
                    arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
                ) { entry ->
                    val bookId = entry.arguments?.getString("bookId").orEmpty()
                    BookDetailScreen(
                        container = container,
                        bookId = bookId,
                        onBack = { navController.popBackStack() },
                        onOpenReader = { navController.navigate("reader/$it") },
                        onOpenZlibLogin = { navController.navigate("zlib_login") },
                        onOpenZlibReader = { navController.navigate("zlib_reader/${Uri.encode(it)}") },
                    )
                }
                composable(
                    route = "reader/{bookId}",
                    arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
                ) { entry ->
                    val bookId = entry.arguments?.getString("bookId").orEmpty()
                    ReaderScreen(
                        container = container,
                        bookId = bookId,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(
                    route = "summary/{summaryId}",
                    arguments = listOf(navArgument("summaryId") { type = NavType.StringType }),
                ) { entry ->
                    val summaryId = entry.arguments?.getString("summaryId").orEmpty()
                    SummaryReaderScreen(
                        container = container,
                        summaryId = summaryId,
                        onBack = { navController.popBackStack() },
                        onSearchBook = { navController.navigate("discover?query=${Uri.encode(it)}") },
                    )
                }
                composable(
                    route = "collection/{collectionId}",
                    arguments = listOf(navArgument("collectionId") { type = NavType.StringType }),
                ) { entry ->
                    val collectionId = entry.arguments?.getString("collectionId").orEmpty()
                    CollectionDetailScreen(
                        container = container,
                        collectionId = collectionId,
                        onBack = { navController.popBackStack() },
                        onOpenBook = { navController.navigate("book/$it") },
                    )
                }
                composable("zlib_login") {
                    ZlibLoginScreen(
                        container = container,
                        onDone = { navController.popBackStack() },
                    )
                }
                composable(
                    route = "zlib_reader/{sha256}",
                    arguments = listOf(navArgument("sha256") { type = NavType.StringType }),
                ) { entry ->
                    val sha256 = entry.arguments?.getString("sha256").orEmpty()
                    ZlibReaderScreen(
                        container = container,
                        sha256 = sha256,
                        onBack = { navController.popBackStack() },
                    )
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
