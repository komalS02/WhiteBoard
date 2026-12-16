package com.ifp.whiteboard

import android.app.Application
import com.ifp.whiteboard.di.AppContainer

// app-wide container, created once
class WhiteboardApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
