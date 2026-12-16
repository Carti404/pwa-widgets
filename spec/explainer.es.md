# PWA Widgets en Android — Explainer

**Estado**: borrador comunitario, v0.1
**Versión en inglés**: [explainer.md](explainer.md)
**Alineación upstream**: [WICG PWA-driven Widgets](https://microsoftedge.github.io/MSEdgeExplainers/PWAWidgets/)

## Problema

Los widgets de pantalla de inicio de Android requieren un `AppWidgetProvider`
declarado dentro de un APK instalado. Una PWA instalada vía el pipeline WebAPK
de Chrome no puede exponer uno: el APK minteado es un stub firmado por Google
sin componentes extensibles. Por tanto, la plataforma web no tiene forma de
proyectar una PWA sobre la superficie de widgets de Android, aunque esa
capacidad ya existe para PWAs en Windows (Edge + Windows Widgets Board).

## Objetivos

- Permitir que cualquier PWA declare widgets de pantalla de inicio
  completamente en el manifest de la app web.
- Renderizar widgets de forma nativa (`RemoteViews` vía Jetpack Glance) —
  nunca un WebView en el proceso del launcher.
- Actualizar los datos del widget mediante un contrato declarativo que un
  desarrollador web pueda implementar con un JSON estático o un endpoint simple.
- Soportar widgets autenticados sin entregar cookies de sesión a código nativo.
- Ser compatible hacia adelante con el miembro `widgets` del WICG, de modo que
  una futura implementación nativa en navegadores sea una mejora transparente.

## No-objetivos

- Renderizado arbitrario de HTML/CSS dentro de widgets (la clase "free-form"
  de la propuesta WICG). Solo widgets con template del SO — que además es la
  única opción segura en rendimiento en Android.
- Modificar o enriquecer WebAPKs reales. El minting server es infraestructura
  cerrada; esta spec se implementa mediante una app host complementaria.
- iOS. WidgetKit queda fuera del alcance de esta spec.

## Modelo

```
manifest.json de la PWA ── "widgets": [ WidgetDefinition* ]
        │
        ▼
App hub (APK Android) ── AppWidgetProvider × N slots
        │   WorkManager: GET <data> (Bearer token si auth)
        ▼
Widget host (cualquier launcher) ◄── RemoteViews renderizados desde template
```

La app hub es un *sidecar*. La PWA sigue instalándose a través del navegador
como un WebAPK normal; tocar un widget abre `start_url` (o la URL `click`
del widget) en la PWA instalada o en el navegador por defecto.

## El miembro `widgets` del manifest

`widgets` es un array de definiciones de widget. Los navegadores ignoran los
miembros desconocidos, así que declararlo hoy es seguro.

```json
{
  "widgets": [
    {
      "name": "Próximos trenes",
      "short_name": "Trenes",
      "description": "Horarios de salida de tus estaciones guardadas",
      "tag": "trains",
      "template": "list",
      "data": "https://api.ejemplo.com/widgets/trenes.json",
      "type": "application/vnd.pwawidgets+json",
      "update": 900,
      "auth": true,
      "multiple": false,
      "sizes": ["2x2", "4x2"],
      "click": "https://ejemplo.com/salidas",
      "icons": [{ "src": "/icons/widget-96.png", "sizes": "96x96" }],
      "screenshots": [{ "src": "/shots/trenes.png", "sizes": "640x400" }]
    }
  ]
}
```

### Campos

| Campo | Obligatorio | Descripción |
| --- | --- | --- |
| `name` | sí | Título del widget en el selector |
| `description` | sí | Detalle mostrado en el selector |
| `tag` | sí | Identificador estable; se usa en bind links y actualizaciones |
| `template` | sí | Uno de los templates del host (ver abajo) |
| `data` | sí | URL HTTPS que devuelve el payload del widget |
| `type` | no | MIME type del payload; por defecto `application/vnd.pwawidgets+json` |
| `update` | no | Periodo de refresco solicitado en segundos. El host lo ajusta a los mínimos de plataforma (ver Modelo de actualización) |
| `auth` | no | `true` si `data` requiere un token vinculado (por defecto `false`) |
| `multiple` | no | Si se permiten varias instancias (por defecto `true`) |
| `sizes` | no | Tamaños de rejilla soportados, ej. `["2x2", "4x2"]`; el host puede aproximar |
| `click` | no | URL que se abre al tocar; por defecto `start_url` de la PWA |
| `icons` | no | Iconos específicos del widget; si no, se usan los `icons` del manifest |
| `screenshots` | no | Imágenes de vista previa para el selector |
| `short_name` | no | Título corto para celdas con espacio limitado |

## Templates

Los templates mapean un payload JSON a un conjunto fijo de layouts
`RemoteViews`. La v0 define cuatro:

| Template | Forma del payload | Se renderiza como |
| --- | --- | --- |
| `text` | `{ "title": str, "body": str, "footer": str? }` | Bloque de texto único |
| `list` | `{ "title": str, "items": [ { "title": str, "subtitle": str?, "icon": url?, "click": url? } ] }` | Colección con scroll vertical |
| `stat` | `{ "label": str, "value": str, "trend": "up"\|"down"\|"flat"?, "unit": str? }` | Número grande / KPI |
| `image` | `{ "title": str?, "image": url, "alt": str }` | Imagen única con pie |

Un host DEBE ignorar templates desconocidos y DEBERÍA mostrar el widget como
no disponible en vez de renderizar nada.

## El contrato del endpoint `data`

`GET <data>` → `200 OK`, `Content-Type: application/vnd.pwawidgets+json`
(también se acepta `application/json`).

```json
{
  "template": "list",
  "title": "Próximos trenes",
  "items": [
    { "title": "08:12 → Central", "subtitle": "Vía 4 · a tiempo" },
    { "title": "08:27 → Central", "subtitle": "Vía 4 · +5 min" }
  ],
  "updated_at": "2026-12-16T08:10:00Z",
  "expires": "2026-12-16T09:00:00Z",
  "state": "ok"
}
```

- `template` puede sobreescribir el template declarado en el manifest por
  respuesta.
- `expires` permite al backend suprimir refetches inútiles; el host lo trata
  como una pista sobre el periodo `update` solicitado.
- `state`: `"ok" | "empty" | "error" | "unbound"`. `unbound` pide al host que
  muestre UX de re-vinculación (token caducado o revocado).
- Se respetan las cabeceras de caché; el host DEBERÍA enviar
  `If-None-Match`/`If-Modified-Since`.
- Los payloads tienen tope (sugerido 64 KB) y se sanitizan: sin HTML, sin
  scripts, solo texto plano y URLs de imagen.

## Modelo de actualización

Aplican los límites duros de Android; la spec es honesta sobre ellos:

- `updatePeriodMillis` es ajustado por el SO a ≥ 30 minutos.
- El trabajo periódico de WorkManager se ajusta a ≥ 15 minutos y es inexacto.
- Un `update` solicitado por debajo de esos mínimos se ajusta silenciosamente.
- Las actualizaciones por push son posibles cuando el backend de la PWA
  dispara un refresco: versiones futuras podrían definir un endpoint relay;
  la v0 es solo polling.

## Autenticación: el handshake de bind

El host no puede leer el almacén de cookies del navegador, así que los widgets
autenticados usan un token de scope limitado entregado por deep link:

1. La página de la PWA renderiza un control "Conectar widget" que apunta a:

   ```
   pwawidgets://bind?pwa=<origin>&tag=<widget-tag>&data=<data-url>&token=<scoped-token>
   ```

   (TAMBIÉN debería proporcionarse un App Link `https://` con los mismos
   parámetros por fiabilidad).

2. El usuario lo toca dentro de la PWA estando logueado. El host captura el
   intent, guarda `{pwa, tag, data, token}` localmente y adjunta
   `Authorization: Bearer <token>` en cada fetch de `data`.

3. El ciclo de vida del token es responsabilidad del backend: DEBERÍA ser un
   token de scope widget, revocable (nunca la cookie de sesión), y devolver
   `401`/`state: "unbound"` dispara la UX de re-vinculación en el host.

Del lado servidor solo hace falta una primitiva nueva: un endpoint que emita
tokens de scope widget para el usuario logueado.

## Seguridad y privacidad

- Todas las URLs deben ser HTTPS; se rechaza cleartext.
- Los tokens se guardan en el almacenamiento privado del host (nunca en
  `RemoteViews`, nunca en logs).
- Los iconos/imágenes de los payloads se fetchean same-origin con `data` salvo
  que la política `crossorigin` lo permita; solo respuestas opacas.
- El host DEBE eliminar markup: los payloads son texto plano. RemoteViews no
  puede ejecutar nada, que es la defensa principal.
- Una PWA maliciosa solo puede rellenar sus propios widgets; el `scope` del
  manifest restringe qué widgets pertenecen a qué app.

## Relación con la propuesta WICG

El explainer del WICG define la forma del miembro (`name`, `tag`, `data`,
`update`, `auth`, `multiple`, indirección por template) y un modelo de
actualización centrado en el service worker (`widgetclick`, eventos
`install`/`uninstall`, `updateByTag`). Esta spec mantiene la forma del miembro
idéntica y reemplaza la dependencia del runtime del SW — que requiere soporte
de navegador inexistente — por polling del lado del host. Una futura
implementación en Chromium puede consumir los mismos manifests; el único
delta es *quién* fetchea `data`.

## Preguntas abiertas

- Ajustes por instancia (`multiple: true` + config por instancia) — necesita
  un contrato `settings` definido.
- Interacciones más allá de abrir URL (botones en ítems de lista que llamen a
  un endpoint).
- Diseño del relay de refresco por push.
- Registro de extensibilidad de templates vs. catálogo fijo.
