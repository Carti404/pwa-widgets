package org.pwawidgets.hub.bind

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import androidx.glance.appwidget.updateAll
import android.widget.Toast
import org.pwawidgets.hub.R
import org.pwawidgets.hub.data.ManifestRepository
import org.pwawidgets.hub.data.WidgetBinding
import org.pwawidgets.hub.data.WidgetStore
import org.pwawidgets.hub.widget.PwaWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Captures `pwawidgets://bind?pwa=<origin>&tag=<tag>&data=<url>[&token=<token>]`
 * and stores the scoped token for the named widget. The browser session is
 * never touched — the PWA hands over a widget-scoped credential. After the
 * bind, it asks the launcher to pin the widget straight away so the flow
 * feels like a native app whose widgets come ready.
 */
class BindWidgetActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        val pwa = uri?.getQueryParameter("pwa")
        val tag = uri?.getQueryParameter("tag")
        val data = uri?.getQueryParameter("data")
        val token = uri?.getQueryParameter("token")

        if (pwa.isNullOrBlank() || tag.isNullOrBlank()) {
            fail()
            return
        }

        CoroutineScope(Dispatchers.Main).launch {
            val manifest = ManifestRepository().inspect(pwa).getOrNull()
            var definition = manifest?.widgets?.firstOrNull { it.tag == tag }
            // Fall back to a synthesized definition from the link's own
            // params — the origin page may not expose the manifest directly.
            if (definition == null && !data.isNullOrBlank()) {
                definition = org.pwawidgets.hub.data.WidgetDefinition(
                    name = tag, description = tag, tag = tag,
                    template = "text", data = data, auth = true,
                )
            }
            if (definition == null) {
                fail()
                return@launch
            }
            // Store the ready binding as the pending placement — provideGlance
            // claims PENDING_KEY before anything else, so the widget placed by
            // the pin request below gets this exact definition + token.
            val resolved = definition.copy(
                data = runCatching {
                    java.net.URI(pwa).resolve(definition.data).toString()
                }.getOrDefault(definition.data),
            )
            val binding = WidgetBinding(
                pwaOrigin = pwa, startUrl = null, definition = resolved, token = token,
            )
            WidgetStore(this@BindWidgetActivity).setPendingPlacement(binding)
            PendingBindings.save(this@BindWidgetActivity, binding)
            // An already-placed widget of this tag claims the binding on its
            // next render — no remove-and-replace needed.
            org.pwawidgets.hub.widget.PwaWidget().updateAll(this@BindWidgetActivity)
            val pinned = requestPin(tag)
            toast(
                getString(if (pinned) R.string.bind_pin_prompt else R.string.bind_success),
            )
            finish()
        }
    }

    /** Ask the launcher to place the widget now (API 26+; our minSdk). */
    private fun requestPin(tag: String): Boolean {
        val manager = AppWidgetManager.getInstance(this)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val receiver = when (tag) {
            "sales" -> org.pwawidgets.hub.widget.SalesWidgetReceiver::class.java
            "notifications" -> org.pwawidgets.hub.widget.NotificationsWidgetReceiver::class.java
            "catalog" -> org.pwawidgets.hub.widget.CatalogWidgetReceiver::class.java
            else -> PwaWidgetReceiver::class.java
        }
        val provider = ComponentName(this, receiver)
        return manager.requestPinAppWidget(provider, null, null)
    }

    private fun fail() {
        toast(getString(R.string.bind_error))
        finish()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
