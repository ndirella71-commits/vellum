package com.vellum.reader.ui.screens.zlib

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.data.provider.zlib.ZlibConstants
import com.vellum.reader.data.provider.zlib.ZlibProvider
import com.vellum.reader.di.AppContainer
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.theme.VellumColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ZlibReaderUiState(
    val loading: Boolean = true,
    val url: String? = null,
    val error: String? = null,
)

class ZlibReaderViewModel(
    private val sha256: String,
    private val provider: ZlibProvider,
) : ViewModel() {

    private val _state = MutableStateFlow(ZlibReaderUiState())
    val uiState: StateFlow<ZlibReaderUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.value = ZlibReaderUiState(loading = true)
        viewModelScope.launch {
            runCatching { provider.readerUrl(sha256) }
                .onSuccess { url -> _state.value = ZlibReaderUiState(loading = false, url = url) }
                .onFailure { error ->
                    _state.value = ZlibReaderUiState(
                        loading = false,
                        error = error.message ?: "Could not open the online reader.",
                    )
                }
        }
    }
}

/** Zero-quota Z-Library online reader: {readerDomain}/?source={sha256} in a WebView. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ZlibReaderScreen(
    container: AppContainer,
    sha256: String,
    onBack: () -> Unit,
) {
    val viewModel: ZlibReaderViewModel = viewModel(
        key = "zlib-reader-$sha256",
        factory = viewModelFactory {
            initializer { ZlibReaderViewModel(sha256, container.zlibProvider) }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var webView by remember { mutableStateOf<WebView?>(null) }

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
                .padding(horizontal = 8.dp, vertical = 6.dp),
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
                    text = "Z-Library Reader",
                    style = MaterialTheme.typography.titleMedium,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = "Zero-quota online reader",
                    style = MaterialTheme.typography.labelSmall,
                    color = VellumColors.Slate,
                )
            }
        }

        when {
            state.loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = VellumColors.Gold)
                }
            }
            state.error != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(28.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = state.error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = VellumColors.Ivory,
                    )
                    Box(Modifier.padding(top = 16.dp)) {
                        GhostButton(text = "Retry", onClick = viewModel::load)
                    }
                }
            }
            state.url != null -> {
                val url = state.url.orEmpty()
                key(url) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        factory = { context ->
                            WebView(context).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.javaScriptCanOpenWindowsAutomatically = true
                                settings.setSupportMultipleWindows(true)
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                    settings.safeBrowsingEnabled = false
                                }
                                settings.userAgentString = ZlibConstants.USER_AGENT_MOBILE
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webChromeClient = object : android.webkit.WebChromeClient() {
                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: android.os.Message?,
                                    ): Boolean {
                                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                        val hostContext = view?.context ?: return false
                                        val popup = WebView(hostContext)
                                        popup.settings.javaScriptEnabled = true
                                        popup.settings.domStorageEnabled = true
                                        popup.webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                v: WebView?,
                                                request: android.webkit.WebResourceRequest?,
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
                                webViewClient = WebViewClient()
                                loadUrl(url)
                                webView = this
                            }
                        },
                    )
                }
            }
        }
    }
}
