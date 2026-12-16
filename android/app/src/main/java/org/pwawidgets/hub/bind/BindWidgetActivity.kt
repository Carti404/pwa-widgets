package org.pwawidgets.hub.bind

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import org.pwawidgets.hub.R
import org.pwawidgets.hub.data.ManifestRepository
import org.pwawidgets.hub.data.WidgetBinding
import org.pwawidgets.hub.data.WidgetStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Captures `pwawidgets://bind?pwa=<origin>&tag=<tag>&data=<url>&token=<token>`
 * and stores the scoped token for the named widget. The browser session is
 * never touched — the PWA hands over a widget-scoped credential.
 */
class BindWidgetActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        val pwa = uri?.getQueryParameter("pwa")
        val tag = uri?.getQueryParameter("tag")
        val data = uri?.getQueryParameter("data")
        val token = uri?.getQueryParameter("token")

        if (pwa.isNullOrBlank() || tag.isNullOrBlank() || token.isNullOrBlank()) {
            fail()
            return
        }

        CoroutineScope(Dispatchers.Main).launch {
            val manifest = ManifestRepository().inspect(pwa).getOrNull()
            val definition = manifest?.widgets?.firstOrNull { it.tag == tag }
            if (definition == null) {
                fail()
                return@launch
            }
            // A binding without an appWidgetId yet: stored under the tag so the
            // next widget placement can claim it.
            PendingBindings.save(this@BindWidgetActivity, pwa, tag, token, data)
            toast(getString(R.string.bind_success))
            finish()
        }
    }

    private fun fail() {
        toast(getString(R.string.bind_error))
        finish()
    }

    private suspend fun toast(message: String) = withContext(Dispatchers.Main) {
        Toast.makeText(this@BindWidgetActivity, message, Toast.LENGTH_LONG).show()
    }
}
