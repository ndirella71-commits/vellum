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
import com.vellum.reader.ui.screens.book.BookDetailRoute
import com.vellum.reader.ui.screens.collection.CollectionDetailScreen
import com.vellum.reader.ui.screens.discover.DiscoverScreen
import com.vellum.reader.ui.screens.home.HomeScreen
import com.vellum.reader.ui.screens.library.LibraryScreen
import com.vellum.reader.ui.screens.profile.ProfileScreen
import com.vellum.reader.ui.screens.reader.ReaderScreen
import com.vellum.reader.ui.screens.reader.WebReaderScreen
import com.vellum.reader.ui.screens.search.SearchResultsScreen
import com.vellum.reader.ui.screens.summaries.SummariesScreen
import com.vellum.reader.ui.screens.summary.SummaryReaderScreen
import com.vellum.reader.ui.screens.zlib.ZlibLoginScreen
import com.vellum.reader.ui.screens.zlib.ZlibSearchScreen
import com.vellum.reader.ui.theme.VellumColors

@Composable
fun VellumApp(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentTabRoute = currentRoute?.substringBefore('?')
    val tabRoutes = remember { VellumDestination.entries.map { it.route }.toSet() }
    val showBottomBar = currentTabRoute == null || currentTabRoute in tabRoutes

    fun openBook(bookId: String) {
        navController.navigate("book/${Uri.encode(bookId)}")
    }

    fun openSummary(summaryId: String) {
        navController.navigate("summary/${Uri.encode(summaryId)}")
    }

    fun openWebReader(url: String, title: String) {
        navController.navigate("web_reader?url=${Uri.encode(url)}&title=${Uri.encode(title)}")
    }

    fun openReader(bookId: String) {
        navController.navigate("reader/${Uri.encode(bookId)}")
    }

    fun openZlibHome(query: String = "") {
        navController.navigate("zlib_home?query=${Uri.encode(query)}")
    }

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
                        onOpenBook = ::openBook,
                        onOpenReader = { navController.navigate("reader/${Uri.encode(it)}") },
                        onOpenSummary = ::openSummary,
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
                        onOpenBook = ::openBook,
                        onOpenSummary = ::openSummary,
                        onOpenSummaries = { navController.navigateToTab(VellumDestination.Summaries) },
                        onOpenZlibHome = ::openZlibHome,
                    )
                }
                composable(VellumDestination.Library.route) {
                    LibraryScreen(
                        container = container,
                        onOpenBook = ::openBook,
                        onOpenCollection = { navController.navigate("collection/${Uri.encode(it)}") },
                    )
                }
                composable(VellumDestination.Summaries.route) {
                    SummariesScreen(
                        container = container,
                        onOpenSummary = ::openSummary,
                        onOpenDiscover = { navController.navigateToTab(VellumDestination.Discover) },
                        onSearchAuthor = { navController.navigate("search?query=${Uri.encode(it)}") },
                        onOpenReader = ::openReader,
                        onOpenWebReader = ::openWebReader,
                        onOpenBook = ::openBook,
                    )
                }
                composable(VellumDestination.Profile.route) {
                    ProfileScreen(
                        container = container,
                        onOpenZlibLogin = { navController.navigate("zlib_login") },
                        onOpenZlibHome = { openZlibHome("") },
                    )
                }
                composable(
                    route = "book/{bookId}",
                    arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
                ) { entry ->
                    val bookId = entry.arguments?.getString("bookId").orEmpty()
                    BookDetailRoute(
                        container = container,
                        bookId = bookId,
                        onBack = { navController.popBackStack() },
                        onOpenReader = { navController.navigate("reader/${Uri.encode(it)}") },
                        onOpenWebReader = ::openWebReader,
                        onOpenZlibLogin = { navController.navigate("zlib_login") },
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
                        onOpenReader = ::openReader,
                        onOpenWebReader = ::openWebReader,
                        onOpenBook = ::openBook,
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
                        onOpenBook = ::openBook,
                    )
                }
                composable(
                    route = "search?query={query}",
                    arguments = listOf(
                        navArgument("query") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                    ),
                ) { entry ->
                    val query = entry.arguments?.getString("query").orEmpty()
                    SearchResultsScreen(
                        container = container,
                        query = query,
                        onBack = { navController.popBackStack() },
                        onOpenBook = ::openBook,
                    )
                }
                composable(
                    route = "web_reader?url={url}&title={title}",
                    arguments = listOf(
                        navArgument("url") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("title") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                    ),
                ) { entry ->
                    val url = entry.arguments?.getString("url").orEmpty()
                    val title = entry.arguments?.getString("title").orEmpty()
                    WebReaderScreen(
                        title = title,
                        url = url,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable("zlib_login") {
                    ZlibLoginScreen(
                        container = container,
                        onDone = {
                            navController.navigate("zlib_home?query=") {
                                popUpTo("zlib_login") { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        onCancel = { navController.popBackStack() },
                    )
                }
                composable(
                    route = "zlib_home?query={query}",
                    arguments = listOf(
                        navArgument("query") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                    ),
                ) { entry ->
                    val query = entry.arguments?.getString("query").orEmpty()
                    ZlibSearchScreen(
                        container = container,
                        initialQuery = query,
                        onOpenBook = ::openBook,
                        onOpenLogin = { navController.navigate("zlib_login") },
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
