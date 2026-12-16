#!/usr/bin/env node
/**
 * pwa-widgets-mcp — MCP server exposing the PWA Widgets for Android toolchain.
 *
 * Tools:
 *   inspect_pwa       Fetch a PWA page, locate its manifest, report `widgets`.
 *   validate_widgets  Validate a `widgets` array against the JSON Schema.
 *   scaffold_widget   Generate a `widgets` manifest snippet.
 *   list_templates    Show the v0 template catalog and payload shapes.
 *   preview_data      Fetch a `data` endpoint and check the payload shape.
 *   build_bind_link   Generate the pwawidgets:// auth deep link + HTML snippet.
 */
import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { dirname, resolve } from "node:path";
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { z } from "zod";
import Ajv2020 from "ajv/dist/2020.js";
import addFormats from "ajv-formats";

const __dirname = dirname(fileURLToPath(import.meta.url));
const SCHEMA_PATH = resolve(__dirname, "../../../spec/widgets-manifest.schema.json");
const UA = "pwa-widgets-mcp/0.1 (+https://github.com/pwa-widgets)";

const TEMPLATES = {
  text: {
    description: "Single text block",
    required: ["title", "body"],
    optional: ["footer"],
  },
  list: {
    description: "Vertically scrollable collection",
    required: ["title", "items"],
    optional: [],
    itemRequired: ["title"],
    itemOptional: ["subtitle", "icon", "click"],
  },
  stat: {
    description: "Big number / KPI",
    required: ["label", "value"],
    optional: ["unit", "trend"],
  },
  image: {
    description: "Single image with caption",
    required: ["image", "alt"],
    optional: ["title"],
  },
};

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

function text(content) {
  return { content: [{ type: "text", text: typeof content === "string" ? content : JSON.stringify(content, null, 2) }] };
}

function checkPayloadShape(template, payload) {
  const spec = TEMPLATES[template];
  if (!spec) return [`unknown template "${template}"`];
  const problems = [];
  for (const key of spec.required) {
    if (payload[key] === undefined) problems.push(`missing required field "${key}"`);
  }
  if (template === "list" && Array.isArray(payload.items)) {
    payload.items.forEach((item, i) => {
      if (typeof item?.title !== "string") problems.push(`items[${i}] missing required field "title"`);
    });
  }
  if (payload.state && !["ok", "empty", "error", "unbound"].includes(payload.state)) {
    problems.push(`invalid state "${payload.state}"`);
  }
  return problems;
}

const server = new McpServer({
  name: "pwa-widgets-mcp",
  version: "0.1.0",
});

server.registerTool(
  "inspect_pwa",
  {
    title: "Inspect a PWA",
    description:
      "Fetch a PWA page, locate its web app manifest, and report the declared `widgets` member with validation results.",
    inputSchema: {
      url: z.string().url().describe("PWA page URL, e.g. https://app.example.com/"),
    },
  },
  async ({ url }) => {
    const page = await fetch(url, { headers: { "User-Agent": UA } });
    if (!page.ok) return text(`Failed to fetch page: HTTP ${page.status}`);
    const html = await page.text();
    const match = html.match(/<link[^>]+rel=["'][^"']*manifest[^"']*["'][^>]*>/i);
    if (!match) return text("No <link rel=\"manifest\"> found on the page.");
    const href = match[0].match(/href=["']([^"']+)["']/i)?.[1];
    if (!href) return text("Manifest <link> found but has no href.");
    // Resolve against the final URL after redirects (page.url), not the
    // original — dir→dir/ redirects otherwise break relative hrefs.
    const manifestUrl = new URL(href, page.url).href;
    const { status, json } = await fetchJson(manifestUrl);
    if (!json) return text(`Manifest fetch failed or invalid JSON (HTTP ${status}) at ${manifestUrl}`);
    const widgets = json.widgets ?? [];
    const validate = await loadValidator();
    const valid = validate(widgets);
    return text({
      manifest_url: manifestUrl,
      app_name: json.name ?? null,
      start_url: json.start_url ?? null,
      widgets_found: widgets.length,
      widgets,
      schema_valid: valid,
      schema_errors: validate.errors ?? [],
    });
  },
);

server.registerTool(
  "validate_widgets",
  {
    title: "Validate widgets member",
    description: "Validate a `widgets` array against spec/widgets-manifest.schema.json.",
    inputSchema: {
      widgets: z.array(z.record(z.any())).describe("The widgets array to validate"),
    },
  },
  async ({ widgets }) => {
    const validate = await loadValidator();
    const valid = validate(widgets);
    return text({ valid, errors: valid ? [] : (validate.errors ?? []) });
  },
);

server.registerTool(
  "scaffold_widget",
  {
    title: "Scaffold widget definition",
    description: "Generate a ready-to-paste `widgets` manifest snippet for a PWA.",
    inputSchema: {
      name: z.string().describe("Widget title"),
      description: z.string().describe("Widget description"),
      tag: z.string().regex(/^[a-zA-Z0-9_-]+$/).describe("Stable widget identifier"),
      template: z.enum(["text", "list", "stat", "image"]),
      data: z.string().url().describe("HTTPS URL returning the widget payload"),
      update: z.number().int().min(60).optional().describe("Refresh period in seconds"),
      auth: z.boolean().optional().describe("Whether the endpoint needs a bound token"),
      click: z.string().url().optional().describe("URL opened on tap"),
    },
  },
  async (input) => {
    const { name, description, tag, template, data, update, auth, click } = input;
    const widget = { name, description, tag, template, data };
    if (update !== undefined) widget.update = update;
    if (auth !== undefined) widget.auth = auth;
    if (click !== undefined) widget.click = click;
    return text({
      manifest_snippet: { widgets: [widget] },
      payload_shape: TEMPLATES[template],
      note: "The `data` endpoint must return JSON matching this payload shape.",
    });
  },
);

server.registerTool(
  "list_templates",
  {
    title: "List widget templates",
    description: "Show the v0 template catalog (text, list, stat, image) with required and optional payload fields.",
    inputSchema: {},
  },
  async () => text(TEMPLATES),
);

server.registerTool(
  "preview_data",
  {
    title: "Preview a data endpoint",
    description:
      "Fetch a widget `data` endpoint, report the HTTP result, and check the payload shape against its declared template.",
    inputSchema: {
      url: z.string().url().describe("The widget data endpoint URL"),
      template: z.enum(["text", "list", "stat", "image"]).optional().describe("Expected template"),
      token: z.string().optional().describe("Bearer token for auth:true widgets"),
    },
  },
  async ({ url, template, token }) => {
    if (!url.startsWith("https://")) return text("Refused: data endpoints must be HTTPS.");
    const { status, contentType, json } = await fetchJson(url, { token });
    if (json === null) return text(`HTTP ${status}, content-type ${contentType}: body is not valid JSON.`);
    const effective = json.template ?? template;
    const problems = effective ? checkPayloadShape(effective, json) : ["no template declared in payload or argument"];
    return text({ status, contentType, template: effective ?? null, problems, payload: json });
  },
);

server.registerTool(
  "build_bind_link",
  {
    title: "Build bind link",
    description:
      "Generate the pwawidgets:// deep link (and matching HTML) that hands a widget-scoped token to the hub app for auth:true widgets.",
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
    return text({
      deep_link: link,
      html: `<a href="${link}">Connect widget</a>`,
      note: "Render this link only for logged-in users. The token must be widget-scoped and revocable.",
    });
  },
);

await server.connect(new StdioServerTransport());
