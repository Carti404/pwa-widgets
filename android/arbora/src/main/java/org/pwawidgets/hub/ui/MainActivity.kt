package org.pwawidgets.hub.ui

import android.os.Bundle
import com.google.androidbrowserhelper.trusted.LauncherActivity
import java.net.URI
import org.pwawidgets.hub.data.ManifestRepository
import org.pwawidgets.hub.data.WidgetBinding
import org.pwawidgets.hub.data.WidgetStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Arbora shell: opens the panel in a Trusted Web Activity (LauncherActivity
 * reads the URL from this activity's DEFAULT_URL meta-data; without a live
 * assetlinks.json it falls back to a Custom Tab) and seeds the manifest's
 * public widgets as pending bindings so they appear in the launcher picker
 * right after install — the app feels native: PWA as UI + widgets included.
 *
 * Authed widgets (ventas/notificaciones) bind from inside the app: the
 * panel's "Añadir widget" button opens pwawidgets://bind, which this app's
 * BindWidgetActivity handles.
 */
class MainActivity : LauncherActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        seedPublicWidgets()
    }

    /** Queue the manifest's public (auth:false) widgets as pending bindings. */
    private fun seedPublicWidgets() {
        CoroutineScope(Dispatchers.IO).launch {
            val manifest = runCatching {
                ManifestRepository().inspect(PANEL_URL).getOrNull()
            }.getOrNull() ?: return@launch
            val startUrl = manifest.startUrl
                ?.let { runCatching { URI(PANEL_URL).resolve(it).toString() }.getOrNull() }
            val pending = manifest.widgets
                .filter { !it.auth }
                .map { def ->
                    WidgetBinding(
                        pwaOrigin = PANEL_URL,
                        startUrl = startUrl,
                        definition = def,
                        token = null,
                    )
                }
            if (pending.isNotEmpty()) {
                WidgetStore(this@MainActivity).queuePendingPlacements(pending)
            }
        }
    }

    private companion object {
        const val PANEL_URL = "https://arbora.mundoterapeuta.com"
    }
}
