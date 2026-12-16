# Contributing

**🇪🇸 [Contribuir — español](#contribuir-español)**

Thanks for your interest in contributing! This is a community project to bring
Android home screen widgets to Progressive Web Apps.

## Ways to contribute

- **Spec feedback**: open an issue or discussion about the `widgets` manifest
  member in `spec/explainer.md`. Alignment with the WICG PWA-driven Widgets
  proposal matters — flag divergences.
- **Android app**: Kotlin code lives in `android/`. Jetpack Glance for widget
  UI, WorkManager for refresh, kotlinx.serialization for parsing.
- **MCP server**: Node.js (ESM, no build step) in `packages/mcp-server/`.
- **Docs**: all documentation is bilingual. Every page lives in both
  `docs/en/` and `docs/es/` — please update both, or mark the translation
  as stale at the top of the file.

## Ground rules

- Code, identifiers, comments and commit messages: **English**.
- Documentation: **English and Spanish**.
- Keep the manifest contract backward compatible — additive fields only.
- No Google-proprietary dependencies: the project must build and run without
  Play services (F-Droid compatible).

## Pull requests

Small, focused PRs. Include a description of *why*, not just *what*.

---

## Contribuir (español)

¡Gracias por tu interés! Este es un proyecto comunitario para llevar los
widgets de pantalla de inicio de Android a las Progressive Web Apps.

### Formas de contribuir

- **Feedback de la spec**: abre un issue o discusión sobre el miembro
  `widgets` del manifest en `spec/explainer.md`. La alineación con la
  propuesta WICG de PWA-driven Widgets importa — señala divergencias.
- **App Android**: el código Kotlin está en `android/`. Jetpack Glance para
  la UI del widget, WorkManager para las actualizaciones,
  kotlinx.serialization para el parseo.
- **Servidor MCP**: Node.js (ESM, sin build) en `packages/mcp-server/`.
- **Documentación**: toda la documentación es bilingüe. Cada página existe en
  `docs/en/` y `docs/es/` — actualiza ambas, o marca la traducción como
  desactualizada al inicio del archivo.

### Reglas básicas

- Código, identificadores, comentarios y mensajes de commit: **inglés**.
- Documentación: **inglés y español**.
- Mantén el contrato del manifest retrocompatible — solo campos aditivos.
- Sin dependencias propietarias de Google: el proyecto debe compilar y
  funcionar sin Play services (compatible con F-Droid).

### Pull requests

PRs pequeños y enfocados. Describe el *porqué*, no solo el *qué*.
