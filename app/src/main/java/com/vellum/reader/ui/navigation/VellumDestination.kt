package com.vellum.reader.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.graphics.vector.ImageVector

/** The five persistent bottom destinations. */
enum class VellumDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    Home("home", "Home", Icons.Outlined.Home),
    Discover("discover", "Discover", Icons.Outlined.Explore),
    Library("library", "Library", Icons.Outlined.MenuBook),
    Summaries("summaries", "Summaries", Icons.Outlined.AutoStories),
    Profile("profile", "Profile", Icons.Outlined.Person),
}
