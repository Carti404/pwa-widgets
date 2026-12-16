package org.pwawidgets.hub.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString

/**
 * Persists widget bindings keyed by appWidgetId. Each bound widget instance
 * remembers its PWA origin, its manifest definition and the scoped token
 * captured by the bind handshake (never the browser session).
 */
class WidgetStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("pwa_widgets", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun put(appWidgetId: Int, binding: WidgetBinding) {
        prefs.edit()
            .putString(key(appWidgetId), json.encodeToString(binding.toStored()))
            .apply()
    }

    fun get(appWidgetId: Int): WidgetBinding? =
        prefs.getString(key(appWidgetId), null)?.let { raw ->
            runCatching { json.decodeFromString<StoredBinding>(raw).toBinding() }.getOrNull()
        }

    fun remove(appWidgetId: Int) {
        prefs.edit().remove(key(appWidgetId)).apply()
    }

    fun all(): Map<Int, WidgetBinding> =
        prefs.all.keys
            .filter { it.startsWith("widget_") }
            .mapNotNull { key ->
                key.removePrefix("widget_").toIntOrNull()?.let { id -> get(id)?.let { id to it } }
            }
            .toMap()

    /**
     * Single-slot placement chosen in MainActivity: the next widget instance
     * placed on the launcher claims it (see PwaWidgetReceiver.onUpdate).
     */
    fun setPendingPlacement(binding: WidgetBinding) {
        prefs.edit()
            .putString(PENDING_KEY, json.encodeToString(binding.toStored()))
            .apply()
    }

    fun claimPendingPlacement(): WidgetBinding? {
        val raw = prefs.getString(PENDING_KEY, null) ?: return null
        prefs.edit().remove(PENDING_KEY).apply()
        return runCatching { json.decodeFromString<StoredBinding>(raw).toBinding() }.getOrNull()
    }

    private fun key(appWidgetId: Int) = "widget_$appWidgetId"

    private companion object {
        const val PENDING_KEY = "pending_placement"
    }

    @kotlinx.serialization.Serializable
    private data class StoredBinding(
        val pwaOrigin: String,
        val startUrl: String?,
        val definition: WidgetDefinition,
        val token: String?,
    )

    private fun WidgetBinding.toStored() =
        StoredBinding(pwaOrigin, startUrl, definition, token)

    private fun StoredBinding.toBinding() =
        WidgetBinding(pwaOrigin, startUrl, definition, token)
}
