package org.pwawidgets.hub.widget

import android.content.Context
import kotlinx.serialization.json.Json
import org.pwawidgets.hub.data.WidgetPayload

/**
 * Last-known payload per widget instance. The widget renders this on every
 * RemoteViews update; the refresh worker fills it.
 */
object PayloadCache {
    private const val PREFS = "widget_payloads"
    private val json = Json { ignoreUnknownKeys = true }

    fun put(context: Context, appWidgetId: Int, payload: WidgetPayload) {
        prefs(context).edit()
            .putString(key(appWidgetId), json.encodeToString(WidgetPayload.serializer(), payload))
            .apply()
    }

    fun get(context: Context, appWidgetId: Int): WidgetPayload? =
        prefs(context).getString(key(appWidgetId), null)?.let { raw ->
            runCatching { json.decodeFromString(WidgetPayload.serializer(), raw) }.getOrNull()
        }

    fun markUnbound(context: Context, appWidgetId: Int) {
        val current = get(context, appWidgetId) ?: WidgetPayload()
        put(context, appWidgetId, current.copy(state = "unbound"))
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(appWidgetId: Int) = "payload_$appWidgetId"
}
