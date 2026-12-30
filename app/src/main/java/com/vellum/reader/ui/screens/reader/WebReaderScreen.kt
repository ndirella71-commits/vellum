package com.vellum.reader.ui.screens.reader

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Message
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vellum.reader.data.provider.zlib.ZlibConstants
import com.vellum.reader.data.provider.zlib.ZlibDomains
import com.vellum.reader.di.AppContainer
import com.vellum.reader.domain.model.Bookmark
import com.vellum.reader.ui.theme.VellumColors
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * "Read externally": the in-app provider reader for non-downloaded catalogue books. It is minted
 * inside Vellum (no browser hand-off) and keeps Save, Like and page bookmarks tied to the same
 * book record. Downloaded books always use the native reader instead.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebReaderScreen(
    container: AppContainer,
    title: String,
    url: String,
    bookId: String?,
    onBack: () -> Unit,
) {
    // Never load a clone domain: legacy links to z-library.bz are rewritten to z-lib.sk.
    val safeUrl = remember(url) { ZlibDomains.sanitizeOfficialUrl(url) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var showBookmarks by remember { mutableStateOf(false) }
    var pendingScroll by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val libraryRepository = container.libraryRepository
    val savedIds by libraryRepository.observeSavedIds().collectAsStateWithLifecycle(initialValue = emptySet())
    val likedIds by libraryRepository.observeLikedIds().collectAsStateWithLifecycle(initialValue = emptySet())
    val bookmarks by (if (bookId != null) {
        libraryRepository.observeBookmarks(bookId)
    } else {
        flowOf(emptyList<Bookmark>())
    }).collectAsStateWithLifecycle(initialValue = emptyList())
    val saved = bookId != null && bookId in savedIds
    val liked = bookId != null && bookId in likedIds

    fun bookmarkCurrentPosition() {
        val view = webView ?: return
        val id = bookId ?: return
        val scrollY = view.scrollY.coerceAtLeast(0)
        val maxScroll = (view.contentHeight - view.height).coerceAtLeast(1)
        val percent = ((scrollY.toFloat() / maxScroll) * 100f).roundToInt().coerceIn(0, 100)
        val existing = bookmarks.firstOrNull { abs(it.pageIndex - scrollY) < 80 }
        scope.launch {
            if (existing != null) {
                libraryRepository.removeBookmark(existing.id)
            } else {
                libraryRepository.addBookmark(id, scrollY, "Position $percent%")
            }
        }
    }

    BackHandler {
        val current = webView
        if (current != null && current.canGoBack()) current.goBack() else onBack()
    }

    DisposableEffect(Unit) {
        onDispose { webView?.destroy() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VellumColors.Ink),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = VellumColors.Ivory,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = VellumColors.Ivory,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "In-app provider reader",
                    style = MaterialTheme.typography.labelSmall,
                    color = VellumColors.Slate,
                )
            }
            if (bookId != null) {
                IconButton(onClick = ::bookmarkCurrentPosition) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdd,
                        contentDescription = "Bookmark this position",
                        tint = VellumColors.IvoryMuted,
                    )
                }
                IconButton(onClick = { showBookmarks = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Bookmarks,
                        contentDescription = "Bookmarks",
                        tint = if (bookmarks.isNotEmpty()) VellumColors.Gold else VellumColors.IvoryMuted,
                    )
                }
                IconButton(
                    onClick = { scope.launch { libraryRepository.setSaved(bookId, !saved) } },
                ) {
                    Icon(
                        imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (saved) "Remove from library" else "Save to library",
                        tint = if (saved) VellumColors.Gold else VellumColors.IvoryMuted,
                    )
                }
                IconButton(
                    onClick = { scope.launch { libraryRepository.setLiked(bookId, !liked) } },
                ) {
                    Icon(
                        imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (liked) "Unlike" else "Like",
                        tint = if (liked) VellumColors.Gold else VellumColors.IvoryMuted,
                    )
                }
            }
        }
        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = VellumColors.Gold,
                trackColor = VellumColors.Outline,
            )
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.setSupportMultipleWindows(true)
                    settings.userAgentString = ZlibConstants.USER_AGENT_MOBILE
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webChromeClient = object : WebChromeClient() {
                        override fun onCreateWindow(
                            view: WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: Message?,
                        ): Boolean {
                            val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                            val hostContext = view?.context ?: return false
                            val popup = WebView(hostContext)
                            popup.settings.javaScriptEnabled = true
                            popup.settings.domStorageEnabled = true
                            popup.webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    v: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val target = request?.url?.toString() ?: return false
                                    view?.loadUrl(target)
                                    popup.destroy()
                                    return true
                                }
                            }
                            transport.webView = popup
                            resultMsg.sendToTarget()
                            return true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            loading = true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                            pendingScroll?.let { y ->
                                view?.scrollTo(0, y)
                                pendingScroll = null
                            }
                        }
                    }
                    loadUrl(safeUrl)
                    webView = this
                }
            },
        )
    }

    if (showBookmarks) {
        ModalBottomSheet(
            onDismissRequest = { showBookmarks = false },
            containerColor = VellumColors.Surface,
            contentColor = VellumColors.Ivory,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text("Bookmarks", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
                Spacer(Modifier.height(8.dp))
                if (bookmarks.isEmpty()) {
                    Text(
                        text = "No bookmarks yet. Tap the bookmark icon in the top bar to save your position.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Slate,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        items(bookmarks, key = { it.id }) { bookmark ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showBookmarks = false
                                        val current = webView
                                        if (current != null) current.scrollTo(0, bookmark.pageIndex) else pendingScroll = bookmark.pageIndex
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bookmark,
                                    contentDescription = null,
                                    tint = VellumColors.Gold,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = bookmark.label.ifBlank { "Position" },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = VellumColors.Ivory,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { scope.launch { libraryRepository.removeBookmark(bookmark.id) } }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Delete bookmark",
                                        tint = VellumColors.Slate,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
