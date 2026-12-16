# PWA Widgets for Android

**🇪🇸 [Leer en español](README.es.md)**

Android home screen widgets for any Progressive Web App — declared entirely in the
web app manifest. No Android code required from the web developer.

This project implements an open, community-driven version of the
[WICG PWA-driven Widgets proposal](https://microsoftedge.github.io/MSEdgeExplainers/PWAWidgets/)
for Android, aligned with the `widgets` manifest member.

**Live demo PWA**: https://carti404.github.io/pwa-widgets/examples/demo-pwa/
— declares five widgets (`trains`, `status`, `steps`, `weather`, `cam`)
showcasing every template and theming field.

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
| `android/` | The open-source hub app (Kotlin + Glance + WorkManager); `android/arbora` is a branded shell example |
| `scripts/new-shell` | Generator: clone the shell module with your app id, panel URL, name and per-tag receivers |
| `packages/mcp-server/` | MCP server: inspect PWAs, validate manifests, scaffold widgets and shells |
| `packages/panel-widgets-menu/` | `<pwa-widgets-menu>` web component: permanent "add widget" entry point for panels |
| `docs/` | Developer documentation (`en/`, `es/`) |
| `examples/` | A demo PWA manifest and widget data payload |

## Quick start for PWA developers

See [docs/en/getting-started.md](docs/en/getting-started.md)
([es](docs/es/getting-started.md)). Want your own branded app with the widgets
built-in instead of the shared hub? That's one generated module away —
[docs/en/own-shell.md](docs/en/own-shell.md)
([es](docs/es/own-shell.md)).

## Quick start for AI assistants

The `packages/mcp-server` package exposes MCP tools (`inspect_pwa`,
`widget_contract`, `scaffold_widget`, `validate_payload`, `preview_data`,
`build_bind_link`, `scaffold_shell`…) so any MCP-capable assistant can help a
developer add widgets to their PWA — or generate their own branded shell app.

```bash
cd packages/mcp-server
npm install
npm start   # stdio transport
```

## Platforms & roadmap

- **Android** — the hub app in `android/` (working today, CI-built APK).
- **iOS** — a WidgetKit twin: same `widgets` member + payload contract,
  TimelineProvider entries instead of WorkManager. Planned as `ios/` —
  needs an Apple Developer account for distribution.
- **Windows** — the payload maps naturally onto Adaptive Cards for the
  Widgets Board (packaged app required) or a desktop companion host.

The contract stays identical across platforms — only the host changes.

## Credits

A **[Devnycs](https://tech-service.com.mx)** project, conceived and directed
by **[@Carti404](https://github.com/Carti404)** and built hand-in-hand with
**SWE-2**, Cognition AI's software engineering agent
([Devin](https://devin.ai)) — idea, product calls and field testing by the
human; implementation, CI and docs by the agent. See [AUTHORS.md](AUTHORS.md).

## Support the project

If this helps you, you can support ongoing work (F-Droid publishing, iOS
build infra, docs) via the links in
[`.github/FUNDING.yml`](.github/FUNDING.yml) — or contribute code, issues and
translations. Every bit helps.

## Status

Early draft. The Android side of the WICG widgets proposal is unimplemented by
every browser — this project is the reference implementation and test bed.
If browsers adopt the member natively, apps built against this spec migrate
transparently.

## License

[Apache-2.0](LICENSE)
