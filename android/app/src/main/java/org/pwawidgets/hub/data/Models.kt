package org.pwawidgets.hub.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Widget definition as declared in the manifest `widgets` member. */
@Serializable
data class WidgetDefinition(
    val name: String,
    val description: String,
    val tag: String,
    val template: String,
    val data: String,
    val type: String = "application/vnd.pwawidgets+json",
    val update: Int? = null,
    val auth: Boolean = false,
    val multiple: Boolean = true,
    val sizes: List<String> = emptyList(),
    val click: String? = null,
)

@Serializable
data class WebAppManifest(
    val name: String? = null,
    @SerialName("short_name") val shortName: String? = null,
    @SerialName("start_url") val startUrl: String? = null,
    val scope: String? = null,
    val widgets: List<WidgetDefinition> = emptyList(),
)

/** Payload returned by a widget `data` endpoint. */
@Serializable
data class WidgetPayload(
    val template: String? = null,
    val title: String? = null,
    val body: String? = null,
    val footer: String? = null,
    val label: String? = null,
    val value: String? = null,
    val unit: String? = null,
    val trend: WidgetTrend? = null,
    val image: String? = null,
    val alt: String? = null,
    val items: List<WidgetItem> = emptyList(),
    /** Optional `#RRGGBB`/`#AARRGGBB` accent color used to theme the template. */
    val accent: String? = null,
    /** Optional `#RRGGBB` card background override. */
    val background: String? = null,
    /** Optional `#RRGGBB` primary text color; the muted color derives from it. */
    @SerialName("text_color") val textColor: String? = null,
    /** 0.0–1.0 progress rendered as a native bar in `text`/`stat`. */
    val progress: Float? = null,
    /** Up to 2 native buttons rendered at the bottom of the card. */
    val actions: List<WidgetAction> = emptyList(),
    @SerialName("updated_at") val updatedAt: String? = null,
    val expires: String? = null,
    val state: String = "ok",
)

@Serializable
data class WidgetTrend(
    /** `"up"`, `"down"` or `"flat"` — picks the arrow glyph. */
    val direction: String? = null,
    /** Short label next to the arrow, e.g. "+6%" or "+5 min". */
    val text: String? = null,
)

@Serializable
data class WidgetAction(
    val label: String,
    /** HTTPS URL opened on tap. */
    val url: String? = null,
    /** Built-in host action; `"refresh"` refetches the payload. */
    val action: String? = null,
)

@Serializable
data class WidgetItem(
    val title: String,
    val subtitle: String? = null,
    /** Right-aligned accent-colored text (time, price, count…). */
    val value: String? = null,
    /** HTTPS image URL rendered as a small leading bitmap. */
    val icon: String? = null,
    val click: String? = null,
)

/** A widget bound to this device: manifest definition + optional token. */
@Serializable
data class WidgetBinding(
    val pwaOrigin: String,
    val startUrl: String?,
    val definition: WidgetDefinition,
    val token: String?,
)
