package org.pwawidgets.hub.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.ColorFilter
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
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
import org.pwawidgets.hub.R
import org.pwawidgets.hub.data.WidgetDataFetcher
import org.pwawidgets.hub.data.WidgetPayload
import org.pwawidgets.hub.data.WidgetStore
import org.pwawidgets.hub.data.WidgetTrend

/** Default day/night palette via values-night resources. */
private object WidgetTheme {
    val card = ColorProvider(R.color.widget_card)
    val primary = ColorProvider(R.color.widget_text_primary)
    val secondary = ColorProvider(R.color.widget_text_secondary)
    val accentFallback = ColorProvider(R.color.widget_accent_fallback)
}

/** Per-widget palette resolved from payload theme fields. */
private data class Theme(
    val card: ColorProvider,
    val primary: ColorProvider,
    val secondary: ColorProvider,
    val accent: ColorProvider,
)

private fun colorOf(hex: String?): Color? =
    hex?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }

private fun themeOf(payload: WidgetPayload?): Theme {
    val accent = colorOf(payload?.accent)?.let(::ColorProvider)
        ?: WidgetTheme.accentFallback
    val card = colorOf(payload?.background)?.let(::ColorProvider)
        ?: WidgetTheme.card
    val customText = colorOf(payload?.textColor)
    val primary = customText?.let(::ColorProvider) ?: WidgetTheme.primary
    val secondary = customText
        ?.let { ColorProvider(it.copy(alpha = 0.65f)) }
        ?: WidgetTheme.secondary
    return Theme(card, primary, secondary, accent)
}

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
            // binding of its provider's tag regardless of onUpdate/seed
            // ordering (the manifest seed may land after the placement).
            if (binding == null && appWidgetId != null) {
                val tag = WidgetIds.providerTag(context, appWidgetId)
                binding = store.claimPendingFor(tag)?.also {
                    store.put(appWidgetId, it)
                    WidgetRefreshScheduler.enqueueOnce(context)
                }
            }
            var payload = appWidgetId?.let { PayloadCache.get(context, it) }
            // First paint / missed sync: fetch inline. WorkManager windows
            // can be deferred indefinitely by OEM savers — a bound widget
            // should never sit on "unavailable" when it can fetch now.
            if (payload == null && binding != null && appWidgetId != null) {
                val fetcher = WidgetDataFetcher()
                when (val result = fetcher.fetch(binding)) {
                    is WidgetDataFetcher.Result.Ok -> {
                        PayloadCache.put(context, appWidgetId, result.payload)
                        BitmapCache.sync(context, fetcher, binding, result.payload)
                    }
                    WidgetDataFetcher.Result.Unbound ->
                        PayloadCache.markUnbound(context, appWidgetId)
                    is WidgetDataFetcher.Result.Failed ->
                        PayloadCache.put(
                            context, appWidgetId,
                            errorPayload(result.reason, binding.definition.data),
                        )
                }
                payload = PayloadCache.get(context, appWidgetId)
            }
            binding to payload
        }.fold({ it }, { null to null })

        val theme = themeOf(error.second)

        provideContent {
            Column(
                GlanceModifier.fillMaxSize()
                    .cornerRadius(16.dp)
                    .background(theme.card),
            ) {
                Row(
                    GlanceModifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    Image(
                        provider = ImageProvider(android.R.drawable.ic_menu_rotate),
                        contentDescription = "Refresh",
                        colorFilter = ColorFilter.tint(theme.secondary),
                        modifier = GlanceModifier.size(14.dp)
                            .clickable(actionRunCallback<RefreshAction>()),
                    )
                }
                Box(GlanceModifier.defaultWeight().fillMaxWidth()) {
                    if (error.first == null && error.second == null) {
                        Unavailable("No PWA bound", theme)
                    } else {
                        val (binding, payload) = error
                        when {
                            binding == null -> Unavailable("No PWA bound", theme)
                            payload?.state == "unbound" ->
                                Unavailable("Tap to reconnect", theme, binding.startUrl)
                            // shows the failure reason
                            payload?.state == "error" ->
                                PayloadView(context, payload, theme, null)
                            payload == null -> Unavailable("Widget unavailable", theme)
                            payload.state == "empty" ->
                                Unavailable("Nothing to show", theme)
                            else -> PayloadView(
                                context, payload, theme,
                                binding.definition.click ?: binding.startUrl,
                            )
                        }
                    }
                }
                error.second?.actions?.takeIf { it.isNotEmpty() }?.let {
                    ActionsRow(it, theme)
                }
            }
        }
    }
}

