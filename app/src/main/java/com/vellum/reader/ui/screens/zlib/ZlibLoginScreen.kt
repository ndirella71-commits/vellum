package com.vellum.reader.ui.screens.zlib

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.vellum.reader.di.AppContainer
import kotlinx.coroutines.launch

/** Full-screen route wrapper around the reusable webview login component. */
@Composable
fun ZlibLoginScreen(
    container: AppContainer,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    ZlibWebLoginScreen(
        appUserId = container.localAppUserId,
        finalizer = container.zlibLoginFinalizer,
        onComplete = { session ->
            scope.launch {
                container.zlibSessionManager.save(session)
                onDone()
            }
        },
        onCancel = onDone,
    )
}
