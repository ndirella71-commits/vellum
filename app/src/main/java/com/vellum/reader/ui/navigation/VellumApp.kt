package com.vellum.reader.ui.navigation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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
import com.vellum.reader.ui.theme.VellumColors
import kotlinx.coroutines.delay

@Composable
fun VellumApp(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentTabRoute = currentRoute?.substringBefore('?')
    val tabRoutes = remember { VellumDestination.entries.map { it.route }.toSet() }
    val showBottomBar = currentTabRoute == null || currentTabRoute in tabRoutes

    // Re-tapping the active tab increments its signal so the tab resets/refreshes.
    val tabReselect = remember { mutableStateMapOf<String, Int>() }
    fun tabSignal(route: String): Int = tabReselect[route] ?: 0

    fun openBook(bookId: String) {
        navController.navigate("book/${Uri.encode(bookId)}")
    }

    fun openSummary(summaryId: String) {
        navController.navigate("summary/${Uri.encode(summaryId)}")
    }

    fun openWebReader(url: String, title: String, bookId: String? = null) {
        val bookArg = if (bookId.isNullOrBlank()) "" else "&bookId=${Uri.encode(bookId)}"
        navController.navigate("web_reader?url=${Uri.encode(url)}&title=${Uri.encode(title)}$bookArg")
    }

    fun openReader(bookId: String) {
        navController.navigate("reader/${Uri.encode(bookId)}")
    }

    // Storage access for the persistent Vellum folder (/storage/emulated/0/Vellum).
    val context = LocalContext.current
    var hasVaultAccess by remember { mutableStateOf(container.vellumVault.hasAccess()) }
    var storageDialogDismissed by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val access = container.vellumVault.hasAccess()
                if (access && !hasVaultAccess) container.onVaultAccessGranted()
                hasVaultAccess = access
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val access = container.vellumVault.hasAccess()
        if (granted || access) container.onVaultAccessGranted()
        hasVaultAccess = access
    }

    fun requestVaultAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            )
            runCatching { context.startActivity(intent) }
                .onFailure {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                }
        } else {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    // First-run prompt (after storage access is granted): connect Z-Library or skip with "No thanks".
    val zlibSession by container.zlibSessionManager.session.collectAsState()
    val promptPrefs = remember {
        context.getSharedPreferences("vellum_identity", Context.MODE_PRIVATE)
    }
    var showZlibPrompt by remember { mutableStateOf(false) }
    fun markZlibPromptShown() {
        promptPrefs.edit().putBoolean("zlib_connect_prompt_shown", true).apply()
        showZlibPrompt = false
    }
    LaunchedEffect(hasVaultAccess, zlibSession, storageDialogDismissed) {
        if (!hasVaultAccess) {
            showZlibPrompt = false
            return@LaunchedEffect
        }
        if (zlibSession != null) {
            promptPrefs.edit().putBoolean("zlib_connect_prompt_shown", true).apply()
            showZlibPrompt = false
            return@LaunchedEffect
        }
        if (!promptPrefs.getBoolean("zlib_connect_prompt_shown", false)) {
            delay(500)
            if (container.zlibSessionManager.session.value == null &&
                !promptPrefs.getBoolean("zlib_connect_prompt_shown", false)
            ) {
                showZlibPrompt = true
            }
        }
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
                        onSelect = { destination ->
                            if (destination.route == currentTabRoute) {
                                tabReselect[destination.route] = tabSignal(destination.route) + 1
                                navController.popBackStack(destination.route, inclusive = false)
                            } else {
                                navController.navigateToTab(destination)
                            }
                        },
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
                        reselectSignal = tabSignal(VellumDestination.Home.route),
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
                        reselectSignal = tabSignal(VellumDestination.Discover.route),
                    )
                }
                composable(VellumDestination.Library.route) {
                    LibraryScreen(
                        container = container,
                        onOpenBook = ::openBook,
                        onOpenCollection = { navController.navigate("collection/${Uri.encode(it)}") },
                        reselectSignal = tabSignal(VellumDestination.Library.route),
                    )
                }
                composable(VellumDestination.Summaries.route) {
                    SummariesScreen(
                        container = container,
                        onOpenSummary = ::openSummary,
                        onOpenDiscover = { navController.navigateToTab(VellumDestination.Discover) },
                        onSearchAuthor = { navController.navigate("search?query=${Uri.encode(it)}") },
                        onOpenReader = ::openReader,
                        onOpenWebReader = { url, title -> openWebReader(url, title, null) },
                        onOpenBook = ::openBook,
                        reselectSignal = tabSignal(VellumDestination.Summaries.route),
                    )
                }
                composable(VellumDestination.Profile.route) {
                    ProfileScreen(
                        container = container,
                        onOpenZlibLogin = { navController.navigate("zlib_login") },
                        onOpenDiscover = { navController.navigateToTab(VellumDestination.Discover) },
                        reselectSignal = tabSignal(VellumDestination.Profile.route),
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
                        onOpenWebReader = { url, title -> openWebReader(url, title, null) },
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
                    route = "web_reader?url={url}&title={title}&bookId={bookId}",
                    arguments = listOf(
                        navArgument("url") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("title") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("bookId") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                    ),
                ) { entry ->
                    val url = entry.arguments?.getString("url").orEmpty()
                    val title = entry.arguments?.getString("title").orEmpty()
                    val bookId = entry.arguments?.getString("bookId").orEmpty().takeIf { it.isNotBlank() }
                    WebReaderScreen(
                        container = container,
                        title = title,
                        url = url,
                        bookId = bookId,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable("zlib_login") {
                    ZlibLoginScreen(
                        container = container,
                        onDone = { navController.popBackStack() },
                        onCancel = { navController.popBackStack() },
                    )
                }
            }
        }
    }

    if (!hasVaultAccess && !storageDialogDismissed) {
        AlertDialog(
            onDismissRequest = { storageDialogDismissed = true },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text(
                    text = "Keep your library in Vellum",
                    style = MaterialTheme.typography.titleLarge,
                    color = VellumColors.Ivory,
                )
            },
            text = {
                Text(
                    text = "Vellum keeps your downloaded books, bookmarks, likes, saves and reading activity in /storage/emulated/0/Vellum so they come back after clearing app data or reinstalling. Allow storage access to connect the Vellum folder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.IvoryMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = { requestVaultAccess() }) {
                    Text("Allow access", color = VellumColors.Gold)
                }
            },
            dismissButton = {
                TextButton(onClick = { storageDialogDismissed = true }) {
                    Text("Not now", color = VellumColors.Slate)
                }
            },
        )
    } else if (showZlibPrompt) {
        AlertDialog(
            onDismissRequest = { markZlibPromptShown() },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text(
                    text = "Connect Z-Library",
                    style = MaterialTheme.typography.titleLarge,
                    color = VellumColors.Ivory,
                )
            },
            text = {
                Text(
                    text = "Vellum uses Z-Library for almost everything — search, book details, reading and downloads. Connect your free account for the huge library and your personal daily quota. You can also skip and still search and use the free daily downloads without an account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.IvoryMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        markZlibPromptShown()
                        navController.navigate("zlib_login")
                    },
                ) {
                    Text("Connect Z-Library", color = VellumColors.Gold)
                }
            },
            dismissButton = {
                TextButton(onClick = { markZlibPromptShown() }) {
                    Text("No thanks", color = VellumColors.Slate)
                }
            },
        )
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
