# PWA Widgets hub app (Android)

**🇪🇸 Español abajo**

Open-source Android app that acts as a widget host for any PWA. It is a
*sidecar*: the PWA stays installed through the browser as a regular WebAPK;
this app only reads the manifest's `widgets` member, polls each widget's
`data` endpoint, and renders native `RemoteViews` via Jetpack Glance.

## Architecture

```
ui/MainActivity            paste PWA URL → manifest inspection
bind/BindWidgetActivity    captures pwawidgets://bind?… token handoff
bind/PendingBindings       tokens waiting for widget placement
data/ManifestRepository    fetch page → <link rel=manifest> → parse widgets
data/WidgetStore           appWidgetId → WidgetBinding (def + token)
data/WidgetDataFetcher     GET <data> with Bearer token, HTTPS-only
widget/PwaWidget           GlanceAppWidget: template → RemoteViews
widget/PwaWidgetReceiver   APPWIDGET_UPDATE receiver, cleanup on delete
widget/WidgetRefresh*      WorkManager periodic refresh (≥15 min floor)
widget/PayloadCache        last-known payload per widget instance
```

## Build

Requires Android Studio (Hedgehog+) or a JDK 17 + Android SDK 35 setup:

```bash
cd android
./gradlew assembleDebug   # gradle wrapper TBD — see note below
```

> **Note**: the Gradle wrapper (`gradlew`) is not committed yet — generate it
> once with `gradle wrapper` or open the project in Android Studio. No Google
> Play services dependencies: the app is designed to be F-Droid compatible.

## Roadmap

- [ ] Multi-slot providers (N pre-declared providers enabled via
      `PackageManager.setComponentEnabledSetting` for parallel widgets)
- [ ] `image` template rendering (fetch + bitmap into RemoteViews)
- [ ] Widget configuration activity (pick which `tag` per instance)
- [ ] `If-None-Match`/`If-Modified-Since` conditional fetching
- [ ] App Link (`https://`) bind path alongside the custom scheme
- [ ] F-Droid metadata + reproducible builds

---

## Español

App Android open-source que actúa como host de widgets para cualquier PWA. Es
un *sidecar*: la PWA sigue instalada desde el navegador como WebAPK normal;
esta app solo lee el miembro `widgets` del manifest, consulta el endpoint
`data` de cada widget y renderiza `RemoteViews` nativas con Jetpack Glance.

### Compilar

Requiere Android Studio (Hedgehog+) o JDK 17 + Android SDK 35:

```bash
cd android
./gradlew assembleDebug   # wrapper de gradle pendiente — ver nota arriba
```

Sin dependencias de Google Play services: la app está diseñada para ser
compatible con F-Droid.
