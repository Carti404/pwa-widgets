# PWA Widgets para Android

**🇬🇧 [Read in English](README.md)**

Widgets de pantalla de inicio de Android para cualquier Progressive Web App —
declarados por completo en el manifest de la app web. El desarrollador web no
necesita escribir ni una línea de código Android.

Este proyecto implementa una versión abierta y comunitaria de la
[propuesta WICG de PWA-driven Widgets](https://microsoftedge.github.io/MSEdgeExplainers/PWAWidgets/)
para Android, alineada con el miembro `widgets` del manifest.

**Demo PWA en vivo**: https://carti404.github.io/pwa-widgets/examples/demo-pwa/
— declara dos widgets (`trains`, `status`) que puedes inspeccionar ahora mismo.

**Instala la app hub**: https://github.com/Carti404/pwa-widgets/releases/download/latest/app-debug.apk
— siempre la build CI más reciente (firmada debug, solo sideload).

## Cómo funciona

```json
{
  "name": "Mi PWA",
  "widgets": [
    {
      "name": "Hoy",
      "tag": "hoy",
      "template": "list",
      "data": "https://api.ejemplo.com/widgets/hoy.json",
      "update": 3600,
      "auth": false
    }
  ]
}
```

1. Una PWA declara sus widgets en `manifest.json` con el miembro `widgets`.
2. La **app hub** (este repo, `android/`) lee el manifest de cualquier URL de
   PWA y expone sus widgets al launcher de Android.
3. El endpoint `data` de cada widget devuelve JSON, que la app renderiza de
   forma nativa con Jetpack Glance / RemoteViews.
4. La PWA sigue siendo una PWA — instalada desde Chrome como WebAPK normal.
   La app hub es un host de widgets complementario, nunca un wrapper.

## Estructura del repositorio

| Ruta | Descripción |
| --- | --- |
| `spec/` | Especificación del miembro `widgets` y explainer (EN/ES) |
| `spec/widgets-manifest.schema.json` | JSON Schema para validación |
| `android/` | La app hub open-source (Kotlin + Glance + WorkManager) |
| `packages/mcp-server/` | Servidor MCP: inspeccionar PWAs, validar manifests, generar widgets |
| `docs/` | Documentación para desarrolladores (`en/`, `es/`) |
| `examples/` | Manifest de una PWA de ejemplo y payload de datos |

## Inicio rápido para desarrolladores PWA

Ver [docs/es/getting-started.md](docs/es/getting-started.md)
([en](docs/en/getting-started.md)).

## Inicio rápido para asistentes de IA

El paquete `packages/mcp-server` expone herramientas MCP (`inspect_pwa`,
`validate_widgets`, `scaffold_widget`, `build_bind_link`) para que cualquier
asistente compatible con MCP ayude a un desarrollador a añadir widgets a su PWA.

```bash
cd packages/mcp-server
npm install
npm start   # transporte stdio
```

## Estado

Borrador inicial. Ningún navegador implementa la parte Android de la propuesta
de widgets del WICG — este proyecto es la implementación de referencia y banco
de pruebas. Si los navegadores adoptan el miembro de forma nativa, las apps
construidas sobre esta spec migran de forma transparente.

## Licencia

[Apache-2.0](LICENSE)
