package org.pwawidgets.hub.widget

/** Ventas del día — requires the bind handshake (widget-scoped token). */
class SalesWidgetReceiver : PwaWidgetReceiver() {
    override fun pendingTag(): String = "sales"
}

/** Notificaciones del staff — requires the bind handshake. */
class NotificationsWidgetReceiver : PwaWidgetReceiver() {
    override fun pendingTag(): String = "notifications"
}

/** Catálogo público — seeded on first launch, no token needed. */
class CatalogWidgetReceiver : PwaWidgetReceiver() {
    override fun pendingTag(): String = "catalog"
}