@Composable
private fun PayloadView(
    context: Context,
    payload: WidgetPayload,
    theme: Theme,
    clickUrl: String?,
) {
    val modifier = clickUrl?.let {
        GlanceModifier.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))))
    } ?: GlanceModifier

    when (payload.template ?: "text") {
        "list" -> ListTemplate(context, payload, theme, modifier)
        "stat" -> StatTemplate(payload, theme, modifier)
        "image" -> ImageTemplate(context, payload, theme, modifier)
        "text" -> TextTemplate(payload, theme, modifier)
        else -> Unavailable("Unsupported template", theme)
    }
}

/** Status card: colored accent bar at the left edge + stacked text. */
@Composable
private fun TextTemplate(payload: WidgetPayload, theme: Theme, modifier: GlanceModifier) {
    Row(
        modifier.fillMaxSize().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            GlanceModifier.width(4.dp).fillMaxHeight()
                .cornerRadius(2.dp)
                .background(theme.accent),
        )
        Column(GlanceModifier.padding(start = 10.dp).defaultWeight()) {
            payload.title?.let {
                Text(it, style = TextStyle(color = theme.primary, fontWeight = FontWeight.Bold))
            }
            payload.body?.let {
                Spacer(GlanceModifier.height(2.dp))
                Text(it, style = TextStyle(color = theme.primary))
            }
            ProgressBar(payload, theme)
            payload.footer?.let {
                Spacer(GlanceModifier.height(4.dp))
                Text(it, style = TextStyle(color = theme.secondary, fontSize = 12.sp))
            }
        }
    }
}

/** Transit board: accent title + divider, icon/dot + right value per row. */
@Composable
private fun ListTemplate(
    context: Context,
    payload: WidgetPayload,
    theme: Theme,
    modifier: GlanceModifier,
) {
    // v0 renders the first rows in a plain Column: LazyColumn/items hits a
    // Kotlin 2.0 IR inlining bug in glance-appwidget 1.1.x. True collection
    // support (RemoteViewsService/RemoteViewsFactory) is on the roadmap.
    Column(modifier.fillMaxSize().padding(12.dp)) {
        payload.title?.let {
            Text(
                it,
                style = TextStyle(
                    color = theme.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                ),
            )
            Spacer(GlanceModifier.height(6.dp))
            Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(theme.accent))
            Spacer(GlanceModifier.height(6.dp))
        }
        payload.items.take(5).forEach { item ->
            val itemModifier = item.click?.let {
                GlanceModifier.fillMaxWidth()
                    .clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))))
            } ?: GlanceModifier.fillMaxWidth()

            Row(
                itemModifier.padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val icon = item.icon?.let { BitmapCache.get(context, it) }
                if (icon != null) {
                    Image(
                        provider = ImageProvider(icon),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier.size(24.dp).cornerRadius(6.dp),
                    )
                } else {
                    Spacer(
                        GlanceModifier.size(8.dp)
                            .cornerRadius(4.dp)
                            .background(theme.accent),
                    )
                }
                Column(GlanceModifier.padding(start = 8.dp).defaultWeight()) {
                    Text(item.title, style = TextStyle(color = theme.primary))
                    item.subtitle?.let {
                        Text(
                            it,
                            style = TextStyle(color = theme.secondary, fontSize = 12.sp),
                        )
                    }
                }
                item.value?.let {
                    Text(
                        it,
                        style = TextStyle(color = theme.accent, fontSize = 12.sp),
                    )
                }
            }
        }
    }
}

