# pwa-widgets-mcp

**🇪🇸 Español abajo**

MCP server exposing the PWA Widgets for Android toolchain to any MCP-capable
assistant — inspect a live PWA, validate its `widgets` manifest member,
scaffold widget definitions, preview `data` endpoints and build auth bind
links.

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

## Tools

| Tool | What it does |
| --- | --- |
| `inspect_pwa` | Fetches a PWA URL, locates `<link rel="manifest">`, parses and validates the `widgets` member |
| `validate_widgets` | Validates a `widgets` array against `spec/widgets-manifest.schema.json` |
| `scaffold_widget` | Generates a ready-to-paste manifest snippet + the expected payload shape |
| `list_templates` | Shows the v0 template catalog (`text`, `list`, `stat`, `image`) |
| `preview_data` | Fetches a `data` endpoint and checks the payload against its template |
| `build_bind_link` | Generates the `pwawidgets://bind?...` deep link + HTML snippet for `auth: true` widgets |

## Tests

```bash
npm test   # spawns the server and exercises tools/list + validate_widgets
```

---

## Español

Servidor MCP que expone la toolchain de PWA Widgets para Android a cualquier
asistente compatible con MCP — inspeccionar una PWA real, validar el miembro
`widgets` del manifest, generar definiciones de widgets, previsualizar
endpoints `data` y construir los deep links de autenticación.

### Ejecutar

```bash
npm install
npm start        # transporte stdio
```

### Herramientas

| Herramienta | Qué hace |
| --- | --- |
| `inspect_pwa` | Fetchea la URL de una PWA, localiza `<link rel="manifest">`, parsea y valida el miembro `widgets` |
| `validate_widgets` | Valida un array `widgets` contra `spec/widgets-manifest.schema.json` |
| `scaffold_widget` | Genera un fragmento de manifest listo para pegar + la forma del payload esperado |
| `list_templates` | Muestra el catálogo de templates v0 (`text`, `list`, `stat`, `image`) |
| `preview_data` | Fetchea un endpoint `data` y comprueba el payload contra su template |
| `build_bind_link` | Genera el deep link `pwawidgets://bind?...` + snippet HTML para widgets `auth: true` |
