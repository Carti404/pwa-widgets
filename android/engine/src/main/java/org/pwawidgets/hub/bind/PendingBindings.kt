package org.pwawidgets.hub.bind

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.pwawidgets.hub.data.WidgetBinding

/**
 * Bindings captured by the bind handshake, keyed by widget tag. A placed
 * widget instance claims the binding matching its provider's tag.
 */
object PendingBindings {
    private const val PREFS = "pending_bindings"
    private val json = Json { ignoreUnknownKeys = true }

    fun save(context: Context, binding: WidgetBinding) {
        prefs(context).edit()
            .putString(binding.definition.tag, json.encodeToString(binding))
            .apply()
    }

    fun claim(context: Context, tag: String): WidgetBinding? {
        val raw = prefs(context).getString(tag, null) ?: return null
        prefs(context).edit().remove(tag).apply()
        return runCatching { json.decodeFromString<WidgetBinding>(raw) }.getOrNull()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
