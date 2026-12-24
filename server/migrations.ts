import type { DatabaseSync } from "node:sqlite";
export interface Migration {
  version: number;
  sql: string;
}
export const migrations: readonly Migration[] = [
  {
    version: 1,
    sql: ` CREATE TABLE IF NOT EXISTS maps(id TEXT PRIMARY KEY,slug TEXT NOT NULL,version INTEGER NOT NULL,hash TEXT NOT NULL UNIQUE,audio_hash TEXT NOT NULL,manifest TEXT NOT NULL,chart TEXT NOT NULL,ranked INTEGER NOT NULL DEFAULT 0,downloads INTEGER NOT NULL DEFAULT 0,created_at INTEGER NOT NULL,UNIQUE(slug,version));
 CREATE TABLE IF NOT EXISTS players(uuid TEXT PRIMARY KEY,name TEXT NOT NULL,joined_at INTEGER NOT NULL,last_seen INTEGER NOT NULL);
 CREATE TABLE IF NOT EXISTS challenges(id TEXT PRIMARY KEY,username TEXT NOT NULL,server_id TEXT NOT NULL,expires INTEGER NOT NULL);
 CREATE TABLE IF NOT EXISTS tokens(hash TEXT PRIMARY KEY,uuid TEXT NOT NULL REFERENCES players(uuid),expires INTEGER NOT NULL);
 CREATE TABLE IF NOT EXISTS sessions(id TEXT PRIMARY KEY,uuid TEXT NOT NULL REFERENCES players(uuid),map_id TEXT NOT NULL REFERENCES maps(id),ruleset TEXT NOT NULL,created_at INTEGER NOT NULL,expires INTEGER NOT NULL,room_id TEXT);
 CREATE TABLE IF NOT EXISTS scores(id TEXT PRIMARY KEY,session_id TEXT UNIQUE NOT NULL REFERENCES sessions(id),uuid TEXT NOT NULL REFERENCES players(uuid),map_id TEXT NOT NULL REFERENCES maps(id),ruleset TEXT NOT NULL,status TEXT NOT NULL,result TEXT,replay_hash TEXT NOT NULL,reason TEXT,created_at INTEGER NOT NULL);
 CREATE INDEX IF NOT EXISTS scores_map ON scores(map_id,status,created_at);
 CREATE INDEX IF NOT EXISTS scores_player ON scores(uuid,created_at);
 CREATE TABLE IF NOT EXISTS jobs(id TEXT PRIMARY KEY,score_id TEXT NOT NULL REFERENCES scores(id),attempts INTEGER NOT NULL DEFAULT 0,created_at INTEGER NOT NULL);
`,
  },
];
export function migrate(db: DatabaseSync) {
  db.exec(
    "CREATE TABLE IF NOT EXISTS migrations(version INTEGER PRIMARY KEY,applied_at INTEGER NOT NULL)",
  );
  for (const migration of migrations) {
    if (
      db
        .prepare("SELECT version FROM migrations WHERE version=?")
        .get(migration.version)
    )
      continue;
    db.exec("BEGIN IMMEDIATE");
    try {
      db.exec(migration.sql);
      db.prepare("INSERT INTO migrations VALUES(?,?)").run(
        migration.version,
        Date.now(),
      );
      db.exec("COMMIT");
    } catch (error) {
      db.exec("ROLLBACK");
      throw error;
    }
  }
}
