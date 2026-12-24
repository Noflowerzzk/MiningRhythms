import { migrate } from "./migrations.js";
import { DatabaseSync } from "node:sqlite";
import {
  mkdirSync,
  readFileSync,
  writeFileSync,
  renameSync,
  statfsSync,
  existsSync,
} from "node:fs";
import { join, resolve } from "node:path";
import { createHash, randomUUID } from "node:crypto";
import { unzipSync, strFromU8 } from "fflate";
import {
  chartSchema,
  manifestSchema,
  validateChart,
  type Chart,
  type Manifest,
} from "../shared/schema.js";

export const sha256 = (value: Uint8Array | string) =>
  createHash("sha256").update(value).digest("hex");
export interface BlobStore {
  put(bytes: Uint8Array): string;
  get(hash: string): Buffer;
}
export class LocalBlobStore implements BlobStore {
  constructor(public root: string) {
    mkdirSync(root, { recursive: true });
  }
  path(hash: string) {
    if (!/^[a-f0-9]{64}$/.test(hash)) throw Error("Invalid hash");
    return join(this.root, hash);
  }
  put(bytes: Uint8Array) {
    const hash = sha256(bytes),
      path = this.path(hash);
    if (!existsSync(path)) {
      const disk = statfsSync(this.root);
      if (disk.bavail * disk.bsize < bytes.length + 100 * 1024 * 1024)
        throw Error("可用磁盘空间不足");
      const temporary = path + "." + randomUUID();
      writeFileSync(temporary, bytes);
      renameSync(temporary, path);
    }
    return hash;
  }
  get(hash: string) {
    return readFileSync(this.path(hash));
  }
}
export function readPackage(bytes: Uint8Array): {
  manifest: Manifest;
  chart: Chart;
  audio: Uint8Array;
} {
  if (bytes.length > 32 * 1024 * 1024) throw Error("谱面包超过 32 MiB");
  let size = 0,
    count = 0;
  const files = unzipSync(bytes, {
    filter: (file) => {
      count++;
      size += file.originalSize;
      if (count > 8 || size > 64 * 1024 * 1024) throw Error("解压体积超限");
      if (
        ![
          "manifest.json",
          "chart.json",
          "audio.ogg",
          "cover.png",
          "cover.jpg",
        ].includes(file.name)
      )
        throw Error("谱面包含不允许的路径或文件");
      return true;
    },
  });
  if (!files["manifest.json"] || !files["chart.json"] || !files["audio.ogg"])
    throw Error("谱面缺少清单、谱面或音频");
  const manifest = manifestSchema.parse(
    JSON.parse(strFromU8(files["manifest.json"])),
  );
  const chart = chartSchema.parse(JSON.parse(strFromU8(files["chart.json"])));
  validateChart(chart);
  if (strFromU8(files["audio.ogg"].subarray(0, 4)) !== "OggS")
    throw Error("音频必须为 OGG");
  return { manifest, chart, audio: files["audio.ogg"] };
}
export class Store {
  db: DatabaseSync;
  blobs: LocalBlobStore;
  constructor(public directory = resolve(process.env.DATA_DIR || "data")) {
    mkdirSync(directory, { recursive: true });
    this.blobs = new LocalBlobStore(join(directory, "blobs"));
    this.db = new DatabaseSync(join(directory, "miningrhythms.sqlite"));
    this.db.exec(
      "PRAGMA journal_mode=WAL; PRAGMA foreign_keys=ON; PRAGMA busy_timeout=5000;",
    );
    migrate(this.db);
  }
  all(sql: string, ...args: (string | number | null)[]): any[] {
    return this.db.prepare(sql).all(...args);
  }
  one(sql: string, ...args: (string | number | null)[]): any {
    return this.db.prepare(sql).get(...args);
  }
  run(sql: string, ...args: (string | number | null)[]) {
    return this.db.prepare(sql).run(...args);
  }
  transaction<T>(fn: () => T): T {
    this.db.exec("BEGIN IMMEDIATE");
    try {
      const result = fn();
      this.db.exec("COMMIT");
      return result;
    } catch (e) {
      this.db.exec("ROLLBACK");
      throw e;
    }
  }
  publish(bytes: Uint8Array, ranked = false) {
    const { manifest, chart, audio } = readPackage(bytes),
      hash = this.blobs.put(bytes),
      audioHash = this.blobs.put(audio);
    const id = `${manifest.id}-v${manifest.version}`;
    const previous = this.one("SELECT hash FROM maps WHERE id=?", id);
    if (previous) {
      if (previous.hash !== hash)
        throw Error("已发布的版本不能覆盖，请增加版本号");
      return id;
    }
    this.run(
      "INSERT INTO maps(id,slug,version,hash,audio_hash,manifest,chart,ranked,created_at) VALUES(?,?,?,?,?,?,?,?,?)",
      id,
      manifest.id,
      manifest.version,
      hash,
      audioHash,
      JSON.stringify(manifest),
      JSON.stringify(chart),
      ranked ? 1 : 0,
      Date.now(),
    );
    return id;
  }
  map(row: any) {
    if (!row) throw Error("Map record missing");
    const manifest = JSON.parse(row.manifest) as Manifest,
      chart = JSON.parse(row.chart) as Chart;
    return {
      ...manifest,
      id: row.id,
      slug: row.slug,
      hash: row.hash,
      ranked: !!row.ranked,
      downloads: row.downloads,
      createdAt: row.created_at,
      duration: chart.duration,
      noteCount: chart.notes.length,
      holdCount: chart.notes.filter((n) => n.type === "hold").length,
      sliderCount: chart.notes.filter((n) => n.type === "slider").length,
      ruleset: chart.ruleset,
      playCount: this.one(
        "SELECT COUNT(*) n FROM scores WHERE map_id=?",
        row.id,
      ).n,
      downloadUrl: `/api/v1/beatmaps/${row.id}/download`,
      audioUrl: `/api/v1/beatmaps/${row.id}/audio`,
    };
  }
  close() {
    this.db.close();
  }
}
