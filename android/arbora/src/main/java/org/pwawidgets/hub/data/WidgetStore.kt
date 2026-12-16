package org.pwawidgets.hub.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import org.pwawidgets.hub.bind.PendingBindings

/**
 * Persists widget bindings keyed by appWidgetId. Each bound widget instance
 * remembers its PWA origin, its manifest definition and the scoped token
 * captured by the bind handshake (never the browser session).
 */
class WidgetStore(context: Context) {

    private val appContext = context.applicationContext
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
     * Single-slot placement chosen in MainActivity or by a bind handshake:
     * the next widget instance placed on the launcher claims it (see
     * PwaWidgetReceiver.onUpdate).
     */
    fun setPendingPlacement(binding: WidgetBinding) {
        prefs.edit()
            .putString(PENDING_KEY, json.encodeToString(binding.toStored()))
            .apply()
    }

    fun claimPendingPlacement(): WidgetBinding? = claimPendingFor(null)

    /**
     * Tag-aware claim: a provider that only serves one widget tag picks its
     * own binding without consuming pendings that belong to other tags.
     * Order: single-slot pending (if the tag matches), then the per-tag
     * bind-handshake store, then the seeded queue.
     */
    fun claimPendingFor(tag: String?): WidgetBinding? {
        prefs.getString(PENDING_KEY, null)?.let { raw ->
            val stored = runCatching {
                json.decodeFromString<StoredBinding>(raw).toBinding()
            }.getOrNull()
            if (stored != null && (tag == null || stored.definition.tag == tag)) {
                prefs.edit().remove(PENDING_KEY).apply()
                return stored
            }
        }
        if (tag != null) {
            PendingBindings.claim(appContext, tag)?.let { return it }
        }
        val queue = pendingQueue().toMutableList()
        val idx = if (tag == null) 0 else queue.indexOfFirst { it.definition.tag == tag }
        if (idx < 0) return null
        val head = queue.removeAt(idx)
        saveQueue(queue)
        return head.toBinding()
    }

    /** Bindings sembrados por la shell (p. ej. widget público del manifest). */
    fun queuePendingPlacements(bindings: List<WidgetBinding>) {
        saveQueue(pendingQueue() + bindings.map { it.toStored() })
    }

    private fun pendingQueue(): List<StoredBinding> =
        prefs.getString(QUEUE_KEY, null)
            ?.let { runCatching { json.decodeFromString<List<StoredBinding>>(it) }.getOrNull() }
            .orEmpty()

    private fun saveQueue(queue: List<StoredBinding>) {
        prefs.edit().putString(QUEUE_KEY, json.encodeToString(queue)).apply()
    }

    private fun key(appWidgetId: Int) = "widget_$appWidgetId"

    private companion object {
        const val PENDING_KEY = "pending_placement"
        const val QUEUE_KEY = "pending_queue"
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
