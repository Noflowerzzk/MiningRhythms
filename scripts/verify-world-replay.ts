import assert from "node:assert/strict";
import {
  readdirSync,
  readFileSync,
  mkdtempSync,
  rmSync,
  writeFileSync,
} from "node:fs";
import { join } from "node:path";
import { tmpdir } from "node:os";
import { judge } from "../shared/judge.js";
import { Store, readPackage } from "../server/store.js";
import { createApp } from "../server/app.js";
const root = "mod/run-smoke/miningrhythms/records";
const records = readdirSync(root)
  .filter((n) => n.endsWith(".json"))
  .map((n) => JSON.parse(readFileSync(join(root, n), "utf8")))
  .sort((a, b) => b.createdAt - a.createdAt);
const record = records[0];
assert.ok(record, "Run the real Minecraft smoke first");
assert.equal(record.replay.assisted, true);
const packageFiles=["mod/run-smoke/miningrhythms/maps","artifacts/maps","artifacts/converted"].flatMap(dir=>{
  try{return readdirSync(dir).filter(n=>n.endsWith(".mrmap")).map(n=>join(dir,n));}catch{return [];}
});
const file=packageFiles.find(file=>{const m=readPackage(readFileSync(file)).manifest;return `${m.id}-v${m.version}`===record.mapId;});
assert.ok(file,"Matching immutable map package must exist");
const bytes=readFileSync(file);
const dir = mkdtempSync(join(tmpdir(), "mr-world-replay-"));
const store = new Store(dir);
const mapId = store.publish(bytes, true);
const chart = JSON.parse(
  store.one("SELECT chart FROM maps WHERE id=?", mapId).chart,
);
const expected = judge(chart, record.replay);
assert.deepEqual(expected, record.result);
const { app, drain } = await createApp({
  store,
  verifyMinecraft: async (name) => ({
    id: "1234567890abcdef1234567890abcdef",
    name,
  }),
});
try {
  const challenge = (
    await app.inject({
      method: "POST",
      url: "/api/v1/auth/challenges",
      payload: { username: "WorldSmoke" },
    })
  ).json();
  const auth = (
    await app.inject({
      method: "POST",
      url: "/api/v1/auth/exchange",
      payload: { challengeId: challenge.id },
    })
  ).json();
  const headers = { authorization: `Bearer ${auth.token}` };
  const session = (
    await app.inject({
      method: "POST",
      url: "/api/v1/sessions",
      headers,
      payload: {
        mapId,
        hash: store.one("SELECT hash FROM maps WHERE id=?", mapId).hash,
        ruleset: "mining-v1",
      },
    })
  ).json();
  store.run(
    "UPDATE sessions SET created_at=created_at-? WHERE id=?",
    record.replay.endTime + 1000,
    session.id,
  );
  const payload = { sessionId: session.id, replay: record.replay };
  const submitted = await app.inject({
    method: "POST",
    url: "/api/v1/scores",
    headers,
    payload,
  });
  assert.equal(submitted.statusCode, 202, submitted.body);
  await drain();
  const score = (
    await app.inject({
      method: "GET",
      url: `/api/v1/scores/${submitted.json().id}`,
    })
  ).json();
  assert.equal(score.status, "unranked", JSON.stringify(score));
  assert.deepEqual(score.result, record.result);
  assert.equal(
    (
      await app.inject({
        method: "POST",
        url: "/api/v1/scores",
        headers,
        payload,
      })
    ).json().id,
    score.id,
  );
  assert.equal(
    (await app.inject({ method: "GET", url: "/api/v1/rankings" })).json().items
      .length,
    0,
  );
  const report = {
    record: record.id,
    mapId,
    frames: record.replay.frames.length,
    ...(record.replay.schemaVersion===3?{movement:{
      minX:Math.min(...record.replay.frames.map((f:any)=>f.ox)),maxX:Math.max(...record.replay.frames.map((f:any)=>f.ox)),
      minZ:Math.min(...record.replay.frames.map((f:any)=>f.oz)),maxZ:Math.max(...record.replay.frames.map((f:any)=>f.oz)),
    }}:{}),
    score: score.result,
    apiStatus: score.status,
    identity:
      "isolated mocked session verifier; not real account authentication",
    verifiedAt: new Date().toISOString(),
  };
  writeFileSync(
    process.argv[2] || "artifacts/world-replay-verification.json",
    JSON.stringify(report, null, 2),
  );
  console.log(JSON.stringify(report, null, 2));
} finally {
  await app.close();
  store.close();
  rmSync(dir, { recursive: true, force: true });
}
