package org.pwawidgets.hub

import android.app.Application

class PwaWidgetsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PwaWidgetsEngine.scheduleRefresh(this)
        PwaWidgetsEngine.seedPublicWidgets(this, PANEL_URL)
    }

    private companion object {
        const val PANEL_URL = "https://arbora.mundoterapeuta.com"
    }
}
