/**
 * Smoke test for <pwa-widgets-menu>: stub the few DOM globals the module
 * touches, import it, and verify:
 *   1. the custom element registers and renders on Android UAs
 *   2. manifest mode builds a correct pwawidgets://bind deep link
 *   3. src mode uses server-provided bindUrl values verbatim
 *   4. non-Android UAs hide the element
 */
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, resolve } from "node:path";

const __dirname = dirname(fileURLToPath(import.meta.url));
const SRC = resolve(__dirname, "../src/pwa-widgets-menu.js");

// --- minimal DOM stubs ------------------------------------------------------
const defined = [];
globalThis.customElements = {
  get: (name) => (defined.includes(name) ? {} : undefined),
  define: (name) => defined.push(name),
};

class FakeShadow {
  innerHTML = "";
  querySelector() { return null; }
  querySelectorAll() { return []; }
}

globalThis.HTMLElement = class {
  _attrs = {};
  attachShadow() { this.shadow = new FakeShadow(); return this.shadow; }
  hasAttribute(n) { return n in this._attrs; }
  getAttribute(n) { return this._attrs[n] ?? null; }
  setAttribute(n, v) { this._attrs[n] = String(v); }
  addEventListener() {}
  dispatchEvent(e) { this._lastEvent = e; return true; }
};

const listeners = {};
globalThis.document = {
  documentElement: { lang: "es" },
  addEventListener: (t, f) => { listeners[t] = f; },
  removeEventListener: (t) => delete listeners[t],
  querySelector: () => ({ getAttribute: () => "/manifest.webmanifest" }),
};

Object.defineProperty(globalThis, "navigator", {
  value: { userAgent: "Mozilla/5.0 (Linux; Android 14; Pixel 8)" },
  configurable: true,
});
Object.defineProperty(globalThis, "location", {
  value: { href: "https://panel.acme.com/app", origin: "https://panel.acme.com" },
  configurable: true,
});

const MANIFEST = {
  widgets: [
    { tag: "sales", name: "Ventas", template: "stat", data: "/api/widgets/sales", auth: false },
    { tag: "catalog", name: "Catálogo", template: "list", data: "/api/widgets/catalog", auth: true },
  ],
};
let fetchImpl = async () => ({ ok: true, json: async () => MANIFEST });
globalThis.fetch = (...a) => fetchImpl(...a);

// --- tests ------------------------------------------------------------------
const { PwaWidgetsMenu } = await import(SRC);
const assert = (cond, msg) => { if (!cond) throw new Error(msg); };

assert(defined.includes("pwa-widgets-menu"), "custom element not registered");

// 1. renders on Android
const el = new PwaWidgetsMenu();
el.connectedCallback();
assert(el.shadow.innerHTML.includes("trigger"), "trigger button not rendered");
assert(!el.hidden, "element hidden on Android");

// 2. manifest mode → deep link
el.show();
assert(el.open === true, "show() did not open");
await new Promise((r) => setTimeout(r, 0)); // let #load settle
assert(el.shadow.innerHTML.includes("Ventas"), "manifest widget name not listed");
assert(el.shadow.innerHTML.includes("Catálogo"), "second widget name not listed");
el.add("sales");
assert(
  location.href ===
    "pwawidgets://bind?pwa=https%3A%2F%2Fpanel.acme.com&tag=sales&data=" +
    "https%3A%2F%2Fpanel.acme.com%2Fapi%2Fwidgets%2Fsales",
  `unexpected bind link: ${location.href}`,
);
assert(el._lastEvent?.type === "pwa-widgets:add", "add event not dispatched");

// 3. src mode → server bindUrl wins
const el2 = new PwaWidgetsMenu();
el2.setAttribute("src", "/api/widgets/bind-links");
fetchImpl = async (url) => {
  assert(url === "/api/widgets/bind-links", "src not fetched");
  return {
    ok: true,
    json: async () => ({
      widgets: [{ tag: "catalog", name: "Catálogo", bindUrl: "pwawidgets://bind?token=T9" }],
    }),
  };
};
el2.connectedCallback();
el2.show();
await new Promise((r) => setTimeout(r, 0));
location.href = "https://panel.acme.com/app";
el2.add("catalog");
assert(location.href === "pwawidgets://bind?token=T9", "server bindUrl not used");

// 4. non-Android → hidden
Object.defineProperty(globalThis, "navigator", {
  value: { userAgent: "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_0)" },
  configurable: true,
});
const el3 = new PwaWidgetsMenu();
el3.connectedCallback();
assert(el3.hidden === true, "element visible on desktop UA");

console.log("smoke ok — element registers, gates by UA, builds + uses bind links");
process.exit(0);
