import { mkdirSync, writeFileSync } from "node:fs";
import { sliderChart,sliderReplay } from "../tests/slider-fixtures.js";
import { judge } from "../shared/judge.js";
import type { Chart, Frame, Replay } from "../shared/schema.js";

const chart: Chart = {
  schemaVersion: 1,
  ruleset: "mining-v1",
  duration: 4000,
  notes: [
    { id: "a", type: "tap", time: 1500, x: -1, y: 0, z: 4, approach: 1000 },
    {
      id: "b",
      type: "hold",
      time: 2200,
      endTime: 2600,
      x: 1,
      y: 1,
      z: 4,
      approach: 1000,
    },
    { id: "c", type: "tap", time: 3200, x: 0, y: -1, z: 4, approach: 1000 },
  ],
};
function replay(delta: number, tailDelta = delta): Replay {
  const events: Frame[] = [{ t: 0, x: 0, y: 0, down: false }];
  for (const n of chart.notes) {
    const x = n.x / (n.z + n.y),
      y = -1.62 / (n.z + n.y);
    events.push(
      { t: n.time - 200, x, y, down: false },
      { t: n.time + delta, x, y, down: true },
      {
        t: n.type === "hold" ? n.endTime! + tailDelta : n.time + delta + 20,
        x,
        y,
        down: false,
      },
    );
  }
  events.sort((a, b) => a.t - b.t);
  const times = [
    ...new Set([
      ...Array.from({ length: 161 }, (_, i) => i * 25),
      ...events.map((f) => f.t),
    ]),
  ].sort((a, b) => a - b);
  let i = 0,
    state = events[0];
  const frames = times.map((t) => {
    while (i < events.length && events[i].t <= t) state = events[i++];
    return { ...state, t };
  });
  return {
    schemaVersion: 1,
    ruleset: "mining-v1",
    frames,
    endTime: 4000,
    paused: false,
    assisted: false,
    offset: 0,
  };
}
const cases: {
  name: string;
  chart: Chart;
  replay: Replay;
  expected: ReturnType<typeof judge>;
}[] = [];
const add = (name: string, r: Replay, c = chart) =>
  cases.push({ name, chart: c, replay: r, expected: judge(c, r) });
for (const delta of [
  0, 35, 36, 80, 81, 140, 141, -35, -36, -80, -81, -140, -141,
])
  add("head-and-tail-" + delta, replay(delta));
for (const delta of [35, 36, 80, 81, 140, 141, -35, -36, -80, -81, -140, -141])
  add("tail-" + delta, replay(0, delta));
const broken = replay(0);
broken.frames.find((f) => f.t === 2400)!.x = 3;
add("hold-aim-broken", broken);
const miss = replay(0);
miss.frames.forEach((f) => (f.down = false));
add("all-misses", miss);
const paused = replay(0);
paused.paused = true;
add("paused", paused);
for (const offset of [-500, 120, 500])
  add("calibration-" + offset, { ...replay(0), offset });
const path = "mod/src/test/resources";
const stage:Chart={...chart,schemaVersion:2,notes:chart.notes.map((n,i)=>({...n,x:[-1.25,3.1,-.25][i],y:0,z:[3.4,-.75,-3.75][i]}))};
for(const delta of [0,35,36,80,81,140,141,-35,-36,-80,-81,-140,-141]){
  const input=replay(delta);input.schemaVersion=2;
  for(const frame of input.frames){
    const original=chart.notes.find(n=>frame.x===n.x/(n.z+n.y)&&frame.y===-1.62/(n.z+n.y));
    const n=original?stage.notes.find(v=>v.id===original.id):undefined;
    if(n){const length=Math.hypot(n.x,1.12,n.z);frame.x=n.x/length;frame.y=-1.12/length;frame.z=n.z/length;}
    else {frame.x=0;frame.y=0;frame.z=1;}
  }
  add("stage-360-fractional-"+delta,input,stage);
}
mkdirSync(path, { recursive: true });
for(const original of cases.filter(c=>c.name.startsWith("stage-"))){
  const moving:Replay=structuredClone(original.replay);moving.schemaVersion=3;
  for(const f of moving.frames){
    const n=stage.notes.find(n=>{const d=Math.hypot(n.x,1.12,n.z);return Math.abs(f.x-n.x/d)<1e-8&&Math.abs(f.z!-n.z/d)<1e-8;});
    f.ox=Math.sin(f.t/800)*.7;f.oy=1.62;f.oz=Math.cos(f.t/900)*.4;
    if(n){const x=n.x-f.ox,y=.5-f.oy,z=n.z-f.oz,d=Math.hypot(x,y,z);f.x=x/d;f.y=y/d;f.z=z/d;}
  }
  add("walking-"+original.name,moving,{...stage,schemaVersion:3});
}
for(const original of cases.filter(c=>c.name.startsWith("walking-"))){
  const expanded=structuredClone(original.chart);expanded.schemaVersion=4;
  for(const n of expanded.notes){n.x*=1.6;n.z*=1.6;}
  const input=structuredClone(original.replay);input.schemaVersion=4;
  for(const f of input.frames){
    const n=original.chart.notes.find(n=>{const x=n.x-f.ox!,y=.5-f.oy!,z=n.z-f.oz!,d=Math.hypot(x,y,z);return Math.abs(f.x-x/d)<1e-8&&Math.abs(f.z!-z/d)<1e-8;});
    if(n){const target=expanded.notes.find(v=>v.id===n.id)!,x=target.x-f.ox!,y=.5-f.oy!,z=target.z-f.oz!,d=Math.hypot(x,y,z);f.x=x/d;f.y=y/d;f.z=z/d;}
  }
  add("expanded-"+original.name,input,expanded);
}
for(const mode of ["follow","stationary","release","no-head"])add("slider-"+mode,sliderReplay(mode),sliderChart);
const clipped=structuredClone(sliderChart);clipped.notes[0].endTime=2700;add("slider-shortened",sliderReplay("follow",clipped),clipped);
const unfinished=sliderReplay();unfinished.endTime=3499;unfinished.frames=unfinished.frames.filter(f=>f.t<=3499);add("slider-incomplete",unfinished,sliderChart);
for(const lost of [0,1,4,5,10,11]){const input=sliderReplay();for(const f of input.frames)if(f.t>=2000&&f.t<2000+lost*50)f.down=false;add("slider-coverage-"+lost,input,sliderChart);}
writeFileSync(path + "/judge-fixtures.json", JSON.stringify(cases));
console.log(`Generated ${cases.length} cross-language fixtures`);
