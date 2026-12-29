package com.vellum.reader.ui.screens.zlib

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.di.AppContainer
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumSpacing

/**
 * Native Z-Library sign-in. Form-encoded POST to /eapi/user/login from the app; no embedded browser,
 * no external browser, no cookie capture. The password is never persisted.
 */
@Composable
fun ZlibLoginScreen(
    container: AppContainer,
    onDone: () -> Unit,
    onCancel: () -> Unit,
) {
    val viewModel: ZlibLoginViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ZlibLoginViewModel(container.zlibAuthRepository) }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showPassword by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.done.collect { onDone() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = VellumSpacing.screenHorizontal),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = VellumColors.Ivory,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Z-Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = "Sign in with your Z-Library account",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            if (state.needsPersonalDomain) {
                Text(
                    text = "Personal domain (optional)",
                    style = MaterialTheme.typography.titleLarge,
                    color = VellumColors.Ivory,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Z-Library only emails a personal download domain to some accounts. Leave this empty to use the main Z-Library host for downloads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = state.personalDomain,
                    onValueChange = viewModel::onPersonalDomainChange,
                    singleLine = true,
                    label = { Text("Personal domain (from your Z-Library registration email)") },
                    placeholder = { Text("your-domain.example", color = VellumColors.Slate) },
                    colors = loginFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                state.error?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Error,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton(
                        text = "Skip",
                        onClick = { viewModel.submitPersonalDomain(skip = true) },
                        enabled = !state.loading,
                        modifier = Modifier.weight(1f),
                    )
                    GoldButton(
                        text = if (state.loading) "Saving…" else "Save",
                        onClick = { viewModel.submitPersonalDomain(skip = false) },
                        enabled = !state.loading,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                OutlinedTextField(
                    value = state.email,
                    onValueChange = viewModel::onEmailChange,
                    singleLine = true,
                    enabled = !state.loading,
                    label = { Text("Email") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    ),
                    colors = loginFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.password,
                    onValueChange = viewModel::onPasswordChange,
                    singleLine = true,
                    enabled = !state.loading,
                    label = { Text("Password") },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                tint = VellumColors.Slate,
                            )
                        }
                    },
                    colors = loginFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.needsCode) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.code,
                        onValueChange = viewModel::onCodeChange,
                        singleLine = true,
                        enabled = !state.loading,
                        label = { Text("Verification code") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        colors = loginFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                state.fieldError?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Error,
                    )
                }
                state.error?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Error,
                    )
                }
                Spacer(Modifier.height(16.dp))
                GoldButton(
                    text = if (state.loading) "Signing in…" else "Sign in",
                    onClick = viewModel::submit,
                    enabled = !state.loading,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.networkError) {
                    Spacer(Modifier.height(8.dp))
                    GhostButton(
                        text = "Retry",
                        onClick = viewModel::retryNetwork,
                        enabled = !state.loading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        val uriHandler = LocalUriHandler.current
        Text(
            text = "Don't have a Z-Library account? Go to https://z-lib.sk and create a new account if you don't have one.",
            style = MaterialTheme.typography.bodySmall,
            color = VellumColors.Gold,
            modifier = Modifier.clickable {
                runCatching { uriHandler.openUri("https://z-lib.sk") }
            },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Vellum never stores your password. Only the Z-Library session token is kept, encrypted on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = VellumColors.Slate,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun loginFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = VellumColors.Gold,
    unfocusedBorderColor = VellumColors.Outline,
    focusedTextColor = VellumColors.Ivory,
    unfocusedTextColor = VellumColors.Ivory,
    disabledTextColor = VellumColors.IvoryMuted,
    cursorColor = VellumColors.Gold,
    focusedLabelColor = VellumColors.Gold,
    unfocusedLabelColor = VellumColors.Slate,
)
