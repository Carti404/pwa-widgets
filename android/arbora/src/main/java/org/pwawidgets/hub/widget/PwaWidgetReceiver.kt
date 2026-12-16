package org.pwawidgets.hub.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.pwawidgets.hub.data.WidgetStore

/** Maps between GlanceId and the integer appWidgetId used by WidgetStore. */
object WidgetIds {
    suspend fun appWidgetIds(context: Context): List<Int> =
        GlanceAppWidgetManager(context).getGlanceIds(PwaWidget::class.java)
            .mapNotNull { (it as? AppWidgetId)?.appWidgetId }

    fun fromGlance(id: GlanceId): Int? = (id as? AppWidgetId)?.appWidgetId

    /** Tag of the receiver class that owns this instance (null = generic). */
    fun providerTag(context: Context, appWidgetId: Int): String? {
        val cn = runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId)?.provider
        }.getOrNull() ?: return null
        return runCatching {
            Class.forName(cn.className).getDeclaredConstructor()
                .newInstance() as? PwaWidgetReceiver
        }.getOrNull()?.pendingTag()
    }
}

open class PwaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PwaWidget()

    /**
     * Widget tag this provider claims — subclasses pin one tag each so the
     * launcher picker can offer several named widgets (Chrome-style).
     * `null` claims whatever pending binding exists.
     */
    open fun pendingTag(): String? = null

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)

        // A widget the user just placed claims the pending placement chosen in
        // MainActivity (single slot; unclaimed ids stay "No PWA bound").
        val store = WidgetStore(context)
        var claimed = false
        for (id in appWidgetIds) {
            if (store.get(id) == null) {
                store.claimPendingFor(pendingTag())?.let { binding ->
                    store.put(id, binding)
                    claimed = true
                }
            }
        }
        if (claimed) {
            WidgetRefreshScheduler.enqueueOnce(context)
            CoroutineScope(Dispatchers.Main).launch {
                PwaWidget().updateAll(context)
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = WidgetStore(context)
        appWidgetIds.forEach { store.remove(it) }
    }
}
