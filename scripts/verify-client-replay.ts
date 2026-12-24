import assert from "node:assert/strict";
import { readdirSync, readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { unzipSync } from "fflate";
import { judge } from "../shared/judge.js";
import { chartSchema, replaySchema, validateChart } from "../shared/schema.js";

const root = "mod/run-smoke/miningrhythms";
const record = readdirSync(join(root, "records"))
  .filter(n => n.endsWith(".json"))
  .map(n => JSON.parse(readFileSync(join(root, "records", n), "utf8")))
  .filter(r => r.mapId.startsWith("osu-local-")&&(!process.argv[3]||r.mapId.includes(process.argv[3])))
  .sort((a,b) => b.createdAt-a.createdAt)[0];
assert.ok(record, "Run a client-only osu smoke first");
const json = (bytes: Uint8Array) => JSON.parse(Buffer.from(bytes).toString("utf8"));
const files = readdirSync(join(root, "maps"))
  .filter(n => n.endsWith(".mrlocal"))
  .map(n => unzipSync(readFileSync(join(root, "maps", n))))
  .find(f => { const m=json(f["manifest.json"]);return `${m.id}-v${m.version}`===record.mapId; });
assert.ok(files);
const chart=chartSchema.parse(json(files["chart.json"]));validateChart(chart);
const replay=replaySchema.parse(record.replay);
assert.deepEqual(judge(chart,replay),record.result);
assert.equal(replay.assisted,true);
const info=json(files["local.json"]);
assert.ok(files[info.audioFile].length>0);
const report={recordId:record.id,mapId:record.mapId,notes:chart.notes.length,sliders:chart.notes.filter(n=>n.type==="slider").length,frames:replay.frames.length,result:record.result,
  music:info.audioFile,musicBytes:files[info.audioFile].length,customSamples:Object.keys(files).filter(n=>n.startsWith("sounds/")).length,
  skipped:info.skipped,shortened:info.shortened,platform:JSON.parse(readFileSync(join(root,"config.json"),"utf8")).server,
  verification:"Real assisted Minecraft replay matches independent TypeScript judgment; no API or identity verifier used",
  verifiedAt:new Date().toISOString()};
writeFileSync(process.argv[2] || "artifacts/client-offline-verification.json",JSON.stringify(report,null,2));
console.log(report);
