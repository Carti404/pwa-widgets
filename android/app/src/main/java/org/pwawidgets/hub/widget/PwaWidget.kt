package org.pwawidgets.hub.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import android.content.Intent
import android.net.Uri
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.Spacer
import androidx.glance.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import org.pwawidgets.hub.data.WidgetPayload
import org.pwawidgets.hub.data.WidgetStore

/**
 * Renders a bound widget's last-known payload with Glance → RemoteViews.
 * The four v0 templates map onto fixed native layouts; unknown templates
 * surface as unavailable per spec.
 */
class PwaWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Any failure here shows inside the widget instead of the launcher's
        // generic "couldn't load content" — invaluable for field debugging.
        val error = runCatching {
            val appWidgetId = WidgetIds.fromGlance(id)
            val store = WidgetStore(context)
            var binding = appWidgetId?.let { store.get(it) }
            // Self-healing claim: an unbound instance picks up the pending
            // placement regardless of onUpdate/selection ordering.
            if (binding == null && appWidgetId != null) {
                binding = store.claimPendingPlacement()?.also {
                    store.put(appWidgetId, it)
                    WidgetRefreshScheduler.enqueueOnce(context)
                }
            }
            val payload = appWidgetId?.let { PayloadCache.get(context, it) }
            binding to payload
        }.fold({ it }, { null to null })

        provideContent {
            if (error.first == null && error.second == null) {
                Unavailable("No PWA bound")
                return@provideContent
            }
            val (binding, payload) = error
            when {
                binding == null -> Unavailable("No PWA bound")
                payload?.state == "unbound" -> Unavailable("Tap to reconnect", binding.startUrl)
                payload?.state == "error" -> PayloadView(payload, null) // shows the failure reason
                payload == null -> Unavailable("Widget unavailable")
                payload.state == "empty" -> Unavailable("Nothing to show")
                else -> PayloadView(payload, binding.definition.click ?: binding.startUrl)
            }
        }
    }
}

@Composable
private fun PayloadView(payload: WidgetPayload, clickUrl: String?) {
    val modifier = clickUrl?.let {
        GlanceModifier.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))))
    } ?: GlanceModifier

    when (payload.template ?: "text") {
        "list" -> ListTemplate(payload, modifier)
        "stat" -> StatTemplate(payload, modifier)
        "text", "image" -> TextTemplate(payload, modifier) // image falls back to alt text in v0
        else -> Unavailable("Unsupported template")
    }
}

@Composable
private fun TextTemplate(payload: WidgetPayload, modifier: GlanceModifier) {
    Column(modifier.fillMaxSize().padding(12.dp)) {
        payload.title?.let { Text(it, style = TextStyle(fontWeight = FontWeight.Bold)) }
        payload.body?.let { Text(it) }
        payload.footer?.let {
            Spacer(GlanceModifier.height(4.dp))
            Text(it, style = TextStyle(color = ColorProvider(Color.Gray)))
        }
    }
}

@Composable
private fun ListTemplate(payload: WidgetPayload, modifier: GlanceModifier) {
    // v0 renders the first rows in a plain Column: LazyColumn/items hits a
    // Kotlin 2.0 IR inlining bug in glance-appwidget 1.1.x. True collection
    // support (RemoteViewsService/RemoteViewsFactory) is on the roadmap.
    Column(modifier.fillMaxSize().padding(12.dp)) {
        payload.title?.let { Text(it, style = TextStyle(fontWeight = FontWeight.Bold)) }
        payload.items.take(5).forEach { item ->
            Column(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(item.title)
                item.subtitle?.let {
                    Text(it, style = TextStyle(color = ColorProvider(Color.Gray)))
                }
            }
        }
    }
}

@Composable
private fun StatTemplate(payload: WidgetPayload, modifier: GlanceModifier) {
    Column(
        modifier.fillMaxSize().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        payload.label?.let { Text(it, style = TextStyle(color = ColorProvider(Color.Gray))) }
        Text(
            (payload.value.orEmpty()) + (payload.unit?.let { " $it" } ?: ""),
            style = TextStyle(fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
private fun Unavailable(message: String, clickUrl: String? = null) {
    val modifier = clickUrl?.let {
        GlanceModifier.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))))
    } ?: GlanceModifier
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message)
    }
}
