import test from "node:test";
import assert from "node:assert/strict";
import { judge,sliderPosition } from "../shared/judge.js";
import { chartSchema,validateChart } from "../shared/schema.js";
import { sliderChart,sliderReplay } from "./slider-fixtures.js";

test("slider follows path and reverses; staying on head is not a slider completion",()=>{
  validateChart(chartSchema.parse(sliderChart));
  const n=sliderChart.notes[0];
  assert.deepEqual(sliderPosition(n,1500),{x:-3,z:6});
  assert.deepEqual(sliderPosition(n,2000),{x:0,z:4});
  assert.deepEqual(sliderPosition(n,2500),{x:3,z:6});
  assert.deepEqual(sliderPosition(n,3000),{x:0,z:4});
  assert.deepEqual(sliderPosition(n,3500),{x:-3,z:6});
  assert.equal(judge(sliderChart,sliderReplay()).score,10000);
  assert.equal(judge(sliderChart,sliderReplay("stationary")).counts.miss,1);
  assert.equal(judge(sliderChart,sliderReplay("release")).counts.miss,1);
  assert.equal(judge(sliderChart,sliderReplay("no-head")).score,0);
});
test("slider tail is automatic at end, never prematurely accepted; shortened paths preserve original speed",()=>{
  const r=sliderReplay();r.endTime=3499;r.frames=r.frames.filter(f=>f.t<=3499);
  assert.equal(judge(sliderChart,r).counts.perfect,1);
  const c=structuredClone(sliderChart);c.notes[0].endTime=2700;
  assert.equal(judge(c,sliderReplay("follow",c)).score,10000);
  assert.deepEqual(sliderPosition(c.notes[0],4500),{x:1.8000000000000003,z:5.2});
});
test("slider data are bounded and forbidden in historical chart versions",()=>{
  const c=structuredClone(sliderChart);c.schemaVersion=4;
  assert.throws(()=>validateChart(c),/滑条/);
  c.schemaVersion=5;c.notes[0].path!.points[0].x=0;
  assert.throws(()=>validateChart(c),/滑条/);
  assert.throws(()=>chartSchema.parse({...sliderChart,notes:[{...sliderChart.notes[0],path:{...sliderChart.notes[0].path,spanDuration:0}}]}));
});

test("tracking coverage grade boundaries are deterministic",()=>{
  for(const [lost,grade] of [[0,"perfect"],[1,"great"],[4,"great"],[5,"good"],[10,"good"],[11,"miss"]] as const){
    const replay=sliderReplay();for(const f of replay.frames)if(f.t>=2000&&f.t<2000+lost*50)f.down=false;
    const result=judge(sliderChart,replay);assert.equal(result.counts[grade],grade==="perfect"?2:1);
  }
});
