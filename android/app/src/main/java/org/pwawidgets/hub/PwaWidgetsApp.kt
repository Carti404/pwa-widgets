package org.pwawidgets.hub

import android.app.Application

class PwaWidgetsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PwaWidgetsEngine.scheduleRefresh(this)
    }
}
