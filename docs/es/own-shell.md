# Tu propia app shell (nivel 2)

**🇬🇧 [Read in English](../en/own-shell.md)**

Dos formas de llevar los widgets de tu PWA a la pantalla de inicio del usuario:

| | Nivel 1 — hub compartido | Nivel 2 — shell propia |
| --- | --- | --- |
| App que instala el usuario | El hub genérico **PWA Widgets** | **Tu** app con tu marca |
| Tu trabajo | `widgets` en el manifest + endpoint `data` | Igual + un módulo Gradle generado |
| Código Android que escribes | ninguno | ninguno — lo genera `scripts/new-shell` |
| El picker muestra | "PWA Widgets" + tus widgets | Tu app + cada widget por nombre |
| Widgets con auth necesitan | link `pwawidgets://bind` en tu PWA | El mismo link dentro de tu panel |
| Se siente como | Una utilidad complementaria | Una función nativa de tu producto |

El nivel 2 es lo que hace [Arbora](../../android/arbora): una app mínima que
abre la URL de tu panel en un Custom Tab a pantalla completa **y** lleva el
motor de widgets integrado — el usuario recibe los widgets desde la misma app
que ya usa.

## Generar la shell

Desde la raíz del repo:

```bash
./scripts/new-shell com.acme.store https://panel.acme.com "Acme Store" \
    --tags 'sales:Ventas del día,catalog:Catálogo'
```

- `com.acme.store` — `applicationId` único (el módulo toma el último segmento:
  `android/store`).
- `https://panel.acme.com` — la URL que abre la app (obligatorio HTTPS).
- `"Acme Store"` — nombre en el launcher.
- `--tags 'tag:Label,…'` — una entrada por cada `tag` declarado en el manifest
  de tu PWA. Opcional; sin tags la shell solo expone el slot genérico.

El script copia el motor desde `android/arbora` (fuente única — tu shell
hereda los fixes del motor automáticamente) y regenera todo lo que depende de
los tags:

- Sustituye `applicationId`, `PANEL_URL`, host de app-links y `app_name`.
- Un `<CamelTag>WidgetReceiver` por tag (reclama solo sus propios bindings).
- Providers en el manifest → el picker del launcher lista cada widget por
  nombre.
- Mapa de pin en `BindWidgetActivity` → `pwawidgets://bind?tag=…` coloca el
  binding directamente en el provider correcto.
- `android/assetlinks.<módulo>.json` — plantilla Digital Asset Links para el
  TWA a pantalla completa.
- `include(":<módulo>")` en `settings.gradle.kts`.

## Después de generar

1. **Iconos** — reemplaza `res/mipmap-*` del módulo nuevo (el genérico sirve
   hasta publicar).
2. **Compila** — `cd android && gradle :<módulo>:assembleDebug`.
3. **Release** — firma un build release y súbelo a Play Console (o distribuye
   el APK por tu cuenta).
4. **Pantalla completa** — pon tu fingerprint SHA-256 de firma en
   `assetlinks.<módulo>.json` y sírvelo en
   `https://<tu-dominio>/.well-known/assetlinks.json`. Sin él la app funciona
   igual, solo se ve la barra de URL del navegador.
5. **Widgets con auth** — inserta `<pwa-widgets-menu>` en tu panel
   ([packages/panel-widgets-menu](../../packages/panel-widgets-menu)): un
   botón de header que lista tus widgets y dispara los links
   `pwawidgets://bind`. Apunta su `src` a un endpoint que devuelva
   `{widgets:[{tag,name,bindUrl}]}` cuando los tokens se emiten por usuario
   (ver [auth.md](auth.md)). Los públicos (`auth:false`) se siembran solos al
   abrir la app — no necesitan link.

## Para agentes de IA (MCP)

El tool `scaffold_shell` envuelve este script. Si el servidor MCP corre dentro
de un checkout del repo lo ejecuta directo; si no, devuelve el comando y la
lista de pasos:

```json
{
  "application_id": "com.acme.store",
  "panel_url": "https://panel.acme.com",
  "app_name": "Acme Store",
  "widgets": [
    { "tag": "sales", "label": "Ventas del día" },
    { "tag": "catalog", "label": "Catálogo" }
  ]
}
```

Checklist del agente para una integración nivel 2:

1. `inspect_pwa` — confirma que el manifest declara `widgets` y anota cada `tag`.
2. `scaffold_shell` — genera el módulo (pasa los mismos tags).
3. `gradle :<módulo>:assembleDebug` — verifica que compila.
4. Avisa al humano: reemplazar iconos, firmar, publicar, servir assetlinks.
5. Si algún widget es `auth:true`, agrega el link de bind a la UI del panel
   (`build_bind_link` lo genera).

## Actualizar tu shell

Las mejoras del motor llegan a `android/arbora`. Para jalarlas a tu shell,
borra el módulo y vuelve a correr `scripts/new-shell` — o aplica el diff a
mano. El generador vuelve a poner tus tags, ids y URLs.
