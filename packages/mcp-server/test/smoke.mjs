/**
 * Smoke test: spawn the server over stdio, run initialize → tools/list →
 * tools/call on validate_widgets / widget_contract / validate_payload.
 * Asserts the tool catalog and the { ok, summary, data, problems, next }
 * envelope on every answer.
 */
import { spawn } from "node:child_process";
import { fileURLToPath } from "node:url";
import { dirname, resolve } from "node:path";

const __dirname = dirname(fileURLToPath(import.meta.url));
const serverPath = resolve(__dirname, "../src/index.js");

const child = spawn(process.execPath, [serverPath], { stdio: ["pipe", "pipe", "inherit"] });

let buffer = "";
const pending = new Map();
let nextId = 1;

child.stdout.on("data", (chunk) => {
  buffer += chunk;
  let idx;
  while ((idx = buffer.indexOf("\n")) >= 0) {
    const line = buffer.slice(0, idx).trim();
    buffer = buffer.slice(idx + 1);
    if (!line) continue;
    const msg = JSON.parse(line);
    if (msg.id && pending.has(msg.id)) {
      pending.get(msg.id)(msg);
      pending.delete(msg.id);
    }
  }
});

function send(method, params = {}) {
  const id = nextId++;
  child.stdin.write(JSON.stringify({ jsonrpc: "2.0", id, method, params }) + "\n");
  return new Promise((resolveP, reject) => {
    pending.set(id, resolveP);
    setTimeout(() => reject(new Error(`timeout waiting for ${method}`)), 10000);
  });
}

function notify(method, params = {}) {
  child.stdin.write(JSON.stringify({ jsonrpc: "2.0", method, params }) + "\n");
}

async function callTool(name, args = {}) {
  const res = await send("tools/call", { name, arguments: args });
  const out = JSON.parse(res.result.content[0].text);
  for (const key of ["ok", "summary", "problems", "next"]) {
    if (!(key in out)) throw new Error(`${name}: envelope missing "${key}"`);
  }
  return out;
}

const init = await send("initialize", {
  protocolVersion: "2024-11-05",
  capabilities: {},
  clientInfo: { name: "smoke-test", version: "0.2.0" },
});
notify("notifications/initialized");

const tools = await send("tools/list");
const names = tools.result.tools.map((t) => t.name).sort();
const expected = [
  "build_bind_link", "inspect_pwa", "list_templates", "preview_data",
  "scaffold_shell", "scaffold_widget", "validate_payload", "validate_widgets",
  "widget_contract",
];
for (const name of expected) {
  if (!names.includes(name)) throw new Error(`missing tool: ${name}`);
}

const good = await callTool("validate_widgets", {
  widgets: [{
    name: "Today", description: "Day summary", tag: "today",
    template: "list", data: "https://api.example.com/today.json",
  }],
});
if (!good.data?.valid) throw new Error("expected valid widget definition");

const bad = await callTool("validate_widgets", {
  widgets: [{ name: "Broken", template: "list" }],
});
if (bad.data?.valid !== false || bad.problems.length === 0) {
  throw new Error("expected invalid widget to fail with problems");
}

const contract = await callTool("widget_contract");
if (!contract.data?.templates?.stat) throw new Error("contract missing templates");

const badPayload = await callTool("validate_payload", {
  template: "stat",
  payload: { label: "x", accent: "blue", progress: 7, actions: [{ label: "A" }] },
});
if (badPayload.data?.valid !== false || badPayload.problems.length < 3) {
  throw new Error(`expected ≥3 problems, got ${badPayload.problems.length}`);
}

const goodPayload = await callTool("validate_payload", {
  template: "stat",
  payload: { value: "42", accent: "#34A853", progress: 0.5 },
});
if (!goodPayload.data?.valid) throw new Error("expected valid payload");

console.log(`smoke ok — server "${init.result.serverInfo.name}" exposes ${names.length} tools, envelope + validation work`);
child.kill();
process.exit(0);
