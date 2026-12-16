# Getting started — add a widget to your PWA

**🇪🇸 [Versión en español](../es/getting-started.md)**

You need three things: a `widgets` entry in your manifest, a `data` endpoint
that returns JSON, and the hub app installed on the user's device.

## 1. Declare the widget

Add the `widgets` member to your `manifest.json`. Browsers that don't know it
ignore it safely.

```json
{
  "widgets": [
    {
      "name": "Today",
      "description": "A summary of your day",
      "tag": "today",
      "template": "list",
      "data": "https://api.yourapp.com/widgets/today.json",
      "update": 3600,
      "auth": false
    }
  ]
}
```

Full field reference: [spec/explainer.md](../../spec/explainer.md#fields).
Validate it any time with `spec/widgets-manifest.schema.json` or the MCP
`validate_widgets` tool.

## 2. Implement the `data` endpoint

`GET https://api.yourapp.com/widgets/today.json` must return `200` with a JSON
body matching your template. A static file works too — `data` can point to any
HTTPS URL, so a build-time-generated JSON is a valid widget.

```json
{
  "title": "Today",
  "items": [
    { "title": "09:00 Standup", "subtitle": "Room 2" },
    { "title": "13:00 Dentist", "subtitle": "Dr. Ruiz" }
  ],
  "state": "ok"
}
```

Contract details and the four templates (`text`, `list`, `stat`, `image`):
[data-contract.md](data-contract.md).

## 3. (Only if `auth: true`) Issue widget tokens

The hub app cannot see the user's browser session. Provide a "Connect widget"
link that hands a scoped token to the app:

```html
<a href="pwawidgets://bind?pwa=https%3A%2F%2Fyourapp.com&tag=today&data=https%3A%2F%2Fapi.yourapp.com%2Fwidgets%2Ftoday.json&token=WIDGET_TOKEN">
  Connect widget
</a>
```

Generate `WIDGET_TOKEN` server-side for the logged-in user — scoped to the
widget, revocable, never the session cookie. Details: [auth.md](auth.md).

## 4. Test it

- Install the hub app on an Android device (or emulator).
- In the hub app, paste your PWA's URL. It fetches the manifest and lists the
  declared widgets.
- Long-press the launcher → Widgets → pick yours.
- Watch `data` requests hit your endpoint on the refresh schedule.

## Development without a device

The MCP server can inspect and validate everything except rendering:

```bash
cd packages/mcp-server && npm install && npm start
```

Tools: `inspect_pwa` (fetch + parse a live PWA's manifest), `validate_widgets`
(schema check), `scaffold_widget` (generate the manifest snippet),
`preview_data` (fetch your `data` endpoint and check the payload shape),
`build_bind_link` (generate the auth deep link).
