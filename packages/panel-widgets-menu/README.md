# pwa-widgets-menu

**🇪🇸 Español abajo**

Framework-agnostic web component that gives your PWA a permanent
"Add to home screen" entry point for its widgets — the missing piece for
[level-2 shells](../../docs/en/own-shell.md) and auth widgets.

The toast/`appinstalled` offer fires once and never repeats inside a Custom
Tab. This element renders a header-style button that lists the widgets your
manifest declares and navigates to `pwawidgets://bind?…` deep links, which
your shell app (or the shared hub) turns into the native pin dialog.

## Install

```html
<script type="module" src="pwa-widgets-menu.js"></script>
<pwa-widgets-menu></pwa-widgets-menu>
```

Zero dependencies, ~8 KB, works in any framework (or plain HTML).

## Modes

**Manifest mode** (default) — reads your `<link rel="manifest">`, lists every
entry in `widgets[]`, and builds bind links client-side:

```html
<pwa-widgets-menu></pwa-widgets-menu>
```

**Endpoint mode** — point `src` at a JSON route that returns ready-made bind
links (required for `auth:true` widgets, whose tokens must be issued
server-side per logged-in user):

```html
<pwa-widgets-menu src="/api/widgets/bind-links"></pwa-widgets-menu>
```

Expected response shape:

```json
{
  "widgets": [
    { "tag": "sales", "name": "Daily sales", "bindUrl": "pwawidgets://bind?pwa=…&tag=sales&data=…&token=…" }
  ]
}
```

Entries missing `bindUrl` get one built from `{tag, data}` + `pwa=<origin>`.

## Attributes

| Attribute | Purpose |
| --- | --- |
| `src` | Endpoint returning `{widgets:[…]}` (see above) |
| `manifest-url` | Override manifest auto-detection |
| `token` | Token appended to every client-built bind link |
| `lang` | `en` / `es` UI strings (defaults to `document.documentElement.lang`) |
| `always-show` | Disable the Android-UA gate (testing, custom shells) |

## Events & theming

- `pwa-widgets:add` (`{detail:{tag, bindUrl}}`) fires after navigating to a
  bind link — listen to it to show a "install the app if nothing opened"
  hint.
- CSS vars: `--pwm-accent`, `--pwm-bg`, `--pwm-fg`, `--pwm-muted`,
  `--pwm-border`.

## Behavior notes

- Hidden by default outside Android (the hub/shell apps only exist there).
- Entries load lazily on first open; Escape/backdrop/outside-click close.
- In your shell, surface this element somewhere permanent — a header button,
  a settings row — so users can (re)bind widgets any time.

---

## Español

Web component framework-agnóstico que da a tu PWA un punto de entrada
permanente para vincular sus widgets — la pieza que falta para las
[shells nivel 2](../../docs/es/own-shell.md) y los widgets con auth.

```html
<script type="module" src="pwa-widgets-menu.js"></script>
<pwa-widgets-menu></pwa-widgets-menu>
```

- **Modo manifest** (default): lee tu `<link rel="manifest">` y construye los
  links `pwawidgets://bind` del lado cliente.
- **Modo endpoint**: `src="/api/widgets/bind-links"` devolviendo
  `{widgets:[{tag,name,bindUrl}]}` — obligatorio para `auth:true` (los tokens
  se emiten del lado servidor por usuario logueado).
- Se oculta fuera de Android; `always-show` desactiva el gate.
- Eventos `pwa-widgets:add` y theming por variables CSS (`--pwm-accent`…).
