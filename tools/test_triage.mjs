// Runs the script inside .github/workflows/triage-issues.yml against a fake GitHub: node tools/test_triage.mjs
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";

const yml = readFileSync(new URL("../.github/workflows/triage-issues.yml", import.meta.url), "utf8").replace(/\r/g, "");
const body = yml.split("script: |\n")[1].split("\n").map((l) => l.slice(12)).join("\n");
const script = new (Object.getPrototypeOf(async () => {}).constructor)("github", "context", body);

async function run(title, { number = 10, comments = [], others = [], times = 1 } = {}) {
  const log = { replies: 0, state: "open", reason: null, labels: [] };
  const thread = [...comments];
  const github = { rest: { issues: {
    addLabels: async ({ labels }) => log.labels.push(...labels),
    createComment: async ({ body }) => { log.replies++; thread.push({ body, user: { type: "Bot", login: "github-actions[bot]" } }); },
    update: async ({ state, state_reason }) => { log.state = state; log.reason = state_reason; },
    listComments: async () => ({ data: thread }),
    listForRepo: async () => ({ data: [...others, { number, title }] }),
  } } };
  const context = { repo: { owner: "Owner", repo: "R" }, payload: { issue: { title, number, user: { login: "me" } } } };
  for (let i = 0; i < times; i++) await script(github, context);
  return log;
}

const works = "[Game] Free Fire - Works above 60 - POCO F6 (Global)", stuck = works.replace("Works above", "Stuck at");
let r = await run(works);
assert.deepEqual([r.replies, r.state, r.reason], [1, "closed", "completed"]);
assert.equal((await run(works, { times: 2 })).replies, 1, "a second run stays quiet");
assert.equal((await run(works, { comments: [{ body: "hi", user: { type: "User", login: "Owner" } }] })).replies, 0, "maintainer already answered");
assert.equal((await run(works, { comments: [{ body: "hi", user: { type: "User", login: "me" } }] })).replies, 1, "the reporter's own comment is not an answer");
r = await run(works, { others: [{ number: 4, title: works.toUpperCase() }] });
assert.deepEqual([r.replies, r.state, r.labels], [0, "closed", ["duplicate"]], "repeat closes quietly");
assert.equal((await run(works, { others: [{ number: 11, title: works }] })).replies, 1, "only an older report makes it a repeat");
r = await run(stuck);
assert.deepEqual([r.replies, r.state, r.labels], [0, "open", ["game", "stuck-60"]]);
assert.equal((await run("[Compatibility] Redmi 14C - Working")).state, "closed");
assert.equal((await run("[Compatibility] Redmi 14C - Not Working")).state, "open");
assert.equal((await run("[Compatibility] <Device Model> - Working / Not Working", { others: [{ number: 1, title: "[Compatibility] <Device Model> - Working / Not Working" }] })).state, "open");
assert.equal((await run("[Compatibility] ", { others: [{ number: 1, title: "[Compatibility] " }] })).state, "open", "untouched form title is not a repeat");
assert.equal((await run("[Compatibility] Xiaomi X (a) - Apply check: 60 FPS at 120Hz")).state, "open");
assert.equal((await run("[App] Brave - Works above 60")).reason, "not_planned");
assert.equal((await run("hello")).state, "open");
console.log("triage OK");
