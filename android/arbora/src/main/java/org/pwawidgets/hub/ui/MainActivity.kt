package org.pwawidgets.hub.ui

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Arbora shell: abre el panel en una Custom Tab (la PWA como app) y termina —
 * el widget engine vive en el mismo APK, con bindings sembrados por
 * [org.pwawidgets.hub.PwaWidgetsApp]. Una vez verificado el dominio con
 * assetlinks.json, Android abre este link fullscreen sin barra.
 */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CustomTabsIntent.Builder()
            .setShowTitle(false)
            .build()
            .launchUrl(this, Uri.parse(PANEL_URL))
        finish()
    }

    private companion object {
        const val PANEL_URL = "https://arbora.mundoterapeuta.com"
    }
}
