import test from "node:test";
import assert from "node:assert/strict";
import { convertOsu } from "../shared/osu.js";
const osu=(objects:string,timing="0,500,4,2,0,100,1,0")=>`osu file format v14
[General]
AudioFilename: music.mp3
Mode:0
[Metadata]
Title:Test
Artist:Original
Creator:Tests
Version:Normal
[Difficulty]
SliderMultiplier:1.4
ApproachRate:5
[TimingPoints]
${timing}
[HitObjects]
${objects}`;
test("osu repeated sliders use BPM and inherited velocity; lead-in is padded",()=>{
  const r=convertOsu(osu("256,192,500,1,0\n100,100,2000,2,0,B|200:200,2,140", "0,500,4,2,0,100,1,0\n1000,-50,4,2,0,100,0,0"));
  assert.equal(r.padding,1000);assert.equal(r.chart.schemaVersion,5);
  assert.equal(r.chart.notes[0].time,1500);
  assert.equal(r.chart.notes[1].endTime,3500);
  assert.equal(r.chart.notes[1].type,"slider");assert.equal(r.chart.notes[1].path!.spans,2);assert.equal(r.chart.notes[1].path!.spanDuration,250);
});
test("new timing section resets slider velocity",()=>{
  const r=convertOsu(osu("100,100,2000,2,0,L|200:200,1,140","0,500,4,2,0,100,1,0\n1000,-50,4,2,0,100,0,0\n1500,400,4,2,0,100,1,0"));
  assert.equal(r.chart.notes[0].endTime,2400);
});
test("first timing point also supplies beat length before its offset",()=>{
  const r=convertOsu(osu("100,100,1500,2,0,L|200:200,1,140","2000,400,4,2,0,100,1,0"));
  assert.equal(r.chart.notes[0].endTime,1900);
});
test("dense patterns thin without shifting timestamps; overlapping holds shorten",()=>{
  const r=convertOsu(osu("100,100,1500,2,0,L|200:200,4,140\n200,100,1800,1,0\n200,100,1900,1,0\n200,100,2200,8,0,2700"));
  assert.deepEqual(r.chart.notes.map(n=>n.time),[1500,1800,2200]);
  assert.equal(r.report.skipped,1);assert.equal(r.report.shortened,1);assert.equal(r.report.spinners,1);
});
test("unsupported modes and malformed times fail explicitly",()=>{
  assert.throws(()=>convertOsu(osu("0,0,1500,1,0").replace("Mode:0","Mode:3")),/standard/);
  assert.throws(()=>convertOsu(osu("0,0,nope,1,0")),/无效/);
  assert.throws(()=>convertOsu(osu("0,0,1500,2,0,L|1:1,0,140")),/滑条/);
});