/** Big number: label, huge accent value with trend arrow, optional bar. */
@Composable
private fun StatTemplate(payload: WidgetPayload, theme: Theme, modifier: GlanceModifier) {
    Column(
        modifier.fillMaxSize().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        payload.label?.let {
            Text(it, style = TextStyle(color = theme.secondary, fontSize = 12.sp))
        }
        Spacer(GlanceModifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                (payload.value.orEmpty()) + (payload.unit?.let { " $it" } ?: ""),
                style = TextStyle(
                    color = theme.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                ),
            )
            payload.trend?.let { trend ->
                val arrow = when (trend.direction) {
                    "up" -> "▲"
                    "down" -> "▼"
                    "flat" -> "→"
                    else -> null
                }
                val label = listOfNotNull(arrow, trend.text).joinToString(" ")
                if (label.isNotEmpty()) {
                    Text(
                        "  $label",
                        style = TextStyle(color = theme.secondary, fontSize = 13.sp),
                    )
                }
            }
        }
        ProgressBar(payload, theme)
        payload.footer?.let {
            Spacer(GlanceModifier.height(4.dp))
            Text(it, style = TextStyle(color = theme.secondary, fontSize = 12.sp))
        }
    }
}

/** Hero image fetched by the host; title/alt rendered as caption below. */
@Composable
private fun ImageTemplate(
    context: Context,
    payload: WidgetPayload,
    theme: Theme,
    modifier: GlanceModifier,
) {
    val bitmap = payload.image?.let { BitmapCache.get(context, it) }
    Column(modifier.fillMaxSize().padding(12.dp)) {
        if (bitmap != null) {
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = payload.alt,
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier.fillMaxWidth()
                    .defaultWeight()
                    .cornerRadius(10.dp),
            )
        } else {
            Box(GlanceModifier.defaultWeight().fillMaxWidth(),
                contentAlignment = Alignment.Center) {
                Text(
                    payload.alt ?: payload.title ?: "",
                    style = TextStyle(color = theme.secondary),
                )
            }
        }
        payload.title?.let {
            Spacer(GlanceModifier.height(6.dp))
            Text(
                it,
                style = TextStyle(
                    color = theme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                ),
            )
        }
    }
}

/** Native progress bar under the main content (`progress` 0–1). */
@Composable
private fun ProgressBar(payload: WidgetPayload, theme: Theme) {
    val progress = payload.progress?.coerceIn(0f, 1f) ?: return
    LinearProgressIndicator(
        progress,
        GlanceModifier.fillMaxWidth().padding(top = 8.dp).height(6.dp),
        theme.accent,
        theme.secondary,
    )
}

/** Up to two native buttons pinned to the bottom of the card. */
@Composable
private fun ActionsRow(actions: List<org.pwawidgets.hub.data.WidgetAction>, theme: Theme) {
    Row(
        GlanceModifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.End,
    ) {
        actions.take(2).forEach { action ->
            val onClick = when {
                action.action == "refresh" -> actionRunCallback<RefreshAction>()
                action.url != null -> actionStartActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(action.url)),
                )
                else -> actionRunCallback<RefreshAction>()
            }
            Button(
                action.label,
                onClick = onClick,
                modifier = GlanceModifier.padding(start = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = theme.accent,
                    contentColor = ColorProvider(Color.White),
                ),
            )
        }
    }
}

@Composable
private fun Unavailable(message: String, theme: Theme, clickUrl: String? = null) {
    val modifier = clickUrl?.let {
        GlanceModifier.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))))
    } ?: GlanceModifier
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, style = TextStyle(color = theme.secondary))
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
        val fetcher = WidgetDataFetcher()
        when (val result = fetcher.fetch(binding)) {
            is WidgetDataFetcher.Result.Ok -> {
                PayloadCache.put(context, appWidgetId, result.payload)
                BitmapCache.sync(context, fetcher, binding, result.payload)
            }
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
