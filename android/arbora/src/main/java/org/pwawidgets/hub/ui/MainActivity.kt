package org.pwawidgets.hub.ui

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import androidx.browser.trusted.TrustedWebActivityIntentBuilder
import androidx.browser.trusted.TwaLauncher
import java.net.URI
import org.pwawidgets.hub.data.ManifestRepository
import org.pwawidgets.hub.data.WidgetBinding
import org.pwawidgets.hub.data.WidgetStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Arbora shell: abre el panel en Trusted Web Activity y siembra el widget
 * público del catálogo para que aparezca en el picker del launcher tras
 * instalar — la app se siente nativa: PWA como UI + widgets incluidos.
 *
 * Los widgets con auth (ventas/notificaciones) se atan desde la propia app:
 * el botón "Añadir widget" del panel abre pwawidgets://bind dentro del TWA.
 */
class MainActivity : Activity() {

    private var twa: TwaLauncher? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launcher = TwaLauncher(this)
        twa = launcher
        launcher.launch(
            TrustedWebActivityIntentBuilder(Uri.parse(PANEL_URL)).build(),
        )
        seedPublicWidgets()
    }

    override fun onDestroy() {
        twa?.destroy()
        twa = null
        super.onDestroy()
    }

    /** Encola como pendings los widgets del manifest que no requieren token. */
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
