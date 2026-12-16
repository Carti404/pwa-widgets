package org.pwawidgets.hub.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.ColorFilter
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import android.content.Intent
import android.net.Uri
import androidx.glance.layout.Box
import androidx.glance.layout.Spacer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import org.pwawidgets.hub.data.WidgetDataFetcher
import org.pwawidgets.hub.data.WidgetPayload
import org.pwawidgets.hub.data.WidgetStore

/** Day/night palette for the widget card and text. */
private object WidgetTheme {
    val card = ColorProvider(
        day = ColorProvider(Color(0xFFF7F9FC)),
        night = ColorProvider(Color(0xFF1C2230)),
    )
    val primary = ColorProvider(
        day = ColorProvider(Color(0xFF1A1C22)),
        night = ColorProvider(Color(0xFFEDEFF5)),
    )
    val secondary = ColorProvider(
        day = ColorProvider(Color(0xFF626B7E)),
        night = ColorProvider(Color(0xFF9AA5B8)),
    )
    val accentFallback = ColorProvider(
        day = ColorProvider(Color(0xFF1A73E8)),
        night = ColorProvider(Color(0xFF8AB4F8)),
    )
}

/** `payload.accent` (`#RRGGBB`/`#AARRGGBB`) → ColorProvider, with a sane fallback. */
private fun accentOf(payload: WidgetPayload): ColorProvider =
    payload.accent
        ?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
        ?.let { ColorProvider(it) }
        ?: WidgetTheme.accentFallback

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
            Column(
                GlanceModifier.fillMaxSize()
                    .cornerRadius(16.dp)
                    .background(WidgetTheme.card),
            ) {
                Row(
                    GlanceModifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    Image(
                        provider = ImageProvider(android.R.drawable.ic_menu_rotate),
                        contentDescription = "Refresh",
                        colorFilter = ColorFilter.tint(WidgetTheme.secondary),
                        modifier = GlanceModifier.size(14.dp)
                            .clickable(actionRunCallback<RefreshAction>()),
                    )
                }
                Box(GlanceModifier.defaultWeight().fillMaxWidth()) {
                    if (error.first == null && error.second == null) {
                        Unavailable("No PWA bound")
                    } else {
                        val (binding, payload) = error
                        when {
                            binding == null -> Unavailable("No PWA bound")
                            payload?.state == "unbound" ->
                                Unavailable("Tap to reconnect", binding.startUrl)
                            // shows the failure reason
                            payload?.state == "error" -> PayloadView(payload, null)
                            payload == null -> Unavailable("Widget unavailable")
                            payload.state == "empty" -> Unavailable("Nothing to show")
                            else -> PayloadView(
                                payload,
                                binding.definition.click ?: binding.startUrl,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PayloadView(payload: WidgetPayload, clickUrl: String?) {
    val modifier = clickUrl?.let {
        GlanceModifier.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))))
    } ?: GlanceModifier
    val accent = accentOf(payload)

    when (payload.template ?: "text") {
        "list" -> ListTemplate(payload, accent, modifier)
        "stat" -> StatTemplate(payload, accent, modifier)
        "text", "image" -> TextTemplate(payload, accent, modifier) // image falls back to alt text in v0
        else -> Unavailable("Unsupported template")
    }
}

/** Status card: colored accent bar at the left edge + stacked text. */
@Composable
private fun TextTemplate(payload: WidgetPayload, accent: ColorProvider, modifier: GlanceModifier) {
    Row(
        modifier.fillMaxSize().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            GlanceModifier.width(4.dp).fillMaxHeight()
                .cornerRadius(2.dp)
                .background(accent),
        )
        Column(GlanceModifier.padding(start = 10.dp).defaultWeight()) {
            payload.title?.let {
                Text(it, style = TextStyle(color = WidgetTheme.primary, fontWeight = FontWeight.Bold))
            }
            payload.body?.let {
                Spacer(GlanceModifier.height(2.dp))
                Text(it, style = TextStyle(color = WidgetTheme.primary))
            }
            payload.footer?.let {
                Spacer(GlanceModifier.height(4.dp))
                Text(it, style = TextStyle(color = WidgetTheme.secondary, fontSize = 12.sp))
            }
        }
    }
}

/** Transit board: accent title + divider, each row led by a status dot. */
@Composable
private fun ListTemplate(payload: WidgetPayload, accent: ColorProvider, modifier: GlanceModifier) {
    // v0 renders the first rows in a plain Column: LazyColumn/items hits a
    // Kotlin 2.0 IR inlining bug in glance-appwidget 1.1.x. True collection
    // support (RemoteViewsService/RemoteViewsFactory) is on the roadmap.
    Column(modifier.fillMaxSize().padding(12.dp)) {
        payload.title?.let {
            Text(
                it,
                style = TextStyle(
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                ),
            )
            Spacer(GlanceModifier.height(6.dp))
            Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(accent))
            Spacer(GlanceModifier.height(6.dp))
        }
        payload.items.take(5).forEach { item ->
            Row(
                GlanceModifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(
                    GlanceModifier.size(8.dp)
                        .cornerRadius(4.dp)
                        .background(accent),
                )
                Column(GlanceModifier.padding(start = 8.dp).defaultWeight()) {
                    Text(item.title, style = TextStyle(color = WidgetTheme.primary))
                    item.subtitle?.let {
                        Text(
                            it,
                            style = TextStyle(color = WidgetTheme.secondary, fontSize = 12.sp),
                        )
                    }
                }
            }
        }
    }
}

/** Big number: label on top, huge accent-colored value, footer below. */
@Composable
private fun StatTemplate(payload: WidgetPayload, accent: ColorProvider, modifier: GlanceModifier) {
    Column(
        modifier.fillMaxSize().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        payload.label?.let {
            Text(it, style = TextStyle(color = WidgetTheme.secondary, fontSize = 12.sp))
        }
        Spacer(GlanceModifier.height(4.dp))
        Text(
            (payload.value.orEmpty()) + (payload.unit?.let { " $it" } ?: ""),
            style = TextStyle(
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
            ),
        )
        payload.footer?.let {
            Spacer(GlanceModifier.height(4.dp))
            Text(it, style = TextStyle(color = WidgetTheme.secondary, fontSize = 12.sp))
        }
    }
}

@Composable
private fun Unavailable(message: String, clickUrl: String? = null) {
    val modifier = clickUrl?.let {
        GlanceModifier.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))))
    } ?: GlanceModifier
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, style = TextStyle(color = WidgetTheme.secondary))
    }
}

/**
 * Tap-to-refresh. Runs the fetch in the app process while it is
 * foreground-active — also our litmus test for OEM background-network
 * restrictions (MIUI et al. blocking sockets for backgrounded apps).
 */
class RefreshAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val appWidgetId = WidgetIds.fromGlance(glanceId) ?: return
        val binding = WidgetStore(context).get(appWidgetId) ?: return
        when (val result = WidgetDataFetcher().fetch(binding)) {
            is WidgetDataFetcher.Result.Ok ->
                PayloadCache.put(context, appWidgetId, result.payload)
            WidgetDataFetcher.Result.Unbound ->
                PayloadCache.markUnbound(context, appWidgetId)
            is WidgetDataFetcher.Result.Failed ->
                PayloadCache.put(
                    context, appWidgetId,
                    errorPayload(result.reason, binding.definition.data),
                )
        }
        PwaWidget().update(context, glanceId)
    }
}
