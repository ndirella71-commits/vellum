package com.vellum.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.vellum.reader.domain.model.UserPreferences
import com.vellum.reader.ui.navigation.VellumApp
import com.vellum.reader.ui.theme.VellumAppearance
import com.vellum.reader.ui.theme.VellumFont
import com.vellum.reader.ui.theme.VellumTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as VellumApplication).container
        setContent {
            val preferences by container.preferencesRepository.observe()
                .collectAsState(initial = UserPreferences())
            VellumTheme(
                appearance = VellumAppearance.fromKey(preferences.theme),
                font = VellumFont.fromKey(preferences.appFont),
            ) {
                VellumApp(container)
            }
        }
    }
}
