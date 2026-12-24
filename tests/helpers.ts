import { zipSync, strToU8 } from "fflate";
import type { Chart, Manifest, Replay } from "../shared/schema.js";
export const manifest: Manifest = {
  schemaVersion: 1,
  id: "test-map",
  version: 1,
  title: "Test Map",
  artist: "Tests",
  author: "Tests",
  difficulty: "入门",
  bpm: 120,
  audio: "audio.ogg",
  chart: "chart.json",
  license: "CC0-1.0",
  source: { kind: "original" },
};
export const chart: Chart = {
  schemaVersion: 1,
  ruleset: "mining-v1",
  duration: 3000,
  notes: [
    { id: "a", type: "tap", time: 1500, x: 0, y: 0, z: 4, approach: 1000 },
    {
      id: "b",
      type: "hold",
      time: 2000,
      endTime: 2500,
      x: 1,
      y: 0,
      z: 4,
      approach: 1000,
    },
  ],
};
export function mapPackage(m = manifest, c = chart) {
  return zipSync({
    "manifest.json": strToU8(JSON.stringify(m)),
    "chart.json": strToU8(JSON.stringify(c)),
    "audio.ogg": strToU8("OggS-test-fixture"),
  });
}
export function perfectReplay(): Replay {
  return {
    schemaVersion: 1,
    ruleset: "mining-v1",
    endTime: 3000,
    offset: 0,
    paused: false,
    assisted: false,
    frames: Array.from({ length: 61 }, (_, i) => ({
      t: i * 50,
      x: i < 39 ? 0 : 0.25,
      y: -1.62 / 4,
      down: i === 30 || (i >= 40 && i < 50),
    })),
  };
}
