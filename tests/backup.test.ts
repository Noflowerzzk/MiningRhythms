import test from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { Store } from "../server/store.js";
import { createSnapshot, restoreSnapshot } from "../server/backup.js";
import { mapPackage } from "./helpers.js";
test("consistent backup restores maps and blobs without overwriting live data", async () => {
  const root = mkdtempSync(join(tmpdir(), "mr-backup-"));
  const store = new Store(join(root, "data"));
  try {
    const bytes=mapPackage();
    const id = store.publish(bytes, true);
    const snapshot = await createSnapshot(store, join(root, "snapshot"));
    const restored = restoreSnapshot(snapshot, join(root, "restored"));
    const other = new Store(restored);
    try {
      assert.deepEqual(
        other.one("SELECT * FROM maps WHERE id=?", id),
        store.one("SELECT * FROM maps WHERE id=?", id),
      );
      assert.deepEqual(
        other.blobs.get(other.one("SELECT hash FROM maps WHERE id=?", id).hash),
        Buffer.from(bytes),
      );
    } finally {
      other.close();
    }
    assert.throws(() => restoreSnapshot(snapshot, store.directory), /新目录/);
    await assert.rejects(() => createSnapshot(store, snapshot), /已存在/);
    const hash = store.one("SELECT hash FROM maps WHERE id=?", id).hash;
    writeFileSync(join(snapshot, "blobs", hash), "corrupt");
    assert.throws(
      () => restoreSnapshot(snapshot, join(root, "tampered")),
      /哈希/,
    );
  } finally {
    store.close();
    rmSync(root, { recursive: true, force: true });
  }
});
