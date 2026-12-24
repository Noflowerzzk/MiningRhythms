import { createApp } from "./app.js";
import { scheduleDailyBackup } from "./backup.js";
import { Store } from "./store.js";
const store = new Store();
const { app } = await createApp({ logger: true, store });
const stopBackups = scheduleDailyBackup(store, (e) =>
  app.log.error(e, "Daily backup failed"),
);
app.addHook("onClose", async () => {
  await stopBackups();
  store.close();
});
await app.listen({
  host: process.env.HOST || "127.0.0.1",
  port: Number(process.env.PORT || 18340),
});
for (const signal of ["SIGINT", "SIGTERM"])
  process.on(signal, () => {
    app.close().then(() => process.exit(0));
  });
