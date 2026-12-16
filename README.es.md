# PWA Widgets para Android

**🇬🇧 [Read in English](README.md)**

Widgets de pantalla de inicio de Android para cualquier Progressive Web App —
declarados por completo en el manifest de la app web. El desarrollador web no
necesita escribir ni una línea de código Android.

Este proyecto implementa una versión abierta y comunitaria de la
[propuesta WICG de PWA-driven Widgets](https://microsoftedge.github.io/MSEdgeExplainers/PWAWidgets/)
para Android, alineada con el miembro `widgets` del manifest.

**Demo PWA en vivo**: https://carti404.github.io/pwa-widgets/examples/demo-pwa/
— declara cinco widgets (`trains`, `status`, `steps`, `weather`, `cam`)
cubriendo todos los templates y campos de personalización.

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
| `android/` | La app hub open-source (Kotlin + Glance + WorkManager); `android/arbora` es un ejemplo de shell con marca propia |
| `scripts/new-shell` | Generador: clona el módulo shell con tu app id, URL de panel, nombre y receivers por tag |
| `packages/mcp-server/` | Servidor MCP: inspeccionar PWAs, validar manifests, generar widgets y shells |
| `packages/panel-widgets-menu/` | Web component `<pwa-widgets-menu>`: entrada permanente "añadir widget" para paneles |
| `docs/` | Documentación para desarrolladores (`en/`, `es/`) |
| `examples/` | Manifest de una PWA de ejemplo y payload de datos |

## Inicio rápido para desarrolladores PWA

Ver [docs/es/getting-started.md](docs/es/getting-started.md)
([en](docs/en/getting-started.md)). ¿Quieres tu propia app con marca y los
widgets integrados en vez del hub compartido? Está a un módulo generado de
distancia — [docs/es/own-shell.md](docs/es/own-shell.md)
([en](docs/en/own-shell.md)).

## Inicio rápido para asistentes de IA

El paquete `packages/mcp-server` expone herramientas MCP (`inspect_pwa`,
`widget_contract`, `scaffold_widget`, `validate_payload`, `preview_data`,
`build_bind_link`, `scaffold_shell`…) para que cualquier asistente compatible
con MCP ayude a un desarrollador a añadir widgets a su PWA — o a generar su
propia app shell con marca.

```bash
cd packages/mcp-server
npm install
npm start   # transporte stdio
```

## Plataformas y roadmap

- **Android** — la app hub en `android/` (funcionando hoy, APK por CI).
- **iOS** — un gemelo con WidgetKit: mismo miembro `widgets` y contrato de
  payload, TimelineProvider en lugar de WorkManager. Planeado como `ios/` —
  requiere cuenta de Apple Developer para distribuir.
- **Windows** — el payload mapea de forma natural a Adaptive Cards para el
  Widgets Board (requiere app empaquetada) o un host de escritorio propio.

El contrato es idéntico en todas las plataformas — solo cambia el host.

## Créditos

Un proyecto de **[Devnycs](https://tech-service.com.mx)**, concebido y
dirigido por **[@Carti404](https://github.com/Carti404)** y construido de la
mano de **SWE-2**, el agente de ingeniería de software de Cognition AI
([Devin](https://devin.ai)) — idea, decisiones de producto y pruebas de campo
del humano; implementación, CI y documentación del agente.
Ver [AUTHORS.md](AUTHORS.md).

## Apoya el proyecto

Si te sirve, puedes apoyar el trabajo futuro (publicación en F-Droid,
infra de iOS, docs) con los enlaces de
[`.github/FUNDING.yml`](.github/FUNDING.yml) — o contribuyendo código, issues
y traducciones. Todo ayuda.

## Estado

Borrador inicial. Ningún navegador implementa la parte Android de la propuesta
de widgets del WICG — este proyecto es la implementación de referencia y banco
de pruebas. Si los navegadores adoptan el miembro de forma nativa, las apps
construidas sobre esta spec migran de forma transparente.

## Licencia

[Apache-2.0](LICENSE)
