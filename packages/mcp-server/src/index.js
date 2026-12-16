#!/usr/bin/env node
/**
 * pwa-widgets-mcp — MCP server for the PWA Widgets for Android project.
 *
 * Mental model for agents and humans:
 *   A PWA declares a `widgets` member in its Web App Manifest. Each widget
 *   points at an HTTPS `data` endpoint that returns a JSON payload describing
 *   what to render (title, items, stat, image, theme colors, actions…).
 *   A hub app on Android reads the manifest, fetches the payload on a timer,
 *   and paints a native home-screen widget.
 *
 * Typical agent flow:
 *   1. inspect_pwa        → does the PWA already declare widgets?
 *   2. widget_contract    → the full payload reference (design surface)
 *   3. scaffold_widget    → manifest snippet + example payload to paste
 *   4. preview_data       → verify the endpoint serves a valid payload
 *   5. build_bind_link    → only for auth:true widgets (token handshake)
 *
 * Level 2 (own branded app, the Arbora model):
 *   scaffold_shell        → run scripts/new-shell in a repo checkout (or get
 *                           the exact command) — branded app + per-tag
 *                           receivers, picker labels and bind pin-map wired.
 *
 * Every tool answers in the same envelope:
 *   { ok, summary, data?, problems[], next[] }
 *   - ok       : whether the *operation* succeeded (HTTP/network/parse)
 *   - summary  : one or two human-readable sentences
 *   - data     : the machine-readable result
 *   - problems : [{path?, message, fix?}] — each with a remediation hint
 *   - next     : suggested follow-up actions or tool calls
 */
import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { dirname, resolve } from "node:path";
import { existsSync } from "node:fs";
import { execFile } from "node:child_process";
import { promisify } from "node:util";
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { z } from "zod";
import Ajv2020 from "ajv/dist/2020.js";
import addFormats from "ajv-formats";

const __dirname = dirname(fileURLToPath(import.meta.url));
const REPO_ROOT = resolve(__dirname, "../../..");
const SCHEMA_PATH = resolve(REPO_ROOT, "spec/widgets-manifest.schema.json");
const NEW_SHELL = resolve(REPO_ROOT, "scripts/new-shell");
const UA = "pwa-widgets-mcp/0.3 (+https://github.com/Carti404/pwa-widgets)";
const STATES = ["ok", "empty", "error", "unbound"];
const HEX_COLOR = /^#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/;

const TEMPLATES = {
  text: {
    description:
      "Status card: accent-colored bar at the left edge + title, body, footer. Best for alerts and one-line statuses.",
    required: ["title", "body"],
    optional: ["footer", "progress"],
    example: {
      template: "text",
      title: "Service status",
      body: "All lines running normally",
      footer: "checked 2 min ago",
      accent: "#34A853",
      progress: 1.0,
      actions: [{ label: "Status page", url: "https://status.example.com" }],
    },
  },
  list: {
    description:
      "Transit board: accent title + divider, then rows of icon/dot + title + subtitle + right-aligned value. Renders the first 5 rows in v0.",
    required: ["items"],
    optional: ["title", "footer"],
    itemRequired: ["title"],
    itemOptional: ["subtitle", "icon", "value", "click"],
    example: {
      template: "list",
      title: "Next trains",
      accent: "#1A73E8",
      items: [
        {
          title: "08:12 → Central",
          subtitle: "Platform 4 · on time",
          value: "5 min",
          icon: "https://example.com/i/dot-green.png",
          click: "https://example.com/departures/0812",
        },
      ],
    },
  },
  stat: {
    description:
      "Big number: label on top, huge accent value with trend arrow, optional progress bar and footer. KPIs, counters, gauges.",
    required: ["value"],
    optional: ["label", "unit", "trend", "progress", "footer"],
    example: {
      template: "stat",
      label: "Steps today",
      value: "8,432",
      unit: "steps",
      accent: "#F29900",
      trend: { direction: "up", text: "+6%" },
      progress: 0.84,
      footer: "Goal 10,000",
    },
  },
  image: {
    description:
      "Hero bitmap: the host fetches `image` (HTTPS, any common format) and paints it cropped with a title/alt caption. Cameras, maps, thumbnails.",
    required: ["image", "alt"],
    optional: ["title", "footer"],
    example: {
      template: "image",
      title: "Front door",
      image: "https://api.example.com/cam/front.jpg",
      alt: "Camera snapshot",
      accent: "#9334E6",
    },
  },
};

