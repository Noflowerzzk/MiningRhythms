import { backup, DatabaseSync } from "node:sqlite";
import {
  mkdirSync,
  existsSync,
  readdirSync,
  statSync,
  statfsSync,
  copyFileSync,
  writeFileSync,
  readFileSync,
  renameSync,
} from "node:fs";
import { join, resolve, dirname } from "node:path";
import { randomUUID, createHash } from "node:crypto";
import type { Store } from "./store.js";

function checkDatabase(path: string) {
  const db = new DatabaseSync(path, { readOnly: true });
  try {
    const result = db.prepare("PRAGMA integrity_check").get();
    if (result?.integrity_check !== "ok") throw Error("备份完整性检查失败");
  } finally {
    db.close();
  }
}
/** SQLite online snapshot first; immutable blobs are then copied without pausing uploads. */
export async function createSnapshot(store: Store, destination: string) {
  const target = resolve(destination);
  if (existsSync(target)) throw Error("备份目标已存在");
  const parent = dirname(target);
  mkdirSync(parent, { recursive: true });
  const sources = readdirSync(store.blobs.root).filter((n) =>
    /^[a-f0-9]{64}$/.test(n),
  );
  const estimate = sources.reduce(
    (total, n) => total + statSync(join(store.blobs.root, n)).size,
    statSync(join(store.directory, "miningrhythms.sqlite")).size,
  );
  const disk = statfsSync(parent);
  if (disk.bavail * disk.bsize < estimate + 128 * 1024 * 1024)
    throw Error("备份磁盘空间不足");
  const temporary = target + ".partial-" + randomUUID();
  mkdirSync(join(temporary, "blobs"), { recursive: true });
  const dbPath = join(temporary, "miningrhythms.sqlite");
  await backup(store.db, dbPath);
  checkDatabase(dbPath);
  // Query this snapshot, so every referenced blob is copied even if uploads arrived during backup.
  const snapshot = new DatabaseSync(dbPath, { readOnly: true });
  let hashes: string[];
  try {
    hashes = snapshot
      .prepare(
        "SELECT hash FROM maps UNION SELECT audio_hash AS hash FROM maps UNION SELECT replay_hash AS hash FROM scores",
      )
      .all()
      .map((r) => String(r.hash));
  } finally {
    snapshot.close();
  }
  for (const hash of hashes)
    copyFileSync(store.blobs.path(hash), join(temporary, "blobs", hash));
  writeFileSync(
    join(temporary, "snapshot.json"),
    JSON.stringify(
      { version: 1, createdAt: Date.now(), blobs: hashes.length },
      null,
      2,
    ),
  );
  renameSync(temporary, target);
  return target;
}
/** Restores into a new directory; never overwrites or deletes live data. */
export function restoreSnapshot(source: string, destination: string) {
  const from = resolve(source),
    target = resolve(destination);
  if (existsSync(target)) throw Error("恢复目标必须是不存在的新目录");
  const meta = JSON.parse(readFileSync(join(from, "snapshot.json"), "utf8"));
  if (meta.version !== 1) throw Error("备份版本不支持");
  checkDatabase(join(from, "miningrhythms.sqlite"));
  const db = new DatabaseSync(join(from, "miningrhythms.sqlite"), {
    readOnly: true,
  });
  let hashes: string[];
  try {
    hashes = db
      .prepare(
        "SELECT hash FROM maps UNION SELECT audio_hash AS hash FROM maps UNION SELECT replay_hash AS hash FROM scores",
      )
      .all()
      .map((r) => String(r.hash));
  } finally {
    db.close();
  }
  for (const hash of hashes)
    if (!/^[a-f0-9]{64}$/.test(hash) || !existsSync(join(from, "blobs", hash)))
      throw Error("备份缺少资源");
  for (const hash of hashes)
    if (
      createHash("sha256")
        .update(readFileSync(join(from, "blobs", hash)))
        .digest("hex") !== hash
    )
      throw Error("备份资源哈希不匹配");
  mkdirSync(dirname(target), { recursive: true });
  const temp = target + ".partial-" + randomUUID();
  mkdirSync(join(temp, "blobs"), { recursive: true });
  copyFileSync(
    join(from, "miningrhythms.sqlite"),
    join(temp, "miningrhythms.sqlite"),
  );
  for (const hash of hashes)
    copyFileSync(join(from, "blobs", hash), join(temp, "blobs", hash));
  renameSync(temp, target);
  return target;
}
export function scheduleDailyBackup(
  store: Store,
  onError: (e: unknown) => void,
) {
  let pending: Promise<void> | undefined;
  const run = () => {
    if (pending) return;
    pending = (async () => {
      const date = new Date().toISOString().slice(0, 10);
      const path = join(store.directory, "backups", "daily-" + date);
      if (!existsSync(path)) await createSnapshot(store, path);
    })()
      .catch(onError)
      .finally(() => {
        pending = undefined;
      });
  };
  const first = setTimeout(run, 60_000);
  first.unref();
  const timer = setInterval(run, 3600_000);
  timer.unref();
  return async () => {
    clearTimeout(first);
    clearInterval(timer);
    await pending;
  };
}
