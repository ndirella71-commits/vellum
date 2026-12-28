package com.vellum.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.vellum.reader.ui.navigation.VellumApp
import com.vellum.reader.ui.theme.VellumTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as VellumApplication).container
        setContent {
            VellumTheme {
                VellumApp(container)
            }
        }
    }
}
