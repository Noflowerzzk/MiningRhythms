import { createSnapshot, restoreSnapshot } from "./backup.js";
import { Store } from "./store.js";
import { readFileSync, mkdirSync } from "node:fs";
import { resolve } from "node:path";
import { backup } from "node:sqlite";
const [command, arg, flag] = process.argv.slice(2);
if (command === "restore") {
  if (!arg || !flag)
    throw Error("restore <snapshot-directory> <new-data-directory>");
  console.log(restoreSnapshot(arg, flag));
} else {
  const store = new Store();
  try {
    switch (command) {
      case "publish":
        if (!arg) throw Error("需要 .mrmap 路径");
        console.log(store.publish(readFileSync(arg), flag === "--ranked"));
        break;
      case "rank":
      case "unrank":
        if (
          !store.run(
            "UPDATE maps SET ranked=? WHERE id=?",
            command === "rank" ? 1 : 0,
            arg,
          ).changes
        )
          throw Error("谱面不存在");
        console.log("已更新谱面排名状态");
        break;
      case "revoke":
        if (
          !store.run(
            "UPDATE scores SET status='rejected',reason=? WHERE id=?",
            flag || "管理员撤销",
            arg,
          ).changes
        )
          throw Error("成绩不存在");
        console.log("已撤销成绩");
        break;
      case "snapshot":
        console.log(
          await createSnapshot(
            store,
            arg ||
              resolve(store.directory, "backups", `snapshot-${Date.now()}`),
          ),
        );
        break;
      case "backup":
        mkdirSync(resolve("data/backups"), { recursive: true });
        await backup(
          store.db,
          arg || resolve("data/backups", `backup-${Date.now()}.sqlite`),
        );
        console.log("备份完成；还需同时保存 data/blobs");
        break;
      default:
        console.log(
          "publish <file.mrmap> [--ranked] | rank <mapId> | unrank <mapId> | revoke <scoreId> [reason] | backup [path] | snapshot [directory] | restore <snapshot> <new-data-directory>",
        );
    }
  } finally {
    store.close();
  }
}
