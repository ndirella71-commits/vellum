package com.vellum.reader.ui.screens.profile

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.BuildConfig
import com.vellum.reader.di.AppContainer
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.components.QuotaBadge
import com.vellum.reader.ui.components.SectionHeader
import com.vellum.reader.ui.theme.PlayfairFamily
import com.vellum.reader.ui.theme.VellumAppearance
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumFont
import com.vellum.reader.ui.theme.VellumSpacing
import kotlin.math.roundToInt

@Composable
fun ProfileScreen(
    container: AppContainer,
    onOpenZlibLogin: () -> Unit,
    onOpenDiscover: () -> Unit,
    reselectSignal: Int = 0,
) {
    val context = LocalContext.current
    val viewModel: ProfileViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                ProfileViewModel(
                    context = context.applicationContext,
                    preferencesRepository = container.preferencesRepository,
                    libraryRepository = container.libraryRepository,
                    statsRepository = container.statsRepository,
                    zlibSessionManager = container.zlibSessionManager,
                    authRepository = container.authRepository,
                    syncRepository = container.syncRepository,
                    searchRepository = container.bookSearchRepository,
                    supabaseConfig = container.supabaseConfig,
                    vault = container.vellumVault,
                    summaryRepository = container.summaryRepository,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showGoalDialog by remember { mutableStateOf(false) }
    var goalDraft by remember { mutableStateOf(30f) }
    var showDomainDialog by remember { mutableStateOf(false) }
    var showRemoveAllDialog by remember { mutableStateOf(false) }
    var showAppearanceDialog by remember { mutableStateOf(false) }
    var showFontDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var reminderHourInput by remember { mutableStateOf("20") }
    var reminderMinuteInput by remember { mutableStateOf("00") }
    var domainInput by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()

    LaunchedEffect(reselectSignal) {
        if (reselectSignal > 0) scrollState.animateScrollTo(0)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.setNotificationsEnabled(true)
        } else {
            viewModel.showMessage("Notification permission denied. Reminders stay off.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = VellumSpacing.screenHorizontal),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Profile",
            style = MaterialTheme.typography.displaySmall,
            color = VellumColors.Ivory,
        )
        Text(
            text = "Your reading life",
            style = MaterialTheme.typography.bodySmall,
            color = VellumColors.Slate,
        )

        Spacer(Modifier.height(18.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(50))
                        .background(VellumColors.Gold.copy(alpha = 0.16f))
                        .border(1.dp, VellumColors.Gold.copy(alpha = 0.4f), RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "V",
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = PlayfairFamily),
                        color = VellumColors.Gold,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.authUser?.email ?: "Reader",
                        style = MaterialTheme.typography.titleLarge,
                        color = VellumColors.Ivory,
                    )
                    Text(
                        text = if (state.authUser != null) "Signed in · cloud sync ready" else "Local profile",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Slate,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ProfileStat(value = state.bookCount.toString(), label = "Books")
                ProfileStat(value = "${state.totalMinutes}m", label = "Reading")
                ProfileStat(value = state.booksFinished.toString(), label = "Finished")
                ProfileStat(value = state.importedCount.toString(), label = "On device")
            }
        }

        if (state.message != null) {
            Spacer(Modifier.height(12.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = state.message.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Ivory,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::clearMessage) {
                        Text("Dismiss", color = VellumColors.Gold)
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(title = "Preferences")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SettingRow(
                icon = Icons.Outlined.Palette,
                title = "Appearance",
                trailing = VellumAppearance.fromKey(state.preferences.theme).label,
                onClick = { showAppearanceDialog = true },
            )
            SettingRow(
                icon = Icons.Outlined.FontDownload,
                title = "Font",
                trailing = VellumFont.fromKey(state.preferences.appFont).label,
                onClick = { showFontDialog = true },
            )
            SettingRow(
                icon = Icons.Outlined.Schedule,
                title = "Daily reading goal",
                trailing = "${state.preferences.dailyGoalMinutes} min",
                onClick = {
                    goalDraft = state.preferences.dailyGoalMinutes.toFloat()
                    showGoalDialog = true
                },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsNone,
                    contentDescription = null,
                    tint = VellumColors.Gold,
                    modifier = Modifier.size(20.dp),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            reminderHourInput = "%02d".format(state.preferences.reminderHour)
                            reminderMinuteInput = "%02d".format(state.preferences.reminderMinute)
                            showReminderDialog = true
                        },
                ) {
                    Text(
                        text = "Reading reminders",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VellumColors.Ivory,
                    )
                    Text(
                        text = "A gentle daily nudge at %02d:%02d — tap to change".format(
                            state.preferences.reminderHour,
                            state.preferences.reminderMinute,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = VellumColors.Slate,
                    )
                }
                Switch(
                    checked = state.preferences.notificationsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                viewModel.setNotificationsEnabled(true)
                            } else {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            viewModel.setNotificationsEnabled(enabled)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VellumColors.OnGold,
                        checkedTrackColor = VellumColors.Gold,
                    ),
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(title = "Z-Library")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            val session = state.zlibSession
            if (session == null) {
                Text(
                    text = "Not connected",
                    style = MaterialTheme.typography.titleMedium,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = "Search Z-Library and use 5 free downloads per day without signing in. Sign in with your email and password for your personal daily quota; the session token is encrypted on this device and never synced.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                GoldButton(
                    text = "Sign in to Z-Library",
                    onClick = onOpenZlibLogin,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                GhostButton(
                    text = "Search books",
                    onClick = onOpenDiscover,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.email.ifBlank { "Connected" },
                            style = MaterialTheme.typography.titleMedium,
                            color = VellumColors.Ivory,
                        )
                        Text(
                            text = if (session.isExpired) "Session expired — sign in again" else "Connected on this device",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (session.isExpired) VellumColors.Error else VellumColors.Success,
                        )
                    }
                    QuotaBadge(quota = session.quota)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Personal domain",
                            style = MaterialTheme.typography.labelSmall,
                            color = VellumColors.Slate,
                        )
                        Text(
                            text = session.personalDomain.ifBlank { "Not set (using main domain)" },
                            style = MaterialTheme.typography.bodySmall,
                            color = VellumColors.IvoryMuted,
                        )
                    }
                    TextButton(
                        onClick = {
                            domainInput = session.personalDomain
                            showDomainDialog = true
                        },
                    ) {
                        Text("Edit", color = VellumColors.Gold)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (session.isExpired) {
                        GoldButton(
                            text = "Reconnect",
                            onClick = onOpenZlibLogin,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    GhostButton(
                        text = "Sign out",
                        onClick = viewModel::signOutZlib,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                GhostButton(
                    text = "Search books",
                    onClick = onOpenDiscover,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(title = "Account")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            if (!state.supabaseConfigured) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = VellumColors.Slate,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cloud sync not configured",
                            style = MaterialTheme.typography.titleSmall,
                            color = VellumColors.Ivory,
                        )
                        Text(
                            text = "Add VELLUM_SUPABASE_URL and VELLUM_SUPABASE_ANON_KEY to enable accounts and sync. The app works fully offline without them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = VellumColors.Slate,
                        )
                    }
                }
            } else if (state.authUser == null) {
                Text(
                    text = "Sign in to sync your library across devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    singleLine = true,
                    label = { Text("Email") },
                    colors = profileFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    colors = profileFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GoldButton(
                        text = if (state.authLoading) "Signing in…" else "Sign in",
                        onClick = { viewModel.signIn(email, password) },
                        enabled = !state.authLoading,
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton(
                        text = "Create account",
                        onClick = { viewModel.signUp(email, password) },
                        enabled = !state.authLoading,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.authUser?.email.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            color = VellumColors.Ivory,
                        )
                        Text(
                            text = "${state.pendingSync} pending sync ${if (state.pendingSync == 1) "action" else "actions"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = VellumColors.Slate,
                        )
                    }
                    GhostButton(text = "Sign out", onClick = viewModel::signOut)
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(title = "Storage")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SettingRow(
                icon = Icons.Outlined.Storage,
                title = "Files on device",
                trailing = state.importedCount.toString(),
            )
            SettingRow(
                icon = Icons.Outlined.Storage,
                title = "Vellum folder",
                trailing = "/storage/emulated/0/Vellum",
            )
            SettingRow(
                icon = Icons.Outlined.DeleteSweep,
                title = "Clear search history",
                trailing = "Clear",
                onClick = viewModel::clearSearchHistory,
            )
            Spacer(Modifier.height(6.dp))
            GhostButton(
                text = "Remove all data",
                onClick = { showRemoveAllDialog = true },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "Deletes downloaded books, likes, saves, bookmarks, reading progress and activity from this device and from the Vellum folder. Nothing is removed until you confirm here.",
                style = MaterialTheme.typography.labelSmall,
                color = VellumColors.Slate,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            )
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(title = "About")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SettingRow(
                icon = Icons.Outlined.Info,
                title = "Version",
                trailing = BuildConfig.VERSION_NAME,
            )
            SettingRow(
                icon = Icons.Outlined.Tune,
                title = "Build",
                trailing = "Phase 3",
            )
        }
        Spacer(Modifier.height(28.dp))
    }

    if (showGoalDialog) {
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text("Daily reading goal", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${goalDraft.roundToInt()} minutes",
                        style = MaterialTheme.typography.titleMedium,
                        color = VellumColors.Gold,
                    )
                    Slider(
                        value = goalDraft,
                        onValueChange = { goalDraft = it },
                        valueRange = 5f..120f,
                        colors = SliderDefaults.colors(
                            thumbColor = VellumColors.Gold,
                            activeTrackColor = VellumColors.Gold,
                            inactiveTrackColor = VellumColors.Outline,
                        ),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setDailyGoalMinutes(goalDraft.roundToInt())
                        showGoalDialog = false
                    },
                ) {
                    Text("Save", color = VellumColors.Gold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoalDialog = false }) {
                    Text("Cancel", color = VellumColors.Slate)
                }
            },
        )
    }

    if (showAppearanceDialog) {
        val current = VellumAppearance.fromKey(state.preferences.theme)
        AlertDialog(
            onDismissRequest = { showAppearanceDialog = false },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text("Appearance", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    VellumAppearance.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setAppearance(option.key)
                                    showAppearanceDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RadioButton(
                                selected = current == option,
                                onClick = {
                                    viewModel.setAppearance(option.key)
                                    showAppearanceDialog = false
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = VellumColors.Gold,
                                    unselectedColor = VellumColors.Slate,
                                ),
                            )
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = VellumColors.Ivory,
                            )
                            if (option == VellumAppearance.System) {
                                Text(
                                    text = "follows device",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VellumColors.Slate,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppearanceDialog = false }) {
                    Text("Close", color = VellumColors.Gold)
                }
            },
        )
    }

    if (showFontDialog) {
        val currentFont = VellumFont.fromKey(state.preferences.appFont)
        AlertDialog(
            onDismissRequest = { showFontDialog = false },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text("Font", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Free open-license fonts bundled with Vellum. The chosen font applies across the app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.IvoryMuted,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    VellumFont.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setAppFont(option.key)
                                    showFontDialog = false
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RadioButton(
                                selected = currentFont == option,
                                onClick = {
                                    viewModel.setAppFont(option.key)
                                    showFontDialog = false
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = VellumColors.Gold,
                                    unselectedColor = VellumColors.Slate,
                                ),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VellumColors.Ivory,
                                )
                                Text(
                                    text = option.license,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VellumColors.Slate,
                                )
                            }
                            Text(
                                text = "Aa",
                                style = MaterialTheme.typography.titleMedium,
                                color = VellumColors.IvoryMuted,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFontDialog = false }) {
                    Text("Close", color = VellumColors.Gold)
                }
            },
        )
    }

    if (showReminderDialog) {
        AlertDialog(
            onDismissRequest = { showReminderDialog = false },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text("Reading reminder time", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose any time of day for your daily nudge (24-hour clock).",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.IvoryMuted,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = reminderHourInput,
                            onValueChange = { value -> reminderHourInput = value.filter { it.isDigit() }.take(2) },
                            label = { Text("Hour (0-23)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = profileFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        Text(":", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
                        OutlinedTextField(
                            value = reminderMinuteInput,
                            onValueChange = { value -> reminderMinuteInput = value.filter { it.isDigit() }.take(2) },
                            label = { Text("Minute") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = profileFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val hour = reminderHourInput.toIntOrNull()?.coerceIn(0, 23)
                        val minute = reminderMinuteInput.toIntOrNull()?.coerceIn(0, 59)
                        if (hour != null && minute != null) {
                            viewModel.setReminderTime(hour, minute)
                            showReminderDialog = false
                        } else {
                            viewModel.showMessage("Enter an hour 0-23 and a minute 0-59.")
                        }
                    },
                ) {
                    Text("Save", color = VellumColors.Gold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReminderDialog = false }) {
                    Text("Cancel", color = VellumColors.Slate)
                }
            },
        )
    }

    if (showRemoveAllDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveAllDialog = false },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text("Remove all data", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
            },
            text = {
                Text(
                    text = "This permanently deletes downloaded books, likes, saves, bookmarks, reading progress, collections and activity from this device and from /storage/emulated/0/Vellum. It also signs you out of Z-Library. This cannot be undone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.IvoryMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRemoveAllDialog = false
                        viewModel.removeAllData()
                    },
                ) {
                    Text("Remove everything", color = VellumColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveAllDialog = false }) {
                    Text("Cancel", color = VellumColors.Slate)
                }
            },
        )
    }

    if (showDomainDialog) {
        AlertDialog(
            onDismissRequest = { showDomainDialog = false },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text("Personal domain", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Optional. Only needed if Z-Library emailed you one; leave empty to use the main domain.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.IvoryMuted,
                    )
                    OutlinedTextField(
                        value = domainInput,
                        onValueChange = { domainInput = it },
                        singleLine = true,
                        placeholder = { Text("your-domain.example", color = VellumColors.Slate) },
                        colors = profileFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setPersonalDomain(domainInput)
                        showDomainDialog = false
                    },
                ) {
                    Text("Save", color = VellumColors.Gold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDomainDialog = false }) {
                    Text("Cancel", color = VellumColors.Slate)
                }
            },
        )
    }
}

@Composable
private fun ProfileStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = VellumColors.Ivory,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = VellumColors.Slate,
        )
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    trailing: String,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = VellumColors.Gold,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = VellumColors.Ivory,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = trailing,
            style = MaterialTheme.typography.labelMedium,
            color = if (onClick != null) VellumColors.Gold else VellumColors.Slate,
        )
    }
}

@Composable
private fun profileFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = VellumColors.Gold,
    unfocusedBorderColor = VellumColors.Outline,
    focusedTextColor = VellumColors.Ivory,
    unfocusedTextColor = VellumColors.Ivory,
    cursorColor = VellumColors.Gold,
    focusedLabelColor = VellumColors.Gold,
    unfocusedLabelColor = VellumColors.Slate,
)
