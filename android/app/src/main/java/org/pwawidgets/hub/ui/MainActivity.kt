package org.pwawidgets.hub.ui

import android.graphics.Typeface
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.net.URI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pwawidgets.hub.bind.PendingBindings
import org.pwawidgets.hub.data.ManifestRepository
import org.pwawidgets.hub.data.WebAppManifest
import org.pwawidgets.hub.data.WidgetBinding
import org.pwawidgets.hub.data.WidgetDefinition
import org.pwawidgets.hub.data.WidgetStore
import androidx.glance.appwidget.updateAll

/**
 * Entry point: paste a PWA URL, see the widgets its manifest declares, and tap
 * one to mark it for placement. The next "PWA widget" the user drops on the
 * launcher claims that selection (see PwaWidgetReceiver).
 *
 * v0 UI is deliberately plain — the interesting surface is the widget itself.
 */
class MainActivity : AppCompatActivity() {

    private val store by lazy { WidgetStore(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val input = EditText(this).apply {
            hint = "https://your-pwa.com"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val go = android.widget.Button(this).apply { text = "Load" }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(input)
            addView(go)
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true // keep content below the status bar (edge-to-edge)
            setPadding(48, 32, 48, 48)
            addView(TextView(this@MainActivity).apply {
                text = "Paste a PWA URL and press Load:"
                setPadding(0, 0, 0, 12)
            })
            addView(row)
            addView(list)
        }
        setContentView(layout)

        val submit = {
            val url = input.text.toString().trim()
            if (url.isNotEmpty()) inspect(list, url)
        }
        go.setOnClickListener { submit() }
        input.setOnEditorActionListener { _, _, _ -> submit(); true }
    }

    private fun inspect(list: LinearLayout, url: String) {
        list.removeAllViews()
        addLine(list, "Fetching manifest…")
        CoroutineScope(Dispatchers.Main).launch {
            val result = withContext(Dispatchers.IO) { ManifestRepository().inspect(url) }
            list.removeAllViews()
            result.fold(
                onSuccess = { manifest -> showWidgets(list, url, manifest) },
                onFailure = { addLine(list, "Error: ${it.message}") },
            )
        }
    }

    private fun showWidgets(list: LinearLayout, pageUrl: String, manifest: WebAppManifest) {
        if (manifest.widgets.isEmpty()) {
            addLine(list, "No `widgets` member in ${manifest.name ?: pageUrl}")
            return
        }
        addLine(list, "${manifest.name ?: pageUrl} declares ${manifest.widgets.size} widget(s) — tap one, then place it from your launcher:")
        manifest.widgets.forEach { widget ->
            val row = TextView(this).apply {
                text = "• ${widget.name} [${widget.template}]  tag=${widget.tag}  auth=${widget.auth}"
                setPadding(0, 20, 0, 20)
                textSize = 16f
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener { selectForPlacement(pageUrl, manifest, widget) }
            }
            list.addView(row)
        }
    }

    private fun selectForPlacement(
        pageUrl: String,
        manifest: WebAppManifest,
        widget: WidgetDefinition,
    ) {
        val origin = pageOrigin(pageUrl)
        val startUrl = manifest.startUrl?.let { runCatching { URI(pageUrl).resolve(it).toString() }.getOrNull() }
        // Manifests may declare relative `data` (e.g. /api/widgets/sales) —
        // normalize to absolute so the fetcher's https:// requirement holds.
        val resolved = widget.copy(
            data = runCatching { URI(pageUrl).resolve(widget.data).toString() }
                .getOrDefault(widget.data),
        )
        // If the user already ran the bind handshake for this widget, its token
        // is waiting in PendingBindings.
        val pending = PendingBindings.claim(this, widget.tag)
        val token = pending?.second

        val binding = WidgetBinding(origin, startUrl, resolved, token)
        val instances = store.all().toSortedMap()

        if (instances.isEmpty()) {
            store.setPendingPlacement(binding)
            refreshWidgets()
            Toast.makeText(
                this,
                "“${widget.name}” selected — add the PWA widget from your launcher",
                Toast.LENGTH_LONG,
            ).show()
            return
        }

        // Easy demo flow: offer to swap an already-placed instance instead of
        // forcing a remove-and-place cycle for every experiment.
        val ids = instances.keys.toList()
        val options = listOf("New widget (place from launcher)") +
            ids.map { "Swap widget #${it} (now: ${instances[it]?.definition?.name})" }
        android.app.AlertDialog.Builder(this)
            .setTitle("Assign “${widget.name}” to…")
            .setItems(options.toTypedArray()) { _, which ->
                if (which == 0) {
                    store.setPendingPlacement(binding)
                    refreshWidgets()
                    Toast.makeText(
                        this,
                        "Add the PWA widget from your launcher",
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    store.put(ids[which - 1], binding)
                    refreshWidgets()
                    Toast.makeText(
                        this,
                        "Widget #${ids[which - 1]} → “${widget.name}”",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
            .show()
    }

    private fun refreshWidgets() {
        // Re-render immediately: a placed unbound instance also claims the
        // pending placement inside provideGlance — no need to re-place it.
        CoroutineScope(Dispatchers.Main).launch {
            org.pwawidgets.hub.widget.PwaWidget().updateAll(this@MainActivity)
            org.pwawidgets.hub.widget.WidgetRefreshScheduler.enqueueOnce(this@MainActivity)
        }
    }

    private fun pageOrigin(url: String): String {
        val uri = URI(url)
        return buildString {
            append(uri.scheme).append("://").append(uri.host)
            if (uri.port >= 0) append(":").append(uri.port)
        }
    }

    private fun addLine(list: LinearLayout, text: String) {
        list.addView(TextView(this).apply { this.text = text })
    }
}
