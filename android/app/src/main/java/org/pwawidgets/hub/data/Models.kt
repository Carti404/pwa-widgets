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
    val trend: String? = null,
    val image: String? = null,
    val alt: String? = null,
    val items: List<WidgetItem> = emptyList(),
    /** Optional `#RRGGBB`/`#AARRGGBB` accent color used to theme the template. */
    val accent: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    val expires: String? = null,
    val state: String = "ok",
)

@Serializable
data class WidgetItem(
    val title: String,
    val subtitle: String? = null,
    val icon: String? = null,
    val click: String? = null,
)

/** A widget bound to this device: manifest definition + optional token. */
data class WidgetBinding(
    val pwaOrigin: String,
    val startUrl: String?,
    val definition: WidgetDefinition,
    val token: String?,
)
