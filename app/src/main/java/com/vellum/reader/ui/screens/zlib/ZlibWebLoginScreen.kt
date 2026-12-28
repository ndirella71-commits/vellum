package com.vellum.reader.ui.screens.zlib

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vellum.reader.data.provider.zlib.ZlibConstants
import com.vellum.reader.data.provider.zlib.ZlibCookieParser
import com.vellum.reader.data.provider.zlib.ZlibFinalizeResult
import com.vellum.reader.data.provider.zlib.ZlibLoginFinalizer
import com.vellum.reader.data.provider.zlib.ZlibSession
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.theme.VellumColors
import kotlinx.coroutines.launch

private enum class LoginPhase { Loading, AwaitingLogin, Finalizing, NeedsPersonalDomain, Error, Done }

/**
 * Webview-only Z-Library login. The user signs in through the site's own form; the component
 * watches for BOTH remix cookies, then probes domains, seeds quota and stores the encrypted
 * session. It never calls /eapi/user/login and never handles an email or password itself.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ZlibWebLoginScreen(
    appUserId: String,
    finalizer: ZlibLoginFinalizer,
    onComplete: (ZlibSession) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    initialPersonalDomain: String? = null,
) {
    var phase by remember { mutableStateOf(LoginPhase.Loading) }
    var finalizeStarted by remember { mutableStateOf(false) }
    var capturedCookies by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var personalDomainInput by remember { mutableStateOf(initialPersonalDomain.orEmpty()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val scope = rememberCoroutineScope()

    fun runFinalize(cookies: Map<String, String>, personalDomain: String?) {
        phase = LoginPhase.Finalizing
        errorMessage = null
        scope.launch {
            when (val result = finalizer.finalize(appUserId, cookies, personalDomain)) {
                is ZlibFinalizeResult.Complete -> {
                    phase = LoginPhase.Done
                    onComplete(result.session)
                }
                is ZlibFinalizeResult.NeedsPersonalDomain -> {
                    phase = LoginPhase.NeedsPersonalDomain
                }
                is ZlibFinalizeResult.Failed -> {
                    errorMessage = result.message
                    phase = LoginPhase.Error
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { webView?.destroy() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VellumColors.Ink),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sign in to Z-Library",
                        style = MaterialTheme.typography.titleLarge,
                        color = VellumColors.Ivory,
                    )
                    Text(
                        text = "Use the site's own login form. Your session stays encrypted on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Slate,
                    )
                }
                IconButton(onClick = onCancel) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = VellumColors.Ivory,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = ZlibConstants.USER_AGENT_MOBILE
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (phase == LoginPhase.Loading) phase = LoginPhase.AwaitingLogin
                                    if (finalizeStarted) return
                                    val header = CookieManager.getInstance()
                                        .getCookie(url ?: ZlibConstants.LOGIN_ENTRY_URL)
                                    val cookies = ZlibCookieParser.parse(header)
                                    if (ZlibCookieParser.hasLoginCookies(cookies)) {
                                        finalizeStarted = true
                                        capturedCookies = cookies
                                        runFinalize(cookies, initialPersonalDomain)
                                    }
                                }
                            }
                            loadUrl(ZlibConstants.LOGIN_ENTRY_URL)
                            webView = this
                        }
                    },
                )

                if (phase == LoginPhase.Finalizing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(VellumColors.Ink.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(color = VellumColors.Gold)
                            Text(
                                text = "Securing your session…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = VellumColors.Ivory,
                            )
                        }
                    }
                }

                if (phase == LoginPhase.Error) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(VellumColors.Ink.copy(alpha = 0.86f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = errorMessage ?: "Sign-in failed.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = VellumColors.Ivory,
                                textAlign = TextAlign.Center,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                GhostButton(text = "Cancel", onClick = onCancel)
                                GoldButton(
                                    text = "Retry",
                                    onClick = { runFinalize(capturedCookies, initialPersonalDomain) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (phase == LoginPhase.NeedsPersonalDomain) {
        AlertDialog(
            onDismissRequest = onCancel,
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text(
                    text = "Personal domain",
                    style = MaterialTheme.typography.titleLarge,
                    color = VellumColors.Ivory,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter the domain Z-Library emailed you at registration. It is required for downloads.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.IvoryMuted,
                    )
                    OutlinedTextField(
                        value = personalDomainInput,
                        onValueChange = { personalDomainInput = it },
                        singleLine = true,
                        placeholder = {
                            Text(text = "your-domain.example", color = VellumColors.Slate)
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VellumColors.Gold,
                            unfocusedBorderColor = VellumColors.Outline,
                            focusedTextColor = VellumColors.Ivory,
                            unfocusedTextColor = VellumColors.Ivory,
                            cursorColor = VellumColors.Gold,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val normalized = ZlibLoginFinalizer.normalizeDomain(personalDomainInput)
                        if (normalized != null) {
                            runFinalize(capturedCookies, normalized)
                        } else {
                            errorMessage = "Enter a valid domain, e.g. your-domain.example"
                        }
                    },
                ) {
                    Text(text = "Save", color = VellumColors.Gold)
                }
            },
            dismissButton = {
                TextButton(onClick = onCancel) {
                    Text(text = "Cancel", color = VellumColors.Slate)
                }
            },
        )
    }
}