const SHARED_FIELDS = {
  template: "Optional per-response override of the manifest template",
  title: "Widget header text",
  accent: "#RRGGBB theme color — titles, dividers, dots, stat value, buttons",
  background: "#RRGGBB card background (default: day/night surface)",
  text_color: "#RRGGBB primary text color; muted text derives at 65% alpha",
  progress: "0.0–1.0 → native progress bar (text/stat)",
  actions: "Up to 2 buttons: {label, url} opens a link, {label, action:'refresh'} refetches",
  state: '"ok" | "empty" | "error" | "unbound" (unbound → host shows re-bind UI)',
  updated_at: "ISO 8601 informational timestamp",
  expires: "ISO 8601 — hosts avoid refetching before this",
};

const PLATFORM_LIMITS = [
  "Refresh interval is clamped to ~15 minutes (Android WorkManager floor).",
  "list renders its first 5 items in v0 (no scrolling yet).",
  "RemoteViews is fixed-layout: no arbitrary HTML/CSS, custom fonts, or animations.",
  "All bitmaps are downscaled to ≤512 px and must be HTTPS.",
  "Keep payloads ≤ 64 KB and endpoints < ~10 s.",
];

const ajv = new Ajv2020({ allErrors: true, strict: false });
addFormats(ajv);

let validatorPromise = null;
function loadValidator() {
  validatorPromise ??= readFile(SCHEMA_PATH, "utf8")
    .then((raw) => ajv.compile(JSON.parse(raw)));
  return validatorPromise;
}

async function fetchJson(url, { token } = {}) {
  const headers = { Accept: "application/json", "User-Agent": UA };
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(url, { headers, redirect: "follow" });
  const body = await res.text();
  let json = null;
  try {
    json = JSON.parse(body);
  } catch {
    /* reported below */
  }
  return { status: res.status, contentType: res.headers.get("content-type"), json, body };
}

/** Uniform answer envelope: humans read `summary`, agents read `data`/`problems`. */
function reply({ ok = true, summary, data, problems = [], next = [] }) {
  const out = { ok, summary, problems, next };
  if (data !== undefined) out.data = data;
  return { content: [{ type: "text", text: JSON.stringify(out, null, 2) }] };
}

const prob = (message, fix, path) => ({ ...(path && { path }), message, fix });

function checkPayloadShape(template, payload) {
  const problems = [];
  const spec = TEMPLATES[template];
  if (!spec) {
    problems.push(prob(
      `unknown template "${template}"`,
      `use one of: ${Object.keys(TEMPLATES).join(", ")}`,
      "template",
    ));
    return problems;
  }
  for (const key of spec.required) {
    if (payload[key] === undefined) {
      problems.push(prob(
        `missing required field "${key}" for template "${template}"`,
        `add "${key}" — see widget_contract for the ${template} shape`,
        key,
      ));
    }
  }
  if (template === "list" && Array.isArray(payload.items)) {
    payload.items.forEach((item, i) => {
      if (typeof item?.title !== "string") {
        problems.push(prob(
          `items[${i}] is missing required "title"`,
          `every row needs at least { "title": "…" }`,
          `items[${i}]`,
        ));
      }
      if (item?.icon !== undefined && !String(item.icon).startsWith("https://")) {
        problems.push(prob(
          `items[${i}].icon must be an HTTPS URL`,
          "host the icon over HTTPS (any common image format)",
          `items[${i}].icon`,
        ));
      }
    });
    if (payload.items.length > 5) {
      problems.push(prob(
        `items has ${payload.items.length} entries; the hub renders the first 5`,
        "trim to ≤5 or accept truncation in v0",
        "items",
      ));
    }
  }
  for (const colorField of ["accent", "background", "text_color"]) {
    if (payload[colorField] !== undefined && !HEX_COLOR.test(payload[colorField])) {
      problems.push(prob(
        `"${colorField}" must be a hex color like #RRGGBB`,
        `e.g. "accent": "#1A73E8"`,
        colorField,
      ));
    }
  }
  if (payload.progress !== undefined) {
    const p = Number(payload.progress);
    if (!Number.isFinite(p) || p < 0 || p > 1) {
      problems.push(prob(
        `"progress" must be a number between 0.0 and 1.0`,
        'e.g. "progress": 0.84 renders an 84% bar',
        "progress",
      ));
    }
  }
  if (payload.trend !== undefined) {
    const dir = payload.trend?.direction;
    if (dir !== undefined && !["up", "down", "flat"].includes(dir)) {
      problems.push(prob(
        `trend.direction "${dir}" is not "up"|"down"|"flat"`,
        'e.g. "trend": { "direction": "up", "text": "+6%" }',
        "trend.direction",
      ));
    }
  }
  if (payload.actions !== undefined) {
    if (!Array.isArray(payload.actions)) {
      problems.push(prob('"actions" must be an array', '[{ "label": "Open", "url": "https://…" }]', "actions"));
    } else {
      if (payload.actions.length > 2) {
        problems.push(prob(
          `"actions" supports at most 2 buttons; got ${payload.actions.length}`,
          "keep the two most important",
          "actions",
        ));
      }
      payload.actions.forEach((a, i) => {
        if (typeof a?.label !== "string") {
          problems.push(prob(`actions[${i}] missing "label"`, '{ "label": "Open", "url": "https://…" }', `actions[${i}]`));
        } else if (a.url === undefined && a.action !== "refresh") {
          problems.push(prob(
            `actions[${i}] needs "url" (https) or "action": "refresh"`,
            '{ "label": "Refresh", "action": "refresh" }',
            `actions[${i}]`,
          ));
        } else if (a.url !== undefined && !String(a.url).startsWith("https://")) {
          problems.push(prob(`actions[${i}].url must be HTTPS`, "use an https:// link", `actions[${i}].url`));
        }
      });
    }
  }
  if (payload.image !== undefined && !String(payload.image).startsWith("https://")) {
    problems.push(prob('"image" must be an HTTPS URL', "host bitmaps over HTTPS", "image"));
  }
  if (payload.state && !STATES.includes(payload.state)) {
    problems.push(prob(
      `invalid state "${payload.state}"`,
      `one of: ${STATES.join(", ")}`,
      "state",
    ));
  }
  return problems;
}

