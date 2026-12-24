import { z } from "zod";
export const RULESET = "mining-v1";
export const noteSchema = z.object({
  id: z.string().min(1).max(64),
  type: z.enum(["tap", "hold", "slider"]),
  time: z.number().int().min(1500).max(600000),
  endTime: z.number().int().max(600000).optional(),
  x: z.number().int().min(-3).max(3),
  y: z.number().int().min(-2).max(2),
  z: z.number().int().min(3).max(5),
  approach: z.number().int().min(300).max(3000),
  path: z.object({points:z.array(z.object({x:z.number().finite().min(-8).max(8),z:z.number().finite().min(-9).max(9)})).min(2).max(128),spans:z.number().int().min(1).max(10000),spanDuration:z.number().finite().positive()}).optional(),
});
export const chartSchema = z.object({
  schemaVersion: z.union([z.literal(1), z.literal(2), z.literal(3), z.literal(4), z.literal(5)]),
  ruleset: z.literal(RULESET),
  duration: z.number().int().min(2000).max(610000),
  notes: z.array(noteSchema.extend({
    x: z.number().finite().min(-8).max(8),
    y: z.number().finite().min(-2).max(2),
    z: z.number().finite().min(-9).max(9),
  })).min(1).max(10000),
});
export const manifestSchema = z.object({
  schemaVersion: z.literal(1),
  id: z.string().regex(/^[a-z0-9-]{1,64}$/),
  version: z.number().int().positive(),
  title: z.string().min(1).max(120),
  artist: z.string().min(1).max(120),
  author: z.string().min(1).max(120),
  difficulty: z.string().max(40),
  bpm: z.number().positive().max(500),
  audio: z.literal("audio.ogg"),
  chart: z.literal("chart.json"),
  license: z.string().min(1).max(1000),
  source: z.object({
    kind: z.enum(["original", "osu", "community"]),
    originalId: z.string().optional(),
    converterVersion: z.string().optional(),
  }),
});
export const frameSchema = z.object({
  t: z.number().int().min(0).max(610000),
  x: z.number().finite().min(-10).max(10),
  y: z.number().finite().min(-10).max(10),
  down: z.boolean(),
  z: z.number().finite().min(-1).max(1).optional(),
  ox: z.number().finite().min(-20).max(20).optional(),
  oy: z.number().finite().min(0).max(5).optional(),
  oz: z.number().finite().min(-20).max(20).optional(),
});
export const replaySchema = z.object({
  schemaVersion: z.union([z.literal(1), z.literal(2), z.literal(3), z.literal(4), z.literal(5)]),
  ruleset: z.literal(RULESET),
  frames: z.array(frameSchema).max(75000),
  endTime: z.number().int().min(0).max(610000),
  paused: z.boolean(),
  assisted: z.boolean(),
  offset: z.number().int().min(-500).max(500),
});
export type Chart = z.infer<typeof chartSchema>;
export type Manifest = z.infer<typeof manifestSchema>;
export type Frame = z.infer<typeof frameSchema>;
export type Replay = z.infer<typeof replaySchema>;
export type Note = z.infer<typeof noteSchema>;
export interface BeatmapConverter {
  name: string;
  version: string;
  convert(
    input: Uint8Array,
  ): Promise<{ manifest: Manifest; chart: Chart; audio: Uint8Array }>;
}
export function validateChart(chart: Chart) {
  let previous = -1;
  const ids = new Set<string>();
  for (const n of chart.notes) {
    if (chart.schemaVersion === 1 && (!Number.isInteger(n.x) || !Number.isInteger(n.y) || !Number.isInteger(n.z) || Math.abs(n.x)>3 || Math.abs(n.y)>2 || n.z<3 || n.z>5)) throw Error("旧版音符位置无效");
    if (chart.schemaVersion >= 2 && (n.y!==0 || Math.abs(n.x)>(chart.schemaVersion>=4?8:5) || Math.abs(n.z)>(chart.schemaVersion>=4?9:5) || Math.hypot(n.x,n.z)<1.6)) throw Error("音符超出平台或过于靠近出生点");
    if(n.type==="slider"){
      const p=n.path;
      if(chart.schemaVersion!==5||!p||!n.endTime||n.endTime-n.time>p.spans*p.spanDuration+1||p.points.some(v=>Math.hypot(v.x,v.z)<1.6)||Math.hypot(p.points[0].x-n.x,p.points[0].z-n.z)>.01)throw Error("滑条格式或起点无效");
    }else if(n.path)throw Error("普通音符不能包含滑条路径");
    if (ids.has(n.id) || n.time < previous || n.time + 141 > chart.duration)
      throw Error("音符 ID、排序或时长不合法");
    ids.add(n.id);
    previous = n.time;
    if (
      (n.type === "hold" || n.type === "slider") &&
      (!n.endTime ||
        n.endTime < n.time + 200 ||
        n.endTime + 141 > chart.duration)
    )
      throw Error("长按时长不合法");
    if (n.type === "tap" && n.endTime !== undefined)
      throw Error("单击不能有结束时间");
  }
  for (let i = 1; i < chart.notes.length; i++) {
    const a = chart.notes[i - 1],
      b = chart.notes[i];
    if (b.time < (a.endTime ?? a.time) + 160)
      throw Error("音符冲突：首版采用串行可玩谱面");
  }
}
