package org.pwawidgets.hub

import android.app.Application
import org.pwawidgets.hub.widget.WidgetRefreshScheduler

class PwaWidgetsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WidgetRefreshScheduler.enqueue(this)
    }
}
