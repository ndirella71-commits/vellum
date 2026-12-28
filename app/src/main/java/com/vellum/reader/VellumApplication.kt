package com.vellum.reader

import android.app.Application
import com.vellum.reader.di.AppContainer

class VellumApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
