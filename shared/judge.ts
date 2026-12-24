import type { Chart, Replay, Note } from "./schema.js";
export type Judgment = "perfect" | "great" | "good" | "miss";
export function grade(delta: number): Judgment {
  const d = Math.abs(delta);
  return d <= 35 ? "perfect" : d <= 80 ? "great" : d <= 140 ? "good" : "miss";
}
export function target(n: Note, x: number, y: number) {
  if (y >= -0.01) return false;
  const depth = -1.62 / y;
  return (
    depth > 0 &&
    Math.abs(x * depth - n.x) <= 0.5 &&
    Math.abs(depth - (n.z + n.y)) <= 0.5
  );
}
export function sliderPosition(n:Note,time:number){
  if(n.type!=="slider"||!n.path)return {x:n.x,z:n.z};
  const span=Math.max(0,Math.min(n.path.spans,(Math.min(time,n.endTime!)-n.time)/n.path.spanDuration));
  const index=Math.min(n.path.spans-1,Math.floor(span)),fraction=span-index;
  const progress=index%2===0?fraction:1-fraction,scaled=progress*(n.path.points.length-1),point=Math.min(n.path.points.length-2,Math.floor(scaled));
  const a=n.path.points[point],b=n.path.points[point+1];return {x:a.x+(b.x-a.x)*(scaled-point),z:a.z+(b.z-a.z)*(scaled-point)};
}
// Version 2 uses the full native look vector, including targets behind the player.
export function stageTarget(n: Note, x: number, y: number, z: number, ox=0, oy=1.62, oz=0,range=10) {
  let near=0, far=range;
  for(const [direction,min,max] of [[x,n.x-.5-ox,n.x+.5-ox],[y,-oy,1-oy],[z,n.z-.5-oz,n.z+.5-oz]]) {
    if(Math.abs(direction)<1e-9){if(min>0 || max<0)return false;continue;}
    const a=min/direction,b=max/direction;
    near=Math.max(near,Math.min(a,b));far=Math.min(far,Math.max(a,b));
    if(near>far)return false;
  }
  return far>=near;
}
export function judge(chart: Chart, replay: Replay) {
  if(chart.schemaVersion!==replay.schemaVersion)throw Error("回放与谱面坐标版本不匹配");
  if(replay.schemaVersion>=2 && replay.frames.some(f=>f.z===undefined || Math.abs(Math.hypot(f.x,f.y,f.z)-1)>.01))throw Error("回放视线向量无效");
  if(replay.schemaVersion>=3) for(const [i,f] of replay.frames.entries()) {
    if(f.ox===undefined||f.oy===undefined||f.oz===undefined||![f.ox,f.oy,f.oz].every(Number.isFinite)||Math.abs(f.ox)>20||Math.abs(f.oz)>20||f.oy<0||f.oy>5)throw Error("回放玩家位置无效");
    const p=replay.frames[i-1];
    if(p && Math.hypot(f.ox-p.ox!,f.oy-p.oy!,f.oz-p.oz!)>.8+12*(f.t-p.t)/1000)throw Error("回放玩家移动异常");
  }
  const aim=(n:Note,f:Replay["frames"][number])=>{if(n.type==="slider")n={...n,...sliderPosition(n,f.t)};return chart.schemaVersion>=2?stageTarget(n,f.x,f.y,f.z!,chart.schemaVersion>=3?f.ox:0,chart.schemaVersion>=3?f.oy:1.62,chart.schemaVersion>=3?f.oz:0,chart.schemaVersion>=4?14:10):target(n,f.x,f.y);};
  const counts = { perfect: 0, great: 0, good: 0, miss: 0 };
  let points = 0,
    combo = 0,
    maxCombo = 0,
    hp = 100,
    dead = false,
    last = -1;
  const events: { t: number; grade: Judgment }[] = [];
  for (const f of replay.frames) {
    if (f.t < last || f.t > replay.endTime) throw Error("回放时间序列非法");
    last = f.t;
  }
  const presses = replay.frames.filter(
    (f, i) => f.down && (!i || !replay.frames[i - 1].down),
  );
  // Both input arrays are time-sorted. Jump directly to each note's window;
  // scanning the entire replay per hold would block the API on large charts.
  function lowerBound<T extends { t: number }>(frames: T[], time: number) {
    let low = 0,
      high = frames.length;
    while (low < high) {
      const mid = (low + high) >>> 1;
      if (frames[mid].t < time) low = mid + 1;
      else high = mid;
    }
    return low;
  }
  const used = new Set<object>();
  for (const n of chart.notes) {
    let hit: (typeof presses)[number] | undefined;
    for (
      let i = lowerBound(presses, n.time - 140);
      i < presses.length && presses[i].t <= n.time + 140;
      i++
    ) {
      const f = presses[i];
      if (!used.has(f) && aim(n, f)) {
        hit = f;
        break;
      }
    }
    if (hit) used.add(hit);
    events.push({
      t: hit?.t ?? n.time + 141,
      grade: hit ? grade(hit.t - n.time) : "miss",
    });
    if(n.type==="slider"){
      let good=0,total=0,index=lowerBound(replay.frames,n.time),state=index>0?replay.frames[index-1]:undefined;
      for(let t=n.time+50;t<=n.endTime!;t+=50){
        while(index<replay.frames.length&&replay.frames[index].t<=t)state=replay.frames[index++];
        total++;if(state&&t-state.t<=100&&state.down&&aim(n,{...state,t}))good++;
      }
      const ratio=total===0?0:good/total;
      events.push({t:n.endTime!,grade:!hit?"miss":ratio>=.98?"perfect":ratio>=.9?"great":ratio>=.75?"good":"miss"});
    }else if (n.type === "hold") {
      let tail: Judgment = "miss",
        time = n.endTime! + 141;
      if (hit) {
        for (
          let i = lowerBound(replay.frames, hit.t + 1);
          i < replay.frames.length;
          i++
        ) {
          const f = replay.frames[i];
          if (f.t > n.endTime! + 140) break;
          if (!f.down || !aim(n, f)) {
            tail = aim(n, f) ? grade(f.t - n.endTime!) : "miss";
            time = f.t;
            break;
          }
        }
      }
      events.push({ t: time, grade: tail });
    }
  }
  events.sort((a, b) => a.t - b.t);
  for (const e of events) {
    if (e.t > replay.endTime || dead) break;
    counts[e.grade]++;
    const p = { perfect: 10, great: 8, good: 5, miss: 0 }[e.grade];
    points += p;
    combo = p ? combo + 1 : 0;
    maxCombo = Math.max(maxCombo, combo);
    hp = Math.min(100, hp + (p || -10));
    if (hp <= 0) dead = true;
  }
  const total = chart.notes.reduce(
    (s, n) => s + (n.type !== "tap" ? 2 : 1),
    0,
  );
  const score = Math.floor((10000 * points) / (total * 10));
  return {
    score,
    accuracy: (100 * points) / (total * 10),
    maxCombo,
    counts,
    hp: Math.max(0, hp),
    passed: !dead && replay.endTime >= chart.duration,
    rank:
      score === 10000
        ? "X"
        : score >= 9000
          ? "S"
          : score >= 8000
            ? "A"
            : score >= 7000
              ? "B"
              : "C",
  };
}
