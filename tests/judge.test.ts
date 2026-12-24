import test from "node:test";
import assert from "node:assert/strict";
import { judge, grade, target, stageTarget } from "../shared/judge.js";
import { chart, perfectReplay } from "./helpers.js";
test("walking replay uses eye position and rejects missing origins or teleporting",()=>{
  const c={...chart,schemaVersion:3 as const};
  const r={...perfectReplay(),schemaVersion:3 as const};
  r.frames=r.frames.map(f=>{
    const n=c.notes[f.t<1950?0:1],ox=Math.sin(f.t/1000),oy=1.62,oz=.2;
    const x=n.x-ox,y=.5-oy,z=n.z-oz,length=Math.hypot(x,y,z);
    return {...f,x:x/length,y:y/length,z:z/length,ox,oy,oz};
  });
  assert.equal(judge(c,r).score,10000);
  const invalid=structuredClone(r);delete invalid.frames[0].ox;assert.throws(()=>judge(c,invalid),/位置/);
  const teleport=structuredClone(r);teleport.frames[5].ox=10;assert.throws(()=>judge(c,teleport),/移动/);
});
test("native stage rays hit fractional ores in all directions and reject wrong aim", () => {
  for (const [x,z] of [[-1.25,3.4],[3.1,-.75],[-.25,-3.75],[0,3]]) {
    const n={...chart.notes[0],x,y:0,z};
    const length=Math.hypot(x,-1.12,z);
    assert.equal(stageTarget(n,x/length,-1.12/length,z/length),true);
    assert.equal(stageTarget(n,-x/length,1.12/length,-z/length),false);
    assert.equal(stageTarget(n,0,1,0),false);
  }
});
test("coordinate versions and native direction vectors cannot be mixed", () => {
  assert.throws(()=>judge({...chart,schemaVersion:2},perfectReplay()),/版本/);
  assert.throws(()=>judge({...chart,schemaVersion:2},{...perfectReplay(),schemaVersion:2}),/视线/);
});
test("judgment windows include exact boundaries on both sides", () => {
  for (const sign of [1, -1]) {
    for (const [ms, result] of [
      [0, "perfect"],
      [35, "perfect"],
      [36, "great"],
      [80, "great"],
      [81, "good"],
      [140, "good"],
      [141, "miss"],
    ] as const)
      assert.equal(grade(ms * sign), result);
  }
});
test("tap and hold head/tail yield 10000 independently", () => {
  assert.deepEqual(judge(chart, perfectReplay()), {
    score: 10000,
    accuracy: 100,
    maxCombo: 3,
    counts: { perfect: 3, great: 0, good: 0, miss: 0 },
    hp: 100,
    passed: true,
    rank: "X",
  });
});
test("breaking aim during hold fails tail even if returned later", () => {
  const r = perfectReplay();
  r.frames[44].x = 2;
  const result = judge(chart, r);
  assert.equal(result.counts.miss, 1);
  assert.equal(result.score, 6666);
  assert.equal(result.maxCombo, 2);
});
test("early release fails hold tail", () => {
  const r = perfectReplay();
  r.frames[43].down = false;
  assert.equal(judge(chart, r).counts.miss, 1);
});
test("miss resets combo; sustained mouse press cannot hit next note", () => {
  const r = perfectReplay();
  r.frames.forEach((f) => {
    if (f.t >= 1500 && f.t <= 2450) f.down = true;
  });
  assert.equal(judge(chart, r).counts.miss, 2);
});
test("out of order frames are rejected", () => {
  const r = perfectReplay();
  r.frames[4].t = 10;
  assert.throws(() => judge(chart, r), /时间序列/);
});
test("frame after declared end is rejected", () => {
  const r = perfectReplay();
  r.endTime = 2500;
  assert.throws(() => judge(chart, r), /时间序列/);
});
test("10 misses drain hp and prevent completion", () => {
  const c = {
    ...chart,
    duration: 12000,
    notes: Array.from({ length: 15 }, (_, i) => ({
      ...chart.notes[0],
      id: String(i),
      time: 1500 + i * 500,
    })),
  };
  const r = { ...perfectReplay(), frames: [], endTime: 12000 };
  const result = judge(c, r);
  assert.equal(result.hp, 0);
  assert.equal(result.passed, false);
  assert.equal(result.counts.miss, 10);
});
test("offset is metadata; canonical timestamps are not adjusted twice", () => {
  const r = perfectReplay();
  r.offset = 100;
  assert.equal(judge(chart, r).score, 10000);
});

test("native world floor ray uses real one-block top faces", () => {
  const n = chart.notes[0];
  assert.equal(target(n, 0, -1.62 / 4), true);
  assert.equal(target(n, 0, 0), false);
  assert.equal(target(n, 0, 1), false);
  assert.equal(target(n, 0.124, -1.62 / 4), true);
  assert.equal(target(n, 0.126, -1.62 / 4), false);
  assert.equal(target(n, 0, -1.62 / 4.49), true);
  assert.equal(target(n, 0, -1.62 / 4.51), false);
});
