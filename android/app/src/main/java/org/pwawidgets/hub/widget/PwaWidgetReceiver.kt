package org.pwawidgets.hub.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.pwawidgets.hub.data.WidgetStore

/** Maps between GlanceId and the integer appWidgetId used by WidgetStore. */
object WidgetIds {
    suspend fun appWidgetIds(context: Context): List<Int> =
        GlanceAppWidgetManager(context).getGlanceIds(PwaWidgetReceiver::class.java)
            .mapNotNull { (it as? AppWidgetId)?.appWidgetId }

    fun fromGlance(id: GlanceId): Int? = (id as? AppWidgetId)?.appWidgetId
}

class PwaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PwaWidget()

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
                store.claimPendingPlacement()?.let { binding ->
                    store.put(id, binding)
                    claimed = true
                }
            }
        }
        if (claimed) {
            WorkManager.getInstance(context)
                .enqueue(OneTimeWorkRequestBuilder<WidgetRefreshWorker>().build())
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
