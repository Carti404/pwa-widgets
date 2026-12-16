# pwa-widgets-mcp

**🇪🇸 Español abajo**

MCP server for the PWA Widgets for Android toolchain — inspect live PWAs,
validate the `widgets` manifest member, learn the payload contract, scaffold
manifest entries and data endpoints, and build auth bind links.

Built to be self-explanatory for humans and AI agents alike: every tool
answers in the same envelope.

```json
{
  "ok": true,
  "summary": "Human-readable answer in one or two sentences.",
  "data": { "…": "machine-readable result" },
  "problems": [{ "path": "items[2]", "message": "…", "fix": "…" }],
  "next": ["suggested follow-up action or tool call"]
}
```

## Run

```bash
npm install
npm start        # stdio transport
```

Or register it in your assistant's MCP config:

```json
{
  "mcpServers": {
    "pwa-widgets": {
      "command": "node",
      "args": ["packages/mcp-server/src/index.js"]
    }
  }
}
```

## The mental model

A PWA declares a `widgets` member in its Web App Manifest. Each widget points
at an HTTPS `data` endpoint returning a JSON payload (title, items, stat,
image, theme colors, action buttons). A hub app on Android reads the manifest,
fetches the payload on a timer, and paints a native home-screen widget.

Typical flow:

1. `inspect_pwa` — does the PWA already declare widgets?
2. `widget_contract` — the full payload reference + platform limits
3. `scaffold_widget` — manifest snippet + example payload, ready to paste
4. `validate_payload` — check a payload object before deploying
5. `preview_data` — verify the live endpoint serves a valid payload
6. `build_bind_link` — only for `auth: true` widgets (token handshake)

## Tools

| Tool | What it does |
| --- | --- |
| `inspect_pwa` | Fetches a PWA URL, locates `<link rel="manifest">`, parses and validates `widgets` |
| `widget_contract` | Full payload reference: shared fields, per-template shapes + examples, platform limits |
| `validate_widgets` | Validates a `widgets` array against `spec/widgets-manifest.schema.json` |
| `validate_payload` | Checks an inline payload object (colors, progress, actions, items…) before deploying |
| `scaffold_widget` | Ready-to-paste manifest entry + complete example payload for the template |
| `list_templates` | The 4-template catalog (`text`, `list`, `stat`, `image`) with examples |
| `preview_data` | Fetches a live `data` endpoint and validates its payload with fix hints |
| `build_bind_link` | `pwawidgets://bind?...` deep link + HTML snippet for `auth: true` widgets |

## Example agent prompts

- "Audit https://myapp.com — does it declare widgets? What's missing?"
- "I want a widget showing today's orders: scaffold it and give me the JSON my API should return."
- "Here's my payload object — validate it before I deploy."
- "Generate the bind link for my `orders` widget."

## Tests

```bash
npm test   # spawns the server and exercises tools/list + validate_widgets
```

---

## Español

Servidor MCP para la toolchain de PWA Widgets en Android — inspeccionar PWAs
reales, validar el miembro `widgets` del manifest, aprender el contrato de
payload, generar fragmentos de manifest y endpoints `data`, y construir los
deep links de autenticación.

Hecho para ser auto-explicativo tanto para humanos como para agentes de IA:
todas las herramientas responden con el mismo sobre (`ok`, `summary`, `data`,
`problems` con `fix`, `next`).

### Ejecutar

```bash
npm install
npm start        # transporte stdio
```

### Herramientas

| Herramienta | Qué hace |
| --- | --- |
| `inspect_pwa` | Fetchea la URL de una PWA, localiza `<link rel="manifest">`, parsea y valida `widgets` |
| `widget_contract` | Referencia completa del payload: campos compartidos, formas por template + ejemplos, límites de plataforma |
| `validate_widgets` | Valida un array `widgets` contra `spec/widgets-manifest.schema.json` |
| `validate_payload` | Comprueba un objeto payload inline (colores, progreso, acciones, ítems…) antes de desplegar |
| `scaffold_widget` | Entrada de manifest lista para pegar + payload de ejemplo completo del template |
| `list_templates` | Catálogo de 4 templates (`text`, `list`, `stat`, `image`) con ejemplos |
| `preview_data` | Fetchea un endpoint `data` en vivo y valida su payload con pistas de arreglo |
| `build_bind_link` | Deep link `pwawidgets://bind?...` + snippet HTML para widgets `auth: true` |
