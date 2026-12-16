package org.pwawidgets.hub.ui

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pwawidgets.hub.data.ManifestRepository
import org.pwawidgets.hub.widget.PwaWidgetReceiver

/**
 * Minimal entry point: paste a PWA URL, see the widgets its manifest
 * declares, and get pointed at the launcher widget picker. v0 UI is
 * deliberately plain — the interesting surface is the widget itself.
 */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val input = EditText(this).apply { hint = "https://your-pwa.com" }
        val output = TextView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            addView(input)
            addView(output)
        }
        setContentView(layout)

        input.setOnEditorActionListener { view, _, _ ->
            val url = view.text.toString().trim()
            if (url.isNotEmpty()) inspect(output, url)
            true
        }
    }

    private fun inspect(output: TextView, url: String) {
        output.text = "Fetching manifest…"
        CoroutineScope(Dispatchers.Main).launch {
            val result = withContext(Dispatchers.IO) { ManifestRepository().inspect(url) }
            output.text = result.fold(
                onSuccess = { manifest ->
                    if (manifest.widgets.isEmpty()) {
                        "No `widgets` member in ${manifest.name ?: url}"
                    } else {
                        buildString {
                            appendLine("${manifest.name ?: url} declares ${manifest.widgets.size} widget(s):")
                            manifest.widgets.forEach { w ->
                                appendLine("• ${w.name} [${w.template}] tag=${w.tag} auth=${w.auth}")
                            }
                            appendLine()
                            append("Long-press your launcher → Widgets → PWA widget to place one.")
                        }
                    }
                },
                onFailure = { "Error: ${it.message}" },
            )
        }
    }
}
