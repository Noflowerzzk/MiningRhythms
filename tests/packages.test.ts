import test from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { zipSync, strToU8 } from "fflate";
import { Store, readPackage } from "../server/store.js";
import { chart, manifest, mapPackage } from "./helpers.js";
test("package parses and preserves metadata", () => {
  assert.deepEqual(readPackage(mapPackage()).manifest, manifest);
});
test("zip traversal and unknown executable files are rejected", () => {
  for (const key of ["../evil", "C:/evil", "run.js"]) {
    assert.throws(
      () => readPackage(zipSync({ [key]: strToU8("bad") })),
      /路径/,
    );
  }
});
test("missing assets, broken ZIP and oversize archive are rejected", () => {
  assert.throws(
    () => readPackage(zipSync({ "manifest.json": strToU8("{}") })),
    /缺少/,
  );
  assert.throws(() => readPackage(new Uint8Array([1, 2, 3])));
  assert.throws(
    () => readPackage(new Uint8Array(32 * 1024 * 1024 + 1)),
    /32 MiB/,
  );
});
test("unreachable or conflicting notes are rejected", () => {
  assert.throws(() =>
    readPackage(
      mapPackage(manifest, {
        ...chart,
        notes: [{ ...chart.notes[0], x: 100 }],
      }),
    ),
  );
  assert.throws(
    () =>
      readPackage(
        mapPackage(manifest, {
          ...chart,
          notes: [chart.notes[0], { ...chart.notes[1], time: 1550 }],
        }),
      ),
    /冲突/,
  );
});

test("duration must include the final miss event, not just the hit window", () => {
  assert.throws(
    () => readPackage(mapPackage(manifest, { ...chart, duration: 2640 })),
    /长按时长/,
  );
  assert.doesNotThrow(() =>
    readPackage(mapPackage(manifest, { ...chart, duration: 2641 })),
  );
});
test("published packages are immutable; ranking state is mutable", () => {
  const dir = mkdtempSync(join(tmpdir(), "mr-package-"));
  const store = new Store(dir);
  try {
    const bytes = mapPackage();
    const id = store.publish(bytes, true);
    assert.equal(store.publish(bytes, true), id);
    assert.throws(
      () => store.publish(mapPackage({ ...manifest, title: "Changed" })),
      /不能覆盖/,
    );
    store.run("UPDATE maps SET ranked=0 WHERE id=?", id);
    assert.equal(store.one("SELECT ranked FROM maps WHERE id=?", id).ranked, 0);
  } finally {
    store.close();
    rmSync(dir, { recursive: true, force: true });
  }
});
