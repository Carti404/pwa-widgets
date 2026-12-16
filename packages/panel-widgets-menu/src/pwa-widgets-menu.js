/**
 * <pwa-widgets-menu> — framework-agnostic "Add to home screen" widget menu.
 *
 * Drop this element into any PWA panel (level-2 shell companion) and Android
 * users get a permanent entry point that lists the widgets declared in the
 * web app manifest and fires `pwawidgets://bind?…` deep links — the shell app
 * (or the shared hub) picks them up and shows the native pin dialog.
 *
 * Usage:
 *   <script type="module" src="pwa-widgets-menu.js"></script>
 *   <pwa-widgets-menu></pwa-widgets-menu>                    <!-- reads manifest -->
 *   <pwa-widgets-menu src="/api/widgets/bind-links"></pwa-widgets-menu>
 *
 * Modes:
 *   - `src` attribute → GETs {widgets:[{tag,name,bindUrl}]} — use this when
 *     your backend issues per-widget tokens (auth:true widgets).
 *   - no `src` → reads <link rel="manifest"> (or `manifest-url` attr) and
 *     builds bind links client-side. `token` attr is appended to every link.
 *
 * The element hides itself when the UA is not Android (same gate as the hub).
 * Theming via CSS vars: --pwm-accent, --pwm-bg, --pwm-fg, --pwm-muted,
 * --pwm-border.
 *
 * Events: 'pwa-widgets:add' ({detail:{tag}}) fires after navigating to a
 * bind link — listen to it to show your own "install the app if nothing
 * opened" hint.
 */

const STRINGS = {
  en: {
    title: "Home screen widgets",
    add: "Add",
    loading: "Loading…",
    empty: "This app declares no widgets.",
    error: "Widgets couldn't be loaded.",
    close: "Close",
    trigger: "Home screen widgets",
  },
  es: {
    title: "Widgets de inicio",
    add: "Añadir",
    loading: "Cargando…",
    empty: "Esta instancia no declara widgets.",
    error: "No se pudieron cargar los widgets.",
    close: "Cerrar",
    trigger: "Widgets de pantalla de inicio",
  },
};

const ICON_SVG = `<svg viewBox="0 0 24 24" width="22" height="22" fill="none" aria-hidden="true">
  <rect x="3" y="3" width="8" height="8" rx="1.5" fill="currentColor"/>
  <rect x="13" y="3" width="8" height="8" rx="1.5" fill="currentColor" opacity=".55"/>
  <rect x="3" y="13" width="8" height="8" rx="1.5" fill="currentColor" opacity=".55"/>
  <rect x="13" y="13" width="8" height="8" rx="1.5" fill="currentColor"/>
</svg>`;

