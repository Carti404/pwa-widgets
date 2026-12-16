package org.pwawidgets.hub.bind

import android.content.Context
import org.json.JSONObject

/**
 * Tokens captured by the bind handshake before the user places a widget
 * instance on the launcher. Claimed and consumed when a widget binds.
 */
object PendingBindings {
    private const val PREFS = "pending_bindings"

    fun save(context: Context, pwa: String, tag: String, token: String?, data: String?) {
        val entry = JSONObject()
            .put("pwa", pwa)
            .put("token", token ?: JSONObject.NULL)
            .put("data", data ?: JSONObject.NULL)
            .toString()
        prefs(context).edit().putString(tag, entry).apply()
    }

    fun claim(context: Context, tag: String): Triple<String, String?, String?>? {
        val raw = prefs(context).getString(tag, null) ?: return null
        prefs(context).edit().remove(tag).apply()
        val obj = JSONObject(raw)
        return Triple(
            obj.getString("pwa"),
            if (obj.isNull("token")) null else obj.getString("token"),
            if (obj.isNull("data")) null else obj.getString("data"),
        )
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
