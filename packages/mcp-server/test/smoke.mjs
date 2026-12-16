/**
 * Smoke test: spawn the server over stdio, run initialize → tools/list →
 * tools/call validate_widgets, assert the tool catalog is exposed.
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

const init = await send("initialize", {
  protocolVersion: "2024-11-05",
  capabilities: {},
  clientInfo: { name: "smoke-test", version: "0.1.0" },
});
notify("notifications/initialized");

const tools = await send("tools/list");
const names = tools.result.tools.map((t) => t.name).sort();
const expected = ["build_bind_link", "inspect_pwa", "list_templates", "preview_data", "scaffold_widget", "validate_widgets"];
for (const name of expected) {
  if (!names.includes(name)) throw new Error(`missing tool: ${name}`);
}

const call = await send("tools/call", {
  name: "validate_widgets",
  arguments: {
    widgets: [
      {
        name: "Today",
        description: "Day summary",
        tag: "today",
        template: "list",
        data: "https://api.example.com/today.json",
      },
    ],
  },
});
const result = JSON.parse(call.result.content[0].text);
if (!result.valid) throw new Error(`expected valid, got: ${JSON.stringify(result.errors)}`);

const bad = await send("tools/call", {
  name: "validate_widgets",
  arguments: { widgets: [{ name: "Broken", template: "list" }] },
});
const badResult = JSON.parse(bad.result.content[0].text);
if (badResult.valid) throw new Error("expected invalid widget to fail validation");

console.log(`smoke ok — server "${init.result.serverInfo.name}" exposes ${names.length} tools, validation works`);
child.kill();
process.exit(0);
