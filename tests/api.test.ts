import test from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createApp } from "../server/app.js";
import { Store, sha256 } from "../server/store.js";
import { chart, mapPackage, manifest, perfectReplay } from "./helpers.js";

test("local API: authentication, session, validation, rankings and persistence", async (t) => {
  const dir = mkdtempSync(join(tmpdir(), "mr-api-"));
  let store = new Store(dir);
  const id = store.publish(mapPackage(), true);
  const { app, drain } = await createApp({
    store,
    verifyMinecraft: async (name) =>
      name === "Miner"
        ? { id: "1234567890abcdef1234567890abcdef", name }
        : null,
  });
  const send = (
    method: "GET" | "POST",
    url: string,
    payload?: object,
    token?: string,
  ) =>
    app.inject({
      method,
      url,
      payload,
      headers: token ? { authorization: "Bearer " + token } : {},
    });
  try {
    await t.test(
      "empty data are genuine, API docs and map download available",
      async () => {
        assert.equal((await send("GET", "/api/v1/stats")).json().players, 0);
        assert.equal(
          (await send("GET", "/api/v1/rankings")).json().items.length,
          0,
        );
        assert.equal(
          (await send("GET", "/api/v1/openapi.json")).json().openapi,
          "3.1.0",
        );
        const bytes = await send("GET", `/api/v1/beatmaps/${id}/download`);
        assert.equal(bytes.statusCode, 200);
        assert.equal(bytes.headers["content-type"], "application/zip");
        assert.equal(
          (await send("GET", "/downloads/miningrhythms.jar")).statusCode,
          (await send("GET", "/api/v1/releases")).json().modAvailable
            ? 200
            : 404,
        );
      },
    );
    await t.test("authentication failure cannot be reused", async () => {
      const c = (
        await send("POST", "/api/v1/auth/challenges", { username: "Offline" })
      ).json();
      assert.equal(
        (await send("POST", "/api/v1/auth/exchange", { challengeId: c.id }))
          .statusCode,
        401,
      );
      assert.equal(
        (await send("POST", "/api/v1/auth/exchange", { challengeId: c.id }))
          .statusCode,
        401,
      );
    });
    const challenge = (
      await send("POST", "/api/v1/auth/challenges", { username: "Miner" })
    ).json();
    const login = (
      await send("POST", "/api/v1/auth/exchange", { challengeId: challenge.id })
    ).json();
    const token = login.token;
    const hash = store.one("SELECT hash FROM maps WHERE id=?", id).hash;
    await t.test(
      "one-time authentication and unauthorized session",
      async () => {
        assert.ok(token);
        assert.equal(
          (
            await send("POST", "/api/v1/auth/exchange", {
              challengeId: challenge.id,
            })
          ).statusCode,
          401,
        );
        assert.equal(
          (
            await send("POST", "/api/v1/sessions", {
              mapId: id,
              hash,
              ruleset: "mining-v1",
            })
          ).statusCode,
          401,
        );
        assert.equal(
          (
            await send(
              "POST",
              "/api/v1/sessions",
              { mapId: id, hash: "wrong", ruleset: "mining-v1" },
              token,
            )
          ).statusCode,
          409,
        );
        assert.equal(
          (
            await send(
              "POST",
              "/api/v1/sessions",
              { mapId: id, hash, ruleset: "mining-v2" },
              token,
            )
          ).statusCode,
          400,
        );
      },
    );
    async function session() {
      const res = await send(
        "POST",
        "/api/v1/sessions",
        { mapId: id, hash, ruleset: "mining-v1" },
        token,
      );
      const s = res.json();
      store.run(
        "UPDATE sessions SET created_at=created_at-5000 WHERE id=?",
        s.id,
      );
      return s.id as string;
    }
    const sessionId = await session();
    let scoreId = "";
    await t.test(
      "score queue recomputes from replay; retry is idempotent",
      async () => {
        const payload = {
          sessionId,
          replay: perfectReplay(),
          claimedScore: 999999,
        };
        const submitted = await send("POST", "/api/v1/scores", payload, token);
        assert.equal(submitted.statusCode, 202);
        scoreId = submitted.json().id;
        assert.equal(
          (await send("POST", "/api/v1/scores", payload, token)).json().id,
          scoreId,
        );
        await drain();
        const score = (await send("GET", "/api/v1/scores/" + scoreId)).json();
        assert.equal(score.status, "valid");
        assert.equal(score.result.score, 10000);
        const changed = {
          ...payload,
          replay: { ...payload.replay, offset: 1 },
        };
        assert.equal(
          (await send("POST", "/api/v1/scores", changed, token)).statusCode,
          409,
        );
      },
    );
    await t.test(
      "rankings and profile are derived from real submitted data",
      async () => {
        const rank = (await send("GET", "/api/v1/rankings")).json().items[0];
        assert.equal(rank.points, 10000);
        assert.equal(rank.name, "Miner");
        const players = (await send("GET", "/api/v1/players?q=miner")).json()
          .items;
        assert.equal(players.length, 1);
        const p = (
          await send("GET", "/api/v1/players/" + players[0].uuid)
        ).json();
        assert.equal(p.bestScores.length, 1);
        assert.equal(p.recentScores.length, 1);
        assert.equal(
          (await send("GET", "/api/v1/scores/absent")).statusCode,
          404,
        );
      },
    );
    await t.test("paused and assisted replays remain unranked", async () => {
      for (const change of [{ paused: true }, { assisted: true }]) {
        const s = await session();
        const out = (
          await send(
            "POST",
            "/api/v1/scores",
            { sessionId: s, replay: { ...perfectReplay(), ...change } },
            token,
          )
        ).json();
        await drain();
        assert.equal(
          (await send("GET", "/api/v1/scores/" + out.id)).json().status,
          "unranked",
        );
      }
      assert.equal(
        (await send("GET", "/api/v1/rankings")).json().items[0].points,
        10000,
      );
    });
    await t.test(
      "sparse replay and tampered timestamps are rejected",
      async () => {
        for (const replay of [
          { ...perfectReplay(), frames: [] },
          {
            ...perfectReplay(),
            frames: perfectReplay().frames.map((f, i) => ({
              ...f,
              t: i === 4 ? 1 : f.t,
            })),
          },
        ]) {
          const s = await session();
          const out = (
            await send(
              "POST",
              "/api/v1/scores",
              { sessionId: s, replay },
              token,
            )
          ).json();
          await drain();
          assert.equal(
            (await send("GET", "/api/v1/scores/" + out.id)).json().status,
            "rejected",
          );
        }
      },
    );
    await t.test(
      "stats count latest versions only; zero ranked maps do not break rankings",
      async () => {
        assert.equal((await send("GET", "/api/v1/stats")).json().maps, 1);
        store.publish(
          mapPackage(
            { ...manifest, version: 2 },
            {
              ...chart,
              notes: chart.notes.map((n) => ({
                ...n,
                time: n.time + 1,
                endTime: n.endTime,
              })),
            },
          ),
          true,
        );
        const stats = (await send("GET", "/api/v1/stats")).json();
        assert.equal(stats.maps, 1);
        assert.equal(
          (await send("GET", "/api/v1/beatmaps")).json().items.length,
          1,
        );
        store.run("UPDATE maps SET ranked=0");
        assert.equal(
          (await send("GET", "/api/v1/rankings")).json().items.length,
          0,
        );
        assert.equal(
          (await send("GET", "/api/v1/players")).json().items[0].points,
          0,
        );
        assert.equal(
          (
            await send("GET", "/api/v1/players/" + "1234567890abcdef1234567890abcdef")
          ).json().ranking,
          null,
        );
        store.run("UPDATE maps SET ranked=1");
      },
    );
    await t.test("expired token fails", async () => {
      store.run("UPDATE tokens SET expires=0 WHERE hash=?", sha256(token));
      assert.equal(
        (
          await send(
            "POST",
            "/api/v1/sessions",
            { mapId: id, hash, ruleset: "mining-v1" },
            token,
          )
        ).statusCode,
        401,
      );
    });
    await app.close();
    store.close();
    store = new Store(dir);
    assert.equal(store.one("SELECT COUNT(*) n FROM scores").n, 5);
    assert.equal(
      store.one("SELECT status FROM scores WHERE id=?", scoreId).status,
      "valid",
    );
  } finally {
    await app.close();
    store.close();
    rmSync(dir, { recursive: true, force: true });
  }
});
