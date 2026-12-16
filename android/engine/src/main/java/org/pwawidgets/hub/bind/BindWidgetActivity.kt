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
        val provider = ComponentName(this, receiverForTag(tag))
        return manager.requestPinAppWidget(provider, null, null)
    }

    /**
     * Resolves the provider for `tag` by scanning this app's own
     * APPWIDGET_UPDATE receivers: each PwaWidgetReceiver subclass is
     * instantiated (system-style, no-arg) and asked for its pendingTag().
     * Exact tag match wins; the pendingTag()==null receiver is the generic
     * fallback — so shells only declare receivers, no pin map to maintain.
     */
    private fun receiverForTag(tag: String): Class<out PwaWidgetReceiver> {
        val receivers = packageManager.queryBroadcastReceivers(
            android.content.Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .setPackage(packageName),
            0,
        )
        var generic: Class<out PwaWidgetReceiver>? = null
        for (info in receivers) {
            val cls = runCatching {
                @Suppress("UNCHECKED_CAST")
                Class.forName(info.activityInfo.name) as Class<out PwaWidgetReceiver>
            }.getOrNull() ?: continue
            if (!PwaWidgetReceiver::class.java.isAssignableFrom(cls)) continue
            val instance = runCatching {
                cls.getDeclaredConstructor().newInstance()
            }.getOrNull() ?: continue
            when (val claimed = instance.pendingTag()) {
                tag -> return cls
                null -> generic = cls
                else -> Unit
            }
        }
        return generic ?: PwaWidgetReceiver::class.java
    }

    private fun fail() {
        toast(getString(R.string.bind_error))
        finish()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