const CSS = `
  :host {
    display: inline-block;
    position: relative;
    font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
    --_accent: var(--pwm-accent, #1a73e8);
    --_bg: var(--pwm-bg, #ffffff);
    --_fg: var(--pwm-fg, #1f1f1f);
    --_muted: var(--pwm-muted, #5f6368);
    --_border: var(--pwm-border, #e0e0e0);
  }
  :host([hidden]) { display: none; }
  button { font: inherit; cursor: pointer; }
  .trigger {
    display: inline-flex; align-items: center; justify-content: center;
    min-width: 40px; min-height: 40px; padding: 8px;
    border: none; border-radius: 10px; background: transparent;
    color: var(--_fg);
  }
  .trigger:hover { background: color-mix(in srgb, var(--_fg) 8%, transparent); }
  .backdrop {
    position: fixed; inset: 0; z-index: 40; border: none; padding: 0;
    background: rgba(15, 23, 42, .3); backdrop-filter: blur(2px);
  }
  .panel {
    position: fixed; left: 14px; right: 14px; z-index: 50;
    top: max(60px, calc(env(safe-area-inset-top, 0px) + 52px));
    display: flex; flex-direction: column; overflow: hidden;
    border: 1px solid var(--_border); border-radius: 16px;
    background: var(--_bg); color: var(--_fg);
    box-shadow: 0 20px 50px rgba(0,0,0,.25);
    animation: pwm-in .14s ease-out;
  }
  @media (min-width: 640px) {
    .panel {
      position: absolute; left: auto; right: 0; top: calc(100% + 8px);
      width: 320px; box-shadow: 0 8px 24px rgba(0,0,0,.18);
    }
    .backdrop { display: none; }
  }
  @keyframes pwm-in { from { opacity: 0; transform: translateY(-4px); } }
  .head {
    display: flex; align-items: center; justify-content: space-between;
    gap: 8px; padding: 12px 16px;
    border-bottom: 1px solid var(--_border);
  }
  .head h2 { margin: 0; font-size: 14px; font-weight: 700; }
  .close {
    display: inline-flex; padding: 4px; border: none; border-radius: 8px;
    background: transparent; color: var(--_muted); font-size: 18px; line-height: 1;
  }
  .close:hover { color: var(--_fg); background: color-mix(in srgb, var(--_fg) 8%, transparent); }
  ul { margin: 0; padding: 0; list-style: none; }
  li.row {
    display: flex; align-items: center; justify-content: space-between;
    gap: 12px; padding: 12px 16px;
  }
  li.row + li.row { border-top: 1px solid var(--_border); }
  .name {
    min-width: 0; overflow: hidden; text-overflow: ellipsis;
    white-space: nowrap; font-size: 14px; font-weight: 600;
  }
  .desc {
    min-width: 0; overflow: hidden; text-overflow: ellipsis;
    white-space: nowrap; font-size: 12px; color: var(--_muted); font-weight: 400;
  }
  .add {
    flex-shrink: 0; padding: 6px 14px; border: none; border-radius: 999px;
    background: var(--_accent); color: #fff; font-size: 12px; font-weight: 600;
  }
  .add:active { filter: brightness(.92); }
  li.state { padding: 24px 16px; text-align: center; font-size: 13px; color: var(--_muted); }
`;

class PwaWidgetsMenu extends HTMLElement {
  static observedAttributes = ["src", "manifest-url", "token", "lang"];

  #open = false;
  #entries = null;   // null = not loaded yet
  #failed = false;
  #root;
  #onDocClick = (e) => {
    if (this.#open && !e.composedPath().includes(this)) this.close();
  };
  #onKey = (e) => {
    if (e.key === "Escape" && this.#open) this.close();
  };

  constructor() {
    super();
    this.#root = this.attachShadow({ mode: "open" });
  }

