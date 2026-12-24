import { mkdirSync, writeFileSync, readFileSync } from "node:fs";
import { resolve } from "node:path";
import { spawnSync } from "node:child_process";
import { zipSync, strToU8 } from "fflate";
import { Store } from "../server/store.js";
import type { Chart, Manifest } from "../shared/schema.js";

// Entirely original synthesized demo compositions, released under CC0.
const chartVersion = 3;
const songs = [
  {
    id: "first-light",
    title: "初光 · First Light",
    bpm: 100,
    bars: 16,
    difficulty: "入门",
    root: 220,
  },
  {
    id: "crystal-cavern",
    title: "晶洞回声 · Crystal Cavern",
    bpm: 120,
    bars: 24,
    difficulty: "普通",
    root: 261.6256,
  },
  {
    id: "deep-current",
    title: "深层脉冲 · Deep Current",
    bpm: 140,
    bars: 32,
    difficulty: "进阶",
    root: 164.8138,
  },
];
const output = resolve("artifacts/maps");
mkdirSync(output, { recursive: true });
const store = new Store();
for (const [index, song] of songs.entries()) {
  const existing = store.one(
    "SELECT hash FROM maps WHERE slug=? AND version=?",
    song.id,
    chartVersion,
  );
  if (existing) {
    // Reuse published bytes: OGG encoders may choose a new serial number on each run.
    writeFileSync(
      resolve(output, song.id + ".mrmap"),
      store.blobs.get(existing.hash),
    );
    console.log(`Already published ${song.id}-v${chartVersion}`);
    continue;
  }
  const beat = 60000 / song.bpm,
    duration = Math.ceil(2000 + song.bars * 4 * beat),
    sampleRate = 22050,
    samples = new Float32Array(Math.ceil((duration / 1000) * sampleRate));
  const scale = [0, 3, 5, 7, 10, 12, 15, 7];
  function sound(
    start: number,
    length: number,
    frequency: number,
    gain: number,
    kind: "tone" | "kick" | "hat",
  ) {
    const begin = Math.round(start * sampleRate),
      count = Math.round(length * sampleRate);
    let noise = 12345 + begin;
    for (let i = 0; i < count && begin + i < samples.length; i++) {
      const t = i / sampleRate,
        env = Math.min(1, t / 0.009) * Math.exp(-t / (length * 0.3));
      noise = (noise * 1664525 + 1013904223) >>> 0;
      const wave =
        kind === "hat"
          ? noise / 2147483648 - 1
          : kind === "kick"
            ? Math.sin(2 * Math.PI * (45 * t + 3 * (1 - Math.exp(-t * 30))))
            : Math.sin(2 * Math.PI * frequency * t) * 0.8 +
              Math.sin(2 * Math.PI * frequency * 2 * t) * 0.2;
      samples[begin + i] += wave * env * gain;
    }
  }
  for (let b = 0; b < song.bars * 4; b++) {
    const time = 1.5 + (b * beat) / 1000;
    const chord = [0, 5, 3, 7][Math.floor(b / 16) % 4];
    sound(time, 0.2, 0, 0.37, "kick");
    sound(time + beat / 2000, 0.06, 0, 0.08, "hat");
    if (b % 2 === 0)
      sound(
        time,
        (beat / 1000) * 1.5,
        (song.root / 2) * 2 ** (chord / 12),
        0.22,
        "tone",
      );
    sound(
      time,
      (beat / 1000) * 0.9,
      song.root * 2 ** ((scale[(b + index * 2) % scale.length] + chord) / 12),
      0.18,
      "tone",
    );
    if (index > 0)
      sound(
        time + beat / 2000,
        beat / 1500,
        song.root * 2 * 2 ** ((scale[(b + 3) % 8] + chord) / 12),
        0.07,
        "tone",
      );
  }
  const wav = Buffer.alloc(44 + samples.length * 2);
  wav.write("RIFF");
  wav.writeUInt32LE(wav.length - 8, 4);
  wav.write("WAVEfmt ", 8);
  wav.writeUInt32LE(16, 16);
  wav.writeUInt16LE(1, 20);
  wav.writeUInt16LE(1, 22);
  wav.writeUInt32LE(sampleRate, 24);
  wav.writeUInt32LE(sampleRate * 2, 28);
  wav.writeUInt16LE(2, 32);
  wav.writeUInt16LE(16, 34);
  wav.write("data", 36);
  wav.writeUInt32LE(samples.length * 2, 40);
  for (let i = 0; i < samples.length; i++)
    wav.writeInt16LE(Math.round(Math.tanh(samples[i]) * 30000), 44 + i * 2);
  const wavPath = resolve(output, song.id + ".wav"),
    oggPath = resolve(output, song.id + ".ogg");
  writeFileSync(wavPath, wav);
  const ff = spawnSync(
    "ffmpeg",
    [
      "-v",
      "error",
      "-y",
      "-i",
      wavPath,
      "-c:a",
      "libvorbis",
      "-q:a",
      "3",
      oggPath,
    ],
    { encoding: "utf8" },
  );
  if (ff.status !== 0)
    throw Error("生成 OGG 需要 ffmpeg: " + (ff.stderr || ff.error));
  const chart: Chart = {
    schemaVersion: 3,
    ruleset: "mining-v1",
    duration,
    notes: [],
  };
  for (let b = 0; b < song.bars * 4 - 2; b += index === 0 ? 2 : 1) {
    const hold = b % 16 === 12;
    const angle=chart.notes.length*Math.PI/(index===0?6:5);
    const radius=3.5+(index>0?.5*Math.sin(b*.7):0);
    chart.notes.push({
      id: `n${chart.notes.length}`,
      type: hold ? "hold" : "tap",
      time: Math.round(1500 + b * beat),
      ...(hold ? { endTime: Math.round(1500 + (b + 1) * beat) } : {}),
      x: Math.round(Math.sin(angle)*radius*1000)/1000,
      y: 0,
      z: Math.round(Math.cos(angle)*radius*1000)/1000,
      approach: 1000,
    });
    if (hold) b += index === 0 ? 0 : 1;
  }
  const manifest: Manifest = {
    schemaVersion: 1,
    id: song.id,
    version: chartVersion,
    title: song.title,
    artist: "MiningRhythms Originals",
    author: "MiningRhythms",
    difficulty: song.difficulty,
    bpm: song.bpm,
    audio: "audio.ogg",
    chart: "chart.json",
    license: "CC0-1.0 — original synthesized music and chart",
    source: { kind: "original" },
  };
  const bytes = zipSync(
    {
      "manifest.json": strToU8(JSON.stringify(manifest)),
      "chart.json": strToU8(JSON.stringify(chart)),
      "audio.ogg": readFileSync(oggPath),
    },
    { level: 6, mtime: new Date("2026-01-01T00:00:00Z") },
  );
  const file = resolve(output, song.id + ".mrmap");
  writeFileSync(file, bytes);
  const id = store.publish(bytes, true);
  console.log(
    `Published ${id}: ${chart.notes.length} notes, ${Math.round(duration / 1000)}s`,
  );
}
store.close();
