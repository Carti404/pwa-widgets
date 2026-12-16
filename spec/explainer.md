# PWA Widgets on Android — Explainer

**Status**: community draft, v0.1
**Spanish version**: [explainer.es.md](explainer.es.md)
**Upstream alignment**: [WICG PWA-driven Widgets](https://microsoftedge.github.io/MSEdgeExplainers/PWAWidgets/)

## Problem

Android home screen widgets require an `AppWidgetProvider` declared inside an
installed APK. A PWA installed via Chrome's WebAPK pipeline cannot expose one:
the minted APK is a Google-signed stub with no extensible components. The web
platform therefore has no way to project a PWA onto the Android home screen's
widget surface, even though the same capability exists for PWAs on Windows
(Edge + Windows Widgets Board).

## Goals

- Let any PWA declare home screen widgets entirely in the web app manifest.
- Render widgets natively (`RemoteViews` via Jetpack Glance) — never a WebView
  in the launcher process.
- Update widget data through a declarative contract a web developer can
  implement with a static JSON file or a simple endpoint.
- Support authenticated widgets without handing session cookies to native code.
- Remain forward-compatible with the WICG `widgets` manifest member, so a
  future native implementation in browsers is a transparent upgrade.

## Non-goals

- Arbitrary HTML/CSS rendering inside widgets (the "free-form" widget class of
  the WICG proposal). OS-templated widgets only — this is also the only
  performance-safe option on Android.
- Modifying or enriching real WebAPKs. The minting server is closed
  infrastructure; this spec is implemented by a companion host app instead.
- iOS. WidgetKit is out of scope for this spec.

## Model

```
PWA manifest.json ── "widgets": [ WidgetDefinition* ]
        │
        ▼
Hub app (Android APK) ── AppWidgetProvider × N slots
        │   WorkManager: GET <data> (Bearer token if auth)
        ▼
Widget host (any launcher) ◄── RemoteViews rendered from template
```

The hub app is a *sidecar*. The PWA itself is still installed through the
browser as a normal WebAPK; tapping a widget opens `start_url` (or a
per-widget `click` URL) in the installed PWA or the default browser.

## The `widgets` manifest member

`widgets` is an array of widget definitions. Unknown members are ignored by
browsers, so declaring it is safe today.

```json
{
  "widgets": [
    {
      "name": "Next trains",
      "short_name": "Trains",
      "description": "Departure times for your saved stations",
      "tag": "trains",
      "template": "list",
      "data": "https://api.example.com/widgets/trains.json",
      "type": "application/vnd.pwawidgets+json",
      "update": 900,
      "auth": true,
      "multiple": false,
      "sizes": ["2x2", "4x2"],
      "click": "https://example.com/departures",
      "icons": [{ "src": "/icons/widget-96.png", "sizes": "96x96" }],
      "screenshots": [{ "src": "/shots/trains.png", "sizes": "640x400" }]
    }
  ]
}
```

### Fields

| Field | Required | Description |
| --- | --- | --- |
| `name` | yes | Widget title shown in the picker |
| `description` | yes | Shown in the picker detail |
| `tag` | yes | Stable identifier; used in bind links and updates |
| `template` | yes | One of the host's named templates (see below) |
| `data` | yes | HTTPS URL returning a widget payload |
| `type` | no | MIME type of the payload; defaults to `application/vnd.pwawidgets+json` |
| `update` | no | Requested refresh period in seconds. Host clamps to platform minimums (see Update model) |
| `auth` | no | `true` if `data` requires a bound token (default `false`) |
| `multiple` | no | Whether several instances may be added (default `true`) |
| `sizes` | no | Supported grid sizes, e.g. `["2x2", "4x2"]`; hosts may approximate |
| `click` | no | URL opened on tap; defaults to the PWA's `start_url` |
| `icons` | no | Widget-specific icons; falls back to manifest `icons` |
| `screenshots` | no | Picker preview images |
| `short_name` | no | Short title for constrained cells |

## Templates

Templates map a JSON payload to a fixed set of `RemoteViews` layouts. v0
defines four:

| Template | Payload shape | Renders as |
| --- | --- | --- |
| `text` | `{ "title": str, "body": str, "footer": str? }` | Single text block |
| `list` | `{ "title": str, "items": [ { "title": str, "subtitle": str?, "icon": url?, "click": url? } ] }` | Vertically scrollable collection |
| `stat` | `{ "label": str, "value": str, "trend": "up"\|"down"\|"flat"?, "unit": str? }` | Big number / KPI |
| `image` | `{ "title": str?, "image": url, "alt": str }` | Single image with caption |

A host MUST ignore unknown templates and SHOULD surface the widget as
unavailable rather than rendering nothing.

## The `data` endpoint contract

`GET <data>` → `200 OK`, `Content-Type: application/vnd.pwawidgets+json`
(plain `application/json` is also accepted).

```json
{
  "template": "list",
  "title": "Next trains",
  "items": [
    { "title": "08:12 → Central", "subtitle": "Platform 4 · on time" },
    { "title": "08:27 → Central", "subtitle": "Platform 4 · +5 min" }
  ],
  "updated_at": "2026-12-16T08:10:00Z",
  "expires": "2026-12-16T09:00:00Z",
  "state": "ok"
}
```

- `template` may override the manifest's declared template per response.
- `expires` lets the backend suppress useless refetches; hosts treat it as a
  hint on top of the requested `update` period.
- `state`: `"ok" | "empty" | "error" | "unbound"`. `unbound` asks the host to
  prompt re-binding (auth token expired or revoked).
- Cache headers are honored; hosts SHOULD send `If-None-Match`/`If-Modified-Since`.
- Payloads are capped (suggested 64 KB) and sanitized: no HTML, no scripts,
  plain text and image URLs only.

## Update model

Android hard limits apply; the spec is honest about them:

- `updatePeriodMillis` is clamped by the OS to ≥ 30 minutes.
- WorkManager periodic work is clamped to ≥ 15 minutes and is inexact.
- Requested `update` below these floors is clamped silently.
- Push-driven updates are possible when the PWA's backend triggers a refresh:
  future versions may define a relay endpoint; v0 is polling-only.

## Authentication: the bind handshake

Hosts cannot read the browser's cookie jar, so authenticated widgets use a
scoped token delivered by deep link:

1. The PWA page renders a "Connect widget" control pointing to:

   ```
   pwawidgets://bind?pwa=<origin>&tag=<widget-tag>&data=<data-url>&token=<scoped-token>
   ```

   (an `https://` App Link with the same parameters SHOULD also be provided
   for reliability).

2. The user taps it inside the PWA while logged in. The host captures the
   intent, stores `{pwa, tag, data, token}` locally, and attaches
   `Authorization: Bearer <token>` to every `data` fetch.

3. Token lifecycle is the backend's responsibility: it SHOULD be a
   widget-scoped, revocable token (never the session cookie), and returning
   `401`/`state: "unbound"` triggers re-binding UX in the host.

The server side only needs one new primitive: an endpoint that issues
widget-scoped tokens for the logged-in user.

## Security & privacy

- All URLs must be HTTPS; cleartext is refused.
- Tokens are stored in the host's private storage (never in `RemoteViews`,
  never in logs).
- Icons/images in payloads are fetched same-origin with `data` unless
  `crossorigin` policy allows; opaque responses only.
- The host MUST strip markup: payloads are plain text. RemoteViews cannot
  execute anything, which is the primary defense.
- A malicious PWA can only fill its own widgets; the manifest's `scope`
  constrains which widgets belong to which app.

## Relationship to the WICG proposal

The WICG explainer defines the member shape (`name`, `tag`, `data`, `update`,
`auth`, `multiple`, template indirection) and a service-worker-centric update
model (`widgetclick`, `install`/`uninstall` events, `updateByTag`). This spec
keeps the member shape identical and replaces the SW runtime dependency —
which requires browser support that does not exist — with host-side polling.
A future Chromium implementation can consume the same manifests; the only
delta is *who* fetches `data`.

## Open questions

- Free-form instance settings per widget (`multiple: true` + per-instance
  config) — needs a defined `settings` contract.
- Interactions beyond open-URL (buttons in list items hitting an endpoint).
- Push-driven refresh relay design.
- Template extensibility registry vs. fixed catalog.
