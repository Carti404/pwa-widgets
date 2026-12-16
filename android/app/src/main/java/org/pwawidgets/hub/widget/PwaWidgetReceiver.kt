package org.pwawidgets.hub.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** Maps between GlanceId and the integer appWidgetId used by WidgetStore. */
object WidgetIds {

    suspend fun appWidgetIds(context: Context): List<Int> =
        GlanceAppWidgetManager(context).getGlanceIds(PwaWidget::class.java)
            .mapNotNull { glanceId -> glanceId.toString().toIntOrNull() }

    fun fromGlance(id: androidx.glance.GlanceId): Int? = id.toString().toIntOrNull()
}

class PwaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PwaWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = org.pwawidgets.hub.data.WidgetStore(context)
        appWidgetIds.forEach { store.remove(it) }
    }
}
