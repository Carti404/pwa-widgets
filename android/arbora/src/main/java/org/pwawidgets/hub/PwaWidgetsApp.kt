package org.pwawidgets.hub

import android.app.Application
import java.net.URI
import androidx.glance.appwidget.updateAll
import org.pwawidgets.hub.data.ManifestRepository
import org.pwawidgets.hub.data.WidgetBinding
import org.pwawidgets.hub.data.WidgetStore
import org.pwawidgets.hub.widget.PwaWidget
import org.pwawidgets.hub.widget.WidgetRefreshScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PwaWidgetsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WidgetRefreshScheduler.enqueue(this)
        seedPublicWidgets()
    }

    /** Encola los widgets públicos (auth:false) del manifest del panel. */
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
                    // Relative `data` (e.g. /api/widgets/catalog) must be
                    // absolute before the fetcher's https:// check sees it.
                    val resolved = def.copy(
                        data = runCatching {
                            URI(PANEL_URL).resolve(def.data).toString()
                        }.getOrDefault(def.data),
                    )
                    WidgetBinding(
                        pwaOrigin = PANEL_URL,
                        startUrl = startUrl,
                        definition = resolved,
                        token = null,
                    )
                }
            if (pending.isNotEmpty()) {
                WidgetStore(this@PwaWidgetsApp).queuePendingPlacements(pending)
                // Widgets placed before this seed ran stay unbound until the
                // next render — re-render now so their tag-aware claim lands.
                PwaWidget().updateAll(this@PwaWidgetsApp)
            }
        }
    }

    private companion object {
        const val PANEL_URL = "https://arbora.mundoterapeuta.com"
    }
}