  connectedCallback() {
    if (!this.isSupported && !this.hasAttribute("always-show")) {
      this.hidden = true;
      return;
    }
    document.addEventListener("click", this.#onDocClick);
    document.addEventListener("keydown", this.#onKey);
    this.#render();
  }

  disconnectedCallback() {
    document.removeEventListener("click", this.#onDocClick);
    document.removeEventListener("keydown", this.#onKey);
  }

  /** Same gate the hub app uses: the widgets UX only exists on Android. */
  get isSupported() {
    return /android/i.test(navigator.userAgent);
  }

  get open() { return this.#open; }

  get #t() {
    const lang = (this.getAttribute("lang") || document.documentElement.lang || "en")
      .slice(0, 2).toLowerCase();
    return STRINGS[lang] ?? STRINGS.en;
  }

  toggle() { this.#open ? this.close() : this.show(); }

  show() {
    this.#open = true;
    if (this.#entries === null && !this.#failed) void this.#load();
    this.#render();
  }

  close() {
    this.#open = false;
    this.#render();
  }

  /** Programmatic entries — skip fetching entirely. */
  set widgets(entries) {
    this.#entries = Array.isArray(entries) ? entries : [];
    this.#render();
  }

  async #load() {
    try {
      this.#entries = this.hasAttribute("src")
        ? await this.#fromEndpoint()
        : await this.#fromManifest();
    } catch {
      this.#failed = true;
      this.#entries = [];
    }
    if (this.#open) this.#render();
  }

  async #fromEndpoint() {
    const res = await fetch(this.getAttribute("src"), {
      headers: { Accept: "application/json" },
      credentials: "same-origin",
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const body = await res.json();
    const list = Array.isArray(body) ? body : body.widgets ?? [];
    return list.map((w) => ({
      tag: w.tag,
      name: w.name ?? w.tag,
      description: w.description ?? "",
      bindUrl: w.bindUrl ?? this.#buildLink(w),
    }));
  }

  async #fromManifest() {
    const attr = this.getAttribute("manifest-url");
    const href = attr ??
      document.querySelector('link[rel="manifest"]')?.getAttribute("href");
    if (!href) throw new Error("no manifest link");
    const manifestUrl = new URL(href, location.href).href;
    const res = await fetch(manifestUrl, { headers: { Accept: "application/json" } });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const manifest = await res.json();
    const pwa = new URL(manifestUrl).origin;
    return (manifest.widgets ?? []).map((w) => ({
      tag: w.tag,
      name: w.name ?? w.tag,
      description: w.description ?? "",
      bindUrl: this.#buildLink(w, pwa),
    }));
  }

  #buildLink(w, pwa = location.origin) {
    const params = new URLSearchParams({ pwa, tag: w.tag });
    if (w.data) params.set("data", new URL(w.data, location.href).href);
    const token = this.getAttribute("token");
    if (token) params.set("token", token);
    return `pwawidgets://bind?${params}`;
  }

  add(tag) {
    const entry = this.#entries?.find((w) => w.tag === tag) ?? this.#entries?.[0];
    if (!entry?.bindUrl) return;
    location.href = entry.bindUrl;
    this.dispatchEvent(new CustomEvent("pwa-widgets:add", {
      detail: { tag: entry.tag, bindUrl: entry.bindUrl },
      bubbles: true,
    }));
  }

  #render() {
    const t = this.#t;
    const rows = (this.#entries ?? []).map((w) => `
      <li class="row">
        <div style="min-width:0">
          <p class="name">${escapeHtml(w.name)}</p>
          ${w.description ? `<p class="desc">${escapeHtml(w.description)}</p>` : ""}
        </div>
        <button type="button" class="add" data-tag="${escapeHtml(w.tag)}">${escapeHtml(t.add)}</button>
      </li>`).join("");
    const state = this.#entries === null
      ? `<li class="state">${escapeHtml(t.loading)}</li>`
      : this.#failed
        ? `<li class="state">${escapeHtml(t.error)}</li>`
        : `<li class="state">${escapeHtml(t.empty)}</li>`;

    this.#root.innerHTML = `
      <style>${CSS}</style>
      <button type="button" class="trigger" aria-haspopup="menu"
              aria-expanded="${this.#open}" aria-label="${escapeHtml(t.trigger)}"
              title="${escapeHtml(t.trigger)}">${ICON_SVG}</button>
      ${this.#open ? `
        <button type="button" class="backdrop" aria-hidden="true" tabindex="-1"></button>
        <div class="panel" role="menu">
          <div class="head">
            <h2>${escapeHtml(t.title)}</h2>
            <button type="button" class="close" aria-label="${escapeHtml(t.close)}">×</button>
          </div>
          <ul>${rows || state}</ul>
        </div>` : ""}
    `;
    this.#root.querySelector(".trigger")?.addEventListener("click", () => this.toggle());
    this.#root.querySelector(".backdrop")?.addEventListener("click", () => this.close());
    this.#root.querySelector(".close")?.addEventListener("click", () => this.close());
    this.#root.querySelectorAll(".add").forEach((b) =>
      b.addEventListener("click", () => this.add(b.dataset.tag)));
  }
}

function escapeHtml(s) {
  return String(s).replace(/[&<>"']/g, (c) =>
    ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}

if (!customElements.get("pwa-widgets-menu")) {
  customElements.define("pwa-widgets-menu", PwaWidgetsMenu);
}

export { PwaWidgetsMenu };
