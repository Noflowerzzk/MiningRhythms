import { randomUUID } from "node:crypto";
import type { Store } from "./store.js";
export interface VerificationJob {
  id: string;
  scoreId: string;
}
/** Single-worker queue; a future distributed implementation must claim jobs with leases. */
export interface VerificationQueue {
  enqueue(scoreId: string): void;
  pending(limit: number): VerificationJob[];
  complete(id: string): void;
}
export class SqliteVerificationQueue implements VerificationQueue {
  constructor(private store: Store) {}
  enqueue(scoreId: string) {
    this.store.run(
      "INSERT INTO jobs VALUES(?,?,0,?)",
      randomUUID(),
      scoreId,
      Date.now(),
    );
  }
  pending(limit: number) {
    return this.store.all(
      "SELECT id,score_id AS scoreId FROM jobs ORDER BY created_at LIMIT ?",
      limit,
    );
  }
  complete(id: string) {
    this.store.run("DELETE FROM jobs WHERE id=?", id);
  }
}
