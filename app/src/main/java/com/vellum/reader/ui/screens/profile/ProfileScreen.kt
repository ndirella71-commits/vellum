package com.vellum.reader.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.vellum.reader.BuildConfig
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.SectionHeader
import com.vellum.reader.ui.theme.PlayfairFamily
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumSpacing

/** Phase 0 structural shell. Accounts, sync and preferences UI arrive in Phase 5. */
@Composable
fun ProfileScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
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
                        text = "Local profile",
                        style = MaterialTheme.typography.titleLarge,
                        color = VellumColors.Ivory,
                    )
                    Text(
                        text = "Accounts and cross-device sync arrive in Phase 5.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Slate,
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(title = "Preferences")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SettingRow(
                icon = Icons.Outlined.Palette,
                title = "Appearance",
                trailing = "Midnight",
            )
            SettingRow(
                icon = Icons.Outlined.Tune,
                title = "Reading preferences",
                trailing = "Defaults",
            )
            SettingRow(
                icon = Icons.Outlined.NotificationsNone,
                title = "Notifications",
                trailing = "Off",
            )
            SettingRow(
                icon = Icons.Outlined.Storage,
                title = "Storage",
                trailing = "On device",
            )
            SettingRow(
                icon = Icons.Outlined.CloudOff,
                title = "Cloud sync",
                trailing = "Not configured",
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
                icon = Icons.Outlined.Info,
                title = "Build",
                trailing = "Phase 0",
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    trailing: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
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
            color = VellumColors.Slate,
        )
    }
}
