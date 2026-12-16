# The `data` endpoint contract

**🇪🇸 [Versión en español](../es/data-contract.md)**

## Request

```
GET <data>
Accept: application/vnd.pwawidgets+json, application/json
Authorization: Bearer <token>        # only when the widget has auth: true
If-None-Match: <etag>                # when the host has a cached copy
```

- HTTPS only.
- The host sends a `User-Agent` identifying itself (`PWAWidgets/<version>`);
  you may allowlist it.
- No cookies are ever sent. Authentication is exclusively the bound token.

## Response

`200 OK`, JSON body ≤ 64 KB (recommended cap). `304` on conditional requests.
All text is rendered as plain text — markup is stripped.

| Field | Type | Notes |
| --- | --- | --- |
| `template` | string | Optional; overrides the manifest template for this response |
| `title` | string | Widget header |
| `updated_at` | ISO 8601 | Informational |
| `expires` | ISO 8601 | Hosts avoid refetching before this time |
| `state` | enum | `"ok"`, `"empty"`, `"error"`, `"unbound"` |
| `accent` | `#RRGGBB` | Theme color: titles, dividers, dots, stat values, buttons |
| `background` | `#RRGGBB` | Card background override (default: day/night theme) |
| `text_color` | `#RRGGBB` | Primary text color; the muted color derives at 65% alpha |
| `progress` | number | 0.0–1.0 → native progress bar (in `text`/`stat`) |
| `actions` | array | Up to 2 buttons: `{ "label": "Open", "url": "https://…" }` or `{ "label": "Refresh", "action": "refresh" }` |

`unbound` tells the host the token is invalid — it will surface re-binding UI.
Return `401` with the same effect if you prefer plain HTTP semantics.

### `text`

```json
{ "title": "Status", "body": "All systems operational", "footer": "checked 2 min ago" }
```

### `list`

```json
{
  "title": "Next trains",
  "items": [
    { "title": "08:12 → Central", "subtitle": "Platform 4", "icon": "https://api.example.com/i/train.png", "click": "https://example.com/departures/0812" }
  ]
}
```

`items` renders as a vertically scrollable collection. `subtitle`, `icon`
(HTTPS bitmap shown as a leading thumbnail), `value` (right-aligned accent
text — times, prices, counts) and `click` are optional per item.

### `stat`

```json
{ "label": "Steps today", "value": "8,432", "unit": "steps",
  "trend": { "direction": "up", "text": "+6%" }, "progress": 0.84 }
```

`trend.direction` is `"up"`, `"down"` or `"flat"` (arrow glyph);
`trend.text` is any short label rendered next to it.

### `image`

```json
{ "title": "Front door", "image": "https://api.example.com/cam/front.jpg", "alt": "Camera snapshot" }
```

`image` must be HTTPS. The host fetches it directly; set appropriate cache
headers and expect it to be cached between refreshes.

## Errors

- Non-2xx → host keeps the last good payload and retries next cycle.
- Malformed JSON or unknown `template` → widget shows an unavailable state.
- Slow endpoints: the fetch timeout is ~10 s. Keep payloads small and fast —
  this runs on a battery budget.
