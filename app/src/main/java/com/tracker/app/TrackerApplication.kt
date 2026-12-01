package com.tracker.app

import android.app.Application

class TrackerApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        com.tracker.app.widget.WidgetUpdater.refreshAllAsync(this)
    }
}