const server = new McpServer({ name: "pwa-widgets-mcp", version: "0.3.0" });

server.registerTool(
  "inspect_pwa",
  {
    title: "Inspect a PWA's declared widgets",
    description:
      "Step 1 of any audit: fetch a PWA page, locate its web app manifest via " +
      "<link rel=\"manifest\">, and report the `widgets` member with schema " +
      "validation. Returns manifest_url, app_name, widgets found, and any " +
      "schema problems with fixes.",
    inputSchema: {
      url: z.string().url().describe("PWA page URL, e.g. https://app.example.com/"),
    },
  },
  async ({ url }) => {
    const page = await fetch(url, { headers: { "User-Agent": UA } });
    if (!page.ok) {
      return reply({
        ok: false,
        summary: `Page fetch failed: HTTP ${page.status}`,
        problems: [prob(`GET ${url} → HTTP ${page.status}`, "check the URL is reachable and returns HTML")],
      });
    }
    const html = await page.text();
    const match = html.match(/<link[^>]+rel=["'][^"']*manifest[^"']*["'][^>]*>/i);
    if (!match) {
      return reply({
        ok: false,
        summary: "This page declares no web app manifest.",
        problems: [prob(
          "No <link rel=\"manifest\"> in the page",
          "add <link rel=\"manifest\" href=\"/manifest.json\"> — widgets are declared inside the manifest",
        )],
      });
    }
    const href = match[0].match(/href=["']([^"']+)["']/i)?.[1];
    if (!href) {
      return reply({
        ok: false,
        summary: "Manifest <link> found but has no href.",
        problems: [prob("href missing on manifest <link>", "set href to the manifest URL")],
      });
    }
    // Resolve against the final URL after redirects (page.url), not the
    // original — dir→dir/ redirects otherwise break relative hrefs.
    const manifestUrl = new URL(href, page.url).href;
    const { status, json } = await fetchJson(manifestUrl);
    if (!json) {
      return reply({
        ok: false,
        summary: `Manifest at ${manifestUrl} is not valid JSON (HTTP ${status}).`,
        problems: [prob("manifest fetch/parse failed", "serve a valid Web App Manifest JSON over HTTPS", manifestUrl)],
      });
    }
    const widgets = json.widgets ?? [];
    const validate = await loadValidator();
    const valid = validate(widgets);
    const problems = (validate.errors ?? []).map((e) => prob(
      `widgets${e.instancePath} ${e.message}`,
      "compare against the widget definition in widget_contract / schema",
    ));
    return reply({
      summary: widgets.length === 0
        ? `"${json.name ?? url}" declares no widgets — ready to add some.`
        : `"${json.name ?? url}" declares ${widgets.length} widget(s)${valid ? "" : " — schema problems found"}.`,
      data: {
        manifest_url: manifestUrl,
        app_name: json.name ?? null,
        start_url: json.start_url ?? null,
        widgets,
        schema_valid: valid,
      },
      problems,
      next: widgets.length === 0
        ? ["scaffold_widget — generate the first widget entry", "widget_contract — learn the payload shape your endpoint must serve"]
        : ["preview_data — check each widget's data endpoint serves a valid payload"],
    });
  },
);

server.registerTool(
  "widget_contract",
  {
    title: "The widget payload contract",
    description:
      "The single reference for what a `data` endpoint may return: shared " +
      "fields, per-template required/optional fields, theming (accent, " +
      "background, text_color), progress bars, trends, action buttons, item " +
      "icons/values, and platform limits. Call this before designing a payload.",
    inputSchema: {},
  },
  async () => reply({
    summary: "Full payload contract: shared fields, 4 templates with examples, platform limits.",
    data: {
      shared_fields: SHARED_FIELDS,
      templates: TEMPLATES,
      platform_limits: PLATFORM_LIMITS,
      states: {
        ok: "render normally",
        empty: 'host shows "Nothing to show"',
        error: "host shows the error inside the widget",
        unbound: "token invalid → host shows re-bind UI (401 works too)",
      },
    },
    next: ["scaffold_widget — generate a manifest entry + example payload", "validate_payload — check a payload you're writing"],
  }),
);

server.registerTool(
  "validate_widgets",
  {
    title: "Validate a manifest `widgets` member",
    description:
      "Validate a `widgets` array (as it appears inside manifest.json) against " +
      "the project's JSON Schema. Every error comes back with a fix hint.",
    inputSchema: {
      widgets: z.array(z.record(z.any())).describe("The widgets array to validate"),
    },
  },
  async ({ widgets }) => {
    const validate = await loadValidator();
    const valid = validate(widgets);
    const problems = (validate.errors ?? []).map((e) => prob(
      `widgets${e.instancePath || ""} ${e.message}`,
      "required fields: name, description, tag, template, data — see scaffold_widget for a valid shape",
    ));
    return reply({
      summary: valid
        ? `All ${widgets.length} widget definition(s) are schema-valid.`
        : `${problems.length} schema problem(s) found.`,
      data: { valid, widget_count: widgets.length },
      problems,
      next: valid ? ["preview_data — validate the data endpoint each widget points to"] : [],
    });
  },
);

server.registerTool(
  "validate_payload",
  {
    title: "Validate a payload object",
    description:
      "Check an inline `data` endpoint payload (the JSON your endpoint returns) " +
      "against its template's required fields plus all shared-field rules: hex " +
      "colors, 0–1 progress, ≤2 actions, HTTPS bitmaps, item titles. Each " +
      "problem includes a fix hint. Use this while authoring — no deploy needed.",
    inputSchema: {
      template: z.enum(["text", "list", "stat", "image"]).optional()
        .describe("Expected template; the payload's own `template` field wins if present"),
      payload: z.record(z.any()).describe("The payload JSON object to check"),
    },
  },
  async ({ template, payload }) => {
    const effective = payload.template ?? template;
    if (!effective) {
      return reply({
        summary: "No template known for this payload.",
        problems: [prob(
          "template is missing",
          'add "template" to the payload or pass the template argument',
          "template",
        )],
      });
    }
    const problems = checkPayloadShape(effective, payload);
    return reply({
      summary: problems.length === 0
        ? `Payload is a valid "${effective}" response.`
        : `${problems.length} problem(s) in this "${effective}" payload.`,
      data: { valid: problems.length === 0, template: effective },
      problems,
      next: problems.length === 0 ? ["deploy it to your data endpoint, then preview_data"] : [],
    });
  },
);

server.registerTool(
  "scaffold_widget",
  {
    title: "Scaffold a widget definition",
    description:
      "Generate a ready-to-paste manifest `widgets` entry PLUS a complete " +
      "example payload for the chosen template (with theming fields) — " +
      "everything needed to make the widget appear and render.",
    inputSchema: {
      name: z.string().describe("Widget title shown in the picker"),
      description: z.string().describe("Widget description"),
      tag: z.string().regex(/^[a-zA-Z0-9_-]+$/).describe("Stable identifier used in bind links"),
      template: z.enum(["text", "list", "stat", "image"]).describe("Named host template"),
      data: z.string().url().describe("HTTPS URL returning the widget payload"),
      update: z.number().int().min(60).optional()
        .describe("Requested refresh period in seconds (Android clamps to ≥900)"),
      auth: z.boolean().optional().describe("Whether the endpoint needs a bound token"),
      click: z.string().url().optional().describe("URL opened on tap; defaults to start_url"),
    },
  },
  async (input) => {
    const { name, description, tag, template, data, update, auth, click } = input;
    const widget = { name, description, tag, template, data };
    if (update !== undefined) widget.update = update;
    if (auth !== undefined) widget.auth = auth;
    if (click !== undefined) widget.click = click;
    const validate = await loadValidator();
    const valid = validate([widget]);
    return reply({
      summary: `Manifest entry for "${name}" is ready — serve the example payload shape at your data endpoint.`,
      data: {
        manifest_snippet: { widgets: [widget] },
        example_payload: TEMPLATES[template].example,
        schema_valid: valid,
      },
      problems: valid ? [] : (validate.errors ?? []).map((e) => prob(e.message ?? "schema error")),
      next: [
        "paste manifest_snippet into your web app manifest",
        "make the data endpoint return the example_payload shape",
        "validate_payload — check the payload once written",
        auth ? "build_bind_link — generate the token handoff link for auth:true" : "preview_data — verify the live endpoint",
      ],
    });
  },
);

server.registerTool(
  "list_templates",
  {
    title: "List widget templates",
    description:
      "Show the template catalog (text, list, stat, image) with required " +
      "fields, optional fields and a worked example each — pick the right " +
      "recipe for your data.",
    inputSchema: {},
  },
  async () => reply({
    summary: "4 templates: text (status card), list (rows), stat (big number), image (hero bitmap).",
    data: { templates: TEMPLATES, shared_fields: SHARED_FIELDS },
    next: ["widget_contract — full field reference + platform limits", "scaffold_widget — generate code for a chosen template"],
  }),
);

server.registerTool(
  "preview_data",
  {
    title: "Preview a widget data endpoint",
    description:
      "Fetch a live widget `data` endpoint and verify the payload: HTTP " +
      "status, JSON validity, template fit, hex colors, progress range, " +
      "actions shape, HTTPS bitmaps. Every problem comes with a fix hint.",
    inputSchema: {
      url: z.string().url().describe("The widget data endpoint URL"),
      template: z.enum(["text", "list", "stat", "image"]).optional()
        .describe("Expected template; the payload's own `template` field wins"),
      token: z.string().optional().describe("Bearer token for auth:true widgets"),
    },
  },
  async ({ url, template, token }) => {
    if (!url.startsWith("https://")) {
      return reply({
        ok: false,
        summary: "Refused: data endpoints must be HTTPS.",
        problems: [prob("non-HTTPS URL", "serve the endpoint over https://", "url")],
      });
    }
    const { status, contentType, json } = await fetchJson(url, { token });
    if (json === null) {
      return reply({
        ok: false,
        summary: `HTTP ${status} — the response is not valid JSON.`,
        data: { status, contentType },
        problems: [prob(
          "response body is not JSON",
          "return the widget payload JSON with Content-Type application/json",
        )],
        next: ["widget_contract — see the expected payload shape"],
      });
    }
    const effective = json.template ?? template;
    const problems = effective
      ? checkPayloadShape(effective, json)
      : [prob("no template declared in payload or argument", 'add "template" to the payload', "template")];
    return reply({
      summary: problems.length === 0
        ? `HTTP ${status} — valid "${effective}" payload.`
        : `HTTP ${status} — ${problems.length} problem(s) in this payload.`,
      data: { status, contentType, template: effective ?? null, payload: json },
      problems,
      next: problems.length ? ["fix the endpoint and re-run preview_data"] : ["the widget is ready to bind in the hub app"],
    });
  },
);

server.registerTool(
  "build_bind_link",
  {
    title: "Build an auth bind link",
    description:
      "Generate the pwawidgets://bind deep link (and matching HTML) that hands " +
      "a widget-scoped token to the hub app. Only needed for auth:true " +
      "widgets — public widgets need no link.",
    inputSchema: {
      pwa: z.string().url().describe("PWA origin, e.g. https://app.example.com"),
      tag: z.string().describe("Widget tag"),
      data: z.string().url().describe("Widget data endpoint"),
      token: z.string().describe("Widget-scoped token issued by your backend"),
    },
  },
  async ({ pwa, tag, data, token }) => {
    const params = new URLSearchParams({ pwa: new URL(pwa).origin, tag, data, token });
    const link = `pwawidgets://bind?${params}`;
    return reply({
      summary: `Bind link ready — render it to logged-in users; tapping it hands the token to the hub.`,
      data: {
        deep_link: link,
        html: `<a href="${link}">Connect widget</a>`,
      },
      problems: [
        prob(
          "this link embeds the token in cleartext",
          "issue short-lived, widget-scoped, revocable tokens and show the link only to logged-in users",
        ),
      ],
      next: ["preview_data with the token — verify the endpoint accepts it"],
    });
  },
);

const execFileP = promisify(execFile);

server.registerTool(
  "scaffold_shell",
  {
    title: "Scaffold a branded shell app (level 2)",
    description:
      "Level-2 path: your own branded Android app that opens your panel in a " +
      "Custom Tab and ships the widget engine built-in (the Arbora model). " +
      "Runs scripts/new-shell when this server is started inside a checkout " +
      "of the pwa-widgets repo — the new Gradle module lands under " +
      "android/<module>, registered in settings.gradle.kts, with per-tag " +
      "widget receivers, picker labels and the bind pin-map already wired. " +
      "If no checkout is detected, returns the exact command and steps to " +
      "run instead. Pass widgets=[{tag,label}] so the launcher picker lists " +
      "each widget by name and pwawidgets://bind?tag=… pins the right provider.",
    inputSchema: {
      application_id: z.string().regex(/^[a-zA-Z][\w.]*$/)
        .describe("Unique package id, e.g. com.acme.store"),
      panel_url: z.string().url()
        .describe("HTTPS URL the app opens, e.g. https://panel.acme.com"),
      app_name: z.string().describe("Launcher name, e.g. \"Acme Store\""),
      widgets: z.array(z.object({
        tag: z.string().regex(/^[a-zA-Z][\w-]*$/)
          .describe("Widget tag declared in your PWA manifest"),
        label: z.string().describe("Name shown in the launcher widget picker"),
      })).optional()
        .describe("Named widgets → one picker entry + receiver each"),
      dry_run: z.boolean().optional()
        .describe("Only return the command and steps; do not modify the repo"),
    },
  },
  async ({ application_id, panel_url, app_name, widgets, dry_run }) => {
    const tagsArg = (widgets ?? [])
      .map((w) => `${w.tag}:${w.label}`)
      .join(",");
    const cmd = ["python3", NEW_SHELL, application_id, panel_url, app_name]
      .concat(tagsArg ? ["--tags", tagsArg] : []);
    const printable = `./scripts/new-shell ${application_id} ${panel_url} ` +
      `"${app_name}"${tagsArg ? ` --tags '${tagsArg}'` : ""}`;
    const steps = [
      `run: ${printable}  (from the repo root)`,
      "replace res/mipmap-* icons in the new module (generic placeholder until publish)",
      `build: cd android && gradle :${application_id.split(".").pop().toLowerCase()}:assembleDebug`,
      "sign a release build + upload to Play Console",
      `publish android/assetlinks.<module>.json (generated, with your SHA-256 cert fingerprint) ` +
        `at ${panel_url.replace(/\/$/, "")}/.well-known/assetlinks.json for fullscreen TWA`,
      "for auth:true widgets, surface a pwawidgets://bind?tag=…&token=… link inside your panel",
    ];
    if (dry_run || !existsSync(NEW_SHELL)) {
      return reply({
        summary: existsSync(NEW_SHELL)
          ? "Dry run — nothing was generated."
          : "No repo checkout found next to this server — run the command yourself.",
        data: { command: printable, would_execute: existsSync(NEW_SHELL) && !dry_run },
        next: steps,
      });
    }
    try {
      const { stdout } = await execFileP(cmd[0], cmd.slice(1), { cwd: REPO_ROOT });
      return reply({
        summary: `Shell module generated under android/${application_id.split(".").pop().toLowerCase()}/ and registered in settings.gradle.kts.`,
        data: { command: printable, script_output: stdout.trim() },
        next: steps.slice(1),
      });
    } catch (e) {
      return reply({
        ok: false,
        summary: `new-shell failed: ${e.stderr?.trim() || e.message}`,
        problems: [prob(
          "script exited non-zero",
          "check the applicationId is unique (android/<module> must not exist) and panel_url is https",
        )],
      });
    }
  },
);

await server.connect(new StdioServerTransport());
