package org.pwawidgets.hub

import android.content.Context
import androidx.glance.appwidget.updateAll
import java.net.URI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.pwawidgets.hub.data.ManifestRepository
import org.pwawidgets.hub.data.WidgetBinding
import org.pwawidgets.hub.data.WidgetStore
import org.pwawidgets.hub.widget.PwaWidget
import org.pwawidgets.hub.widget.WidgetRefreshScheduler

/**
 * Shared engine services for shell apps. A branded shell (the Arbora model)
 * wires this in its Application.onCreate; the generic hub schedules refresh
 * only.
 */
object PwaWidgetsEngine {

    /** Periodic refresh loop — call from Application.onCreate. */
    fun scheduleRefresh(context: Context) {
        WidgetRefreshScheduler.enqueue(context)
    }

    /**
     * Seeds the public (`auth:false`) widgets declared by the shell's panel
     * manifest as pending placements, then re-renders so already-placed
     * widgets claim their tag-matched binding. Shell app:
     *
     *   class MyApp : Application() {
     *       override fun onCreate() {
     *           super.onCreate()
     *           PwaWidgetsEngine.scheduleRefresh(this)
     *           PwaWidgetsEngine.seedPublicWidgets(this, "https://panel.example.com")
     *       }
     *   }
     */
    fun seedPublicWidgets(context: Context, panelUrl: String) {
        CoroutineScope(Dispatchers.IO).launch {
            val manifest = runCatching {
                ManifestRepository().inspect(panelUrl).getOrNull()
            }.getOrNull() ?: return@launch
            val startUrl = manifest.startUrl
                ?.let { runCatching { URI(panelUrl).resolve(it).toString() }.getOrNull() }
            val pending = manifest.widgets
                .filter { !it.auth }
                .map { def ->
                    // Relative `data` (e.g. /api/widgets/catalog) must be
                    // absolute before the fetcher's https:// check sees it.
                    val resolved = def.copy(
                        data = runCatching {
                            URI(panelUrl).resolve(def.data).toString()
                        }.getOrDefault(def.data),
                    )
                    WidgetBinding(
                        pwaOrigin = panelUrl,
                        startUrl = startUrl,
                        definition = resolved,
                        token = null,
                    )
                }
            if (pending.isNotEmpty()) {
                WidgetStore(context).queuePendingPlacements(pending)
                // Widgets placed before this seed ran stay unbound until the
                // next render — re-render now so their tag-aware claim lands.
                PwaWidget().updateAll(context)
            }
        }
    }
}
