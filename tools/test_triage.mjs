// Runs the script inside .github/workflows/triage-issues.yml against a fake GitHub: node tools/test_triage.mjs
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";

const yml = readFileSync(new URL("../.github/workflows/triage-issues.yml", import.meta.url), "utf8").replace(/\r/g, "");
const body = yml.split("script: |\n")[1].split("\n").map((l) => l.slice(12)).join("\n");
const script = new (Object.getPrototypeOf(async () => {}).constructor)("github", "context", body);

const replies = readFileSync(new URL("../.github/stuck-replies.json", import.meta.url));

export async function run(title, { number = 10, text = "", comments = [], others = [], times = 1 } = {}) {
  const log = { replies: 0, said: "", state: "open", reason: null, labels: [] };
  const thread = [...comments];
  const github = { rest: { repos: { getContent: async () => ({ data: { content: replies.toString("base64") } }) }, issues: {
    addLabels: async ({ labels }) => log.labels.push(...labels),
    createComment: async ({ body }) => { log.replies++; log.said = body; thread.push({ body, user: { type: "Bot", login: "github-actions[bot]" } }); },
    update: async ({ state, state_reason }) => { log.state = state; log.reason = state_reason; },
    listComments: async () => ({ data: thread }),
    listForRepo: async () => ({ data: [...others, { number, title }] }),
  } } };
  const context = { repo: { owner: "Owner", repo: "R" }, payload: { issue: { title, body: text, number, user: { login: "me" } } } };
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
assert.deepEqual([r.replies, r.state, r.labels], [1, "open", ["game", "stuck-60"]], "a stuck game gets one reply and stays open");
assert.match(r.said, /^\*\*Does not work - Free Fire\*\*\n/);
assert.equal((await run(stuck, { times: 2 })).replies, 1, "a second run stays quiet");
assert.equal((await run(stuck, { comments: [{ body: "hi", user: { type: "User", login: "Owner" } }] })).replies, 0, "maintainer already answered");
for (const n of [90, 120]) assert.deepEqual([(r = await run(stuck.replace("at 60", "at " + n))).replies, r.labels], [0, ["game"]], "above 60 is not held at 60");
assert.equal((await run(stuck.replace("at 60", "at 30"))).replies, 1);
const said = async (pkg, extra = "", title = stuck) => (await run(title, { text: `### Game\nX (\`${pkg}\` v1)\n${extra}` })).said;
assert.match(await said("com.dts.freefiremax"), /games\/free-fire\/[^]*!\[[^\]]+\]\(https:\/\/\S+free-fire\.jpg\?v=\d+\)/);
assert.match(await said("com.roblox.client"), /Does not work - Roblox[^]*limits itself to 60/);
assert.match(await said("com.mobile.legends"), /five things[^]*help\/stuck-at-60\//);
assert.match(await said("com.dts.freefireth", "Unselected \u2022 No new requests will be sent"), /isn't ticked/);
assert.match(await said("com.dts.freefireth", "Selected \u2022 Configured request: 60 Hz"), /asking for 60 Hz/);
const odd = (await said("constructor", "", "[Game] @octocat [x](http://evil.example) - Stuck at 60 - P")).split("\n")[0];
assert.doesNotMatch(odd, /[@[\]()/]|evil\.example/, "a typed name can't add mentions or links");
assert.equal((await run("[Compatibility] Redmi 14C - Working")).state, "closed");
assert.equal((await run("[Compatibility] Redmi 14C - Not Working")).state, "open");
assert.equal((await run("[Compatibility] <Device Model> - Working / Not Working", { others: [{ number: 1, title: "[Compatibility] <Device Model> - Working / Not Working" }] })).state, "open");
assert.equal((await run("[Compatibility] ", { others: [{ number: 1, title: "[Compatibility] " }] })).state, "open", "untouched form title is not a repeat");
assert.equal((await run("[Compatibility] Xiaomi X (a) - Apply check: 60 FPS at 120Hz")).state, "open");
assert.equal((await run("[App] Brave - Works above 60")).reason, "not_planned");
assert.equal((await run("hello")).state, "open");
console.log("triage OK");
