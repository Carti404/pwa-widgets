# PWA Widgets for Android

**🇪🇸 [Leer en español](README.es.md)**

Android home screen widgets for any Progressive Web App — declared entirely in the
web app manifest. No Android code required from the web developer.

This project implements an open, community-driven version of the
[WICG PWA-driven Widgets proposal](https://microsoftedge.github.io/MSEdgeExplainers/PWAWidgets/)
for Android, aligned with the `widgets` manifest member.

**Live demo PWA**: https://carti404.github.io/pwa-widgets/examples/demo-pwa/
— declares two widgets (`trains`, `status`) you can inspect right now.

**Install the hub app**: https://github.com/Carti404/pwa-widgets/releases/download/latest/app-debug.apk
— always the newest CI build (debug-signed, sideload only).

## How it works

```json
{
  "name": "My PWA",
  "widgets": [
    {
      "name": "Today",
      "tag": "today",
      "template": "list",
      "data": "https://api.example.com/widgets/today.json",
      "update": 3600,
      "auth": false
    }
  ]
}
```

1. A PWA declares widgets in its `manifest.json` using the `widgets` member.
2. The **hub app** (this repo, `android/`) reads the manifest of any PWA URL and
   exposes its widgets to the Android launcher.
3. Each widget's `data` endpoint returns JSON, which the hub renders natively
   with Jetpack Glance / RemoteViews.
4. The PWA stays a PWA — installed through Chrome as a regular WebAPK. The hub
   app is a companion widget host, never a wrapper.

## Repository layout

| Path | Description |
| --- | --- |
| `spec/` | The `widgets` manifest member spec and explainer (EN/ES) |
| `spec/widgets-manifest.schema.json` | JSON Schema for validation |
| `android/` | The open-source hub app (Kotlin + Glance + WorkManager) |
| `packages/mcp-server/` | MCP server: inspect PWAs, validate manifests, scaffold widgets |
| `docs/` | Developer documentation (`en/`, `es/`) |
| `examples/` | A demo PWA manifest and widget data payload |

## Quick start for PWA developers

See [docs/en/getting-started.md](docs/en/getting-started.md)
([es](docs/es/getting-started.md)).

## Quick start for AI assistants

The `packages/mcp-server` package exposes MCP tools (`inspect_pwa`,
`validate_widgets`, `scaffold_widget`, `build_bind_link`) so any MCP-capable
assistant can help a developer add widgets to their PWA.

```bash
cd packages/mcp-server
npm install
npm start   # stdio transport
```

## Status

Early draft. The Android side of the WICG widgets proposal is unimplemented by
every browser — this project is the reference implementation and test bed.
If browsers adopt the member natively, apps built against this spec migrate
transparently.

## License

[Apache-2.0](LICENSE)
