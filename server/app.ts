import { SqliteVerificationQueue, type VerificationQueue } from "./queue.js";
import Fastify, { type FastifyRequest } from "fastify";
import rateLimit from "@fastify/rate-limit";
import fastifyStatic from "@fastify/static";
import { randomBytes, randomUUID } from "node:crypto";
import { existsSync, createReadStream } from "node:fs";
import { resolve } from "node:path";
import { z, ZodError } from "zod";
import { Store, sha256 } from "./store.js";
import { replaySchema, RULESET } from "../shared/schema.js";
import { judge } from "../shared/judge.js";
import { openapi } from "./openapi.js";

type Options = {
  store?: Store;
  logger?: boolean;
  verifyMinecraft?: (
    name: string,
    serverId: string,
  ) => Promise<{ id: string; name: string } | null>;
  staticRoot?: string;
  queue?: VerificationQueue;
};
const fail = (statusCode: number, message: string) =>
  Object.assign(new Error(message), { statusCode });
const sortScores = (a: any, b: any) =>
  b.result.score - a.result.score ||
  b.result.maxCombo - a.result.maxCombo ||
  a.createdAt - b.createdAt ||
  a.id.localeCompare(b.id);
export async function createApp(options: Options = {}) {
  const store = options.store ?? new Store();
  const queue = options.queue ?? new SqliteVerificationQueue(store);
  const app = Fastify({
    logger: options.logger ?? false,
    bodyLimit: 10 * 1024 * 1024,
    trustProxy: "127.0.0.1",
  });
  await app.register(rateLimit, { max: 180, timeWindow: "1 minute" });
  app.post("/api/v1/osu/imports",async(_req,reply)=>reply.code(410).send({error:"谱面转换已移至客户端，请更新模组后在「导入谱面」粘贴链接"}));
  app.get("/api/v1/osu/imports/:id",async(_req,reply)=>reply.code(410).send({error:"谱面转换已移至客户端"}));
  app.addHook("onSend", async (req, reply) => {
    reply.header("X-Content-Type-Options", "nosniff");
    reply.header("Referrer-Policy", "same-origin");
    reply.header("X-Frame-Options", "DENY");
    if (!req.url.startsWith("/api/"))
      reply.header(
        "Content-Security-Policy",
        "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; media-src 'self'; connect-src 'self'; frame-ancestors 'none'",
      );
  });
  app.setErrorHandler((error, req, reply) => {
    const status =
      error instanceof ZodError ? 400 : (error as any).statusCode || 500;
    if (status >= 500) req.log.error(error);
    reply.code(status).send({
      error:
        status >= 500 ? "服务暂时不可用，请稍后重试" : (error as Error).message,
    });
  });
  function identity(req: FastifyRequest) {
    const token = req.headers.authorization?.replace(/^Bearer /, "");
    if (!token) throw fail(401, "请先使用正版 Minecraft 客户端认证");
    const row = store.one(
      "SELECT uuid FROM tokens WHERE hash=? AND expires>?",
      sha256(token),
      Date.now(),
    );
    if (!row) throw fail(401, "登录已过期，请重新认证");
    return row.uuid as string;
  }
  function mapRow(id: string) {
    const row = store.one("SELECT * FROM maps WHERE id=?", id);
    if (!row) throw fail(404, "谱面不存在");
    return row;
  }
  const scoreView = (r: any) => ({
    id: r.id,
    player: { uuid: r.uuid, name: r.name },
    mapId: r.map_id,
    mapTitle: JSON.parse(r.manifest).title,
    status: r.status,
    result: r.result ? JSON.parse(r.result) : null,
    reason: r.reason,
    createdAt: r.created_at,
    ruleset: r.ruleset,
  });
  function bestScores(mapId?: string) {
    const rows = store
      .all(
        `SELECT s.*,p.name,m.manifest FROM scores s JOIN players p ON p.uuid=s.uuid JOIN maps m ON m.id=s.map_id WHERE s.status='valid' AND m.ranked=1 AND s.ruleset=? ${mapId ? "AND s.map_id=?" : ""}`,
        RULESET,
        ...(mapId ? [mapId] : []),
      )
      .map(scoreView)
      .sort(sortScores);
    const keys = new Set<string>();
    return rows.filter((r) => {
      const k = r.player.uuid + ":" + r.mapId;
      if (keys.has(k)) return false;
      keys.add(k);
      return true;
    });
  }
  function rankings() {
    const people = new Map<string, any>();
    for (const s of bestScores()) {
      const p = people.get(s.player.uuid) ?? {
        ...s.player,
        points: 0,
        rankedMaps: 0,
        totalAccuracy: 0,
      };
      p.points += s.result.score;
      p.rankedMaps++;
      p.totalAccuracy += s.result.accuracy;
      people.set(p.uuid, p);
    }
    return [...people.values()]
      .sort((a, b) => b.points - a.points || a.uuid.localeCompare(b.uuid))
      .map((p, i) => ({
        ...p,
        rank: i + 1,
        accuracy: p.rankedMaps ? p.totalAccuracy / p.rankedMaps : 0,
      }));
  }
  app.get("/api/v1/health", async () => ({
    status: "ok",
    version: "0.1.0",
    database: store.one("SELECT 1 ok").ok === 1,
  }));
  app.get("/api/v1/openapi.json", async () => openapi);
  app.get("/api/v1/stats", async () => ({
    maps: store.one(
      "SELECT COUNT(*) n FROM maps m WHERE version=(SELECT MAX(version) FROM maps newer WHERE newer.slug=m.slug)",
    ).n,
    players: store.one("SELECT COUNT(*) n FROM players").n,
    plays: store.one("SELECT COUNT(*) n FROM scores").n,
    downloads: store.one("SELECT COALESCE(SUM(downloads),0) n FROM maps").n,
    ruleset: RULESET,
  }));
  app.get("/api/v1/releases", async () => ({
    version: "0.1.0",
    minecraft: "1.21.11",
    loader: "Fabric",
    java: 21,
    modAvailable: existsSync(resolve("artifacts/miningrhythms.jar")),
    modUrl: existsSync(resolve("artifacts/miningrhythms.jar"))
      ? "/downloads/miningrhythms.jar"
      : null,
    status: existsSync(resolve("artifacts/miningrhythms.jar"))
      ? "local-alpha"
      : "website-preview",
  }));
  app.get("/api/v1/beatmaps", async (req) => {
    const {
      q = "",
      status = "all",
      sort = "newest",
    } = z
      .object({
        q: z.string().max(120).optional(),
        status: z.enum(["all", "ranked", "unranked"]).optional(),
        sort: z.enum(["newest", "popular", "title"]).optional(),
      })
      .parse(req.query);
    let maps = store
      .all("SELECT * FROM maps m WHERE version=(SELECT MAX(version) FROM maps newer WHERE newer.slug=m.slug) ORDER BY created_at DESC")
      .map((r) => store.map(r))
      .filter(
        (r) =>
          `${r.title} ${r.artist} ${r.author}`
            .toLowerCase()
            .includes(q.toLowerCase()) &&
          (status === "all" || r.ranked === (status === "ranked")),
      );
    maps.sort((a, b) =>
      sort === "popular"
        ? b.downloads - a.downloads
        : sort === "title"
          ? a.title.localeCompare(b.title)
          : b.createdAt - a.createdAt,
    );
    return { items: maps };
  });
  app.get<{ Params: { id: string } }>("/api/v1/beatmaps/:id", async (req) => {
    const row = mapRow(req.params.id);
    return {
      ...store.map(row),
      leaderboard: bestScores(row.id).slice(0, 100),
      preview: JSON.parse(row.chart).notes.slice(0, 100),
    };
  });
  app.get<{ Params: { id: string } }>(
    "/api/v1/beatmaps/:id/download",
    async (req, reply) => {
      const row = mapRow(req.params.id);
      store.run("UPDATE maps SET downloads=downloads+1 WHERE id=?", row.id);
      return reply
        .header("Content-Disposition", `attachment; filename="${row.id}.mrmap"`)
        .type("application/zip")
        .send(store.blobs.get(row.hash));
    },
  );
  app.get<{ Params: { id: string } }>(
    "/api/v1/beatmaps/:id/audio",
    async (req, reply) => {
      const row = mapRow(req.params.id);
      return reply
        .header("Cache-Control", "public, max-age=86400, immutable")
        .type("audio/ogg")
        .send(store.blobs.get(row.audio_hash));
    },
  );
  app.get("/api/v1/rankings", async () => ({
    items: rankings().slice(0, 100),
    ruleset: RULESET,
  }));
  app.get("/api/v1/players", async (req) => {
    const { q = "" } = z
      .object({ q: z.string().max(36).optional() })
      .parse(req.query);
    const ranks = rankings();
    return {
      items: store
        .all(
          "SELECT * FROM players WHERE instr(lower(name),lower(?))>0 OR uuid=? ORDER BY last_seen DESC LIMIT 100",
          q,
          q.replaceAll("-", "").toLowerCase(),
        )
        .map((p) => ({
          uuid: p.uuid,
          name: p.name,
          joinedAt: p.joined_at,
          rank: ranks.find((r) => r.uuid === p.uuid)?.rank ?? null,
          points: ranks.find((r) => r.uuid === p.uuid)?.points ?? 0,
        })),
    };
  });
  app.get<{ Params: { uuid: string } }>(
    "/api/v1/players/:uuid",
    async (req) => {
      const p = store.one(
        "SELECT * FROM players WHERE uuid=?",
        req.params.uuid,
      );
      if (!p) throw fail(404, "玩家不存在");
      const scores = store
        .all(
          "SELECT s.*,p.name,m.manifest FROM scores s JOIN players p ON p.uuid=s.uuid JOIN maps m ON m.id=s.map_id WHERE s.uuid=? ORDER BY s.created_at DESC LIMIT 100",
          p.uuid,
        )
        .map(scoreView);
      const best = bestScores().filter((s) => s.player.uuid === p.uuid);
      return {
        uuid: p.uuid,
        name: p.name,
        joinedAt: p.joined_at,
        lastSeen: p.last_seen,
        ranking: rankings().find((r) => r.uuid === p.uuid) ?? null,
        playCount: store.one(
          "SELECT COUNT(*) n FROM scores WHERE uuid=?",
          p.uuid,
        ).n,
        bestScores: best,
        recentScores: scores,
      };
    },
  );
  app.get<{ Params: { id: string } }>("/api/v1/scores/:id", async (req) => {
    const row = store.one(
      "SELECT s.*,p.name,m.manifest FROM scores s JOIN players p ON p.uuid=s.uuid JOIN maps m ON m.id=s.map_id WHERE s.id=?",
      req.params.id,
    );
    if (!row) throw fail(404, "成绩不存在");
    return scoreView(row);
  });
  app.post(
    "/api/v1/auth/challenges",
    { config: { rateLimit: { max: 10, timeWindow: "1 minute" } } },
    async (req) => {
      const { username } = z
        .object({ username: z.string().regex(/^[A-Za-z0-9_]{1,16}$/) })
        .parse(req.body);
      const id = randomUUID(),
        serverId = randomBytes(20).toString("hex"),
        expires = Date.now() + 120000;
      store.run("DELETE FROM challenges WHERE expires<?", Date.now());
      store.run(
        "INSERT INTO challenges VALUES(?,?,?,?)",
        id,
        username,
        serverId,
        expires,
      );
      return { id, serverId, expiresAt: expires };
    },
  );
  app.post(
    "/api/v1/auth/exchange",
    { config: { rateLimit: { max: 10, timeWindow: "1 minute" } } },
    async (req) => {
      const { challengeId } = z
        .object({ challengeId: z.string().uuid() })
        .parse(req.body);
      const c = store.transaction(() => {
        const row = store.one(
          "SELECT * FROM challenges WHERE id=? AND expires>?",
          challengeId,
          Date.now(),
        );
        if (row) store.run("DELETE FROM challenges WHERE id=?", challengeId);
        return row;
      });
      if (!c) throw fail(401, "认证挑战已过期或已使用");
      const verify =
        options.verifyMinecraft ??
        (async (name, serverId) => {
          const response = await fetch(
            `https://sessionserver.mojang.com/session/minecraft/hasJoined?username=${encodeURIComponent(name)}&serverId=${serverId}`,
            { signal: AbortSignal.timeout(8000) },
          );
          return response.status === 200
            ? ((await response.json()) as { id: string; name: string })
            : null;
        });
      const profile = await verify(c.username, c.server_id);
      if (
        !profile ||
        !/^[a-f0-9]{32}$/i.test(profile.id) ||
        profile.name.toLowerCase() !== c.username.toLowerCase()
      )
        throw fail(401, "无法验证正版 Minecraft 登录身份");
      const now = Date.now(),
        token = randomBytes(32).toString("hex");
      store.run(
        "INSERT INTO players VALUES(?,?,?,?) ON CONFLICT(uuid) DO UPDATE SET name=excluded.name,last_seen=excluded.last_seen",
        profile.id.toLowerCase(),
        profile.name,
        now,
        now,
      );
      store.run("DELETE FROM tokens WHERE expires<?", now);
      store.run(
        "INSERT INTO tokens VALUES(?,?,?)",
        sha256(token),
        profile.id.toLowerCase(),
        now + 86400000,
      );
      return {
        token,
        expiresAt: now + 86400000,
        player: { uuid: profile.id.toLowerCase(), name: profile.name },
      };
    },
  );
  app.post("/api/v1/sessions", async (req) => {
    const uuid = identity(req);
    const { mapId, hash, ruleset } = z
      .object({
        mapId: z.string(),
        hash: z.string(),
        ruleset: z.literal(RULESET),
      })
      .parse(req.body);
    const row = mapRow(mapId);
    if (row.hash !== hash) throw fail(409, "谱面版本不匹配，请重新下载");
    const id = randomUUID(),
      now = Date.now();
    store.run(
      "INSERT INTO sessions VALUES(?,?,?,?,?,?,NULL)",
      id,
      uuid,
      mapId,
      ruleset,
      now,
      now + 86400000,
    );
    return { id, expiresAt: now + 86400000, ruleset };
  });
  app.post("/api/v1/scores", async (req, reply) => {
    const uuid = identity(req);
    const { sessionId, replay } = z
      .object({ sessionId: z.string().uuid(), replay: replaySchema })
      .parse(req.body);
    const s = store.one(
      "SELECT * FROM sessions WHERE id=? AND uuid=?",
      sessionId,
      uuid,
    );
    if (!s) throw fail(404, "游玩会话不存在");
    const bytes = Buffer.from(JSON.stringify(replay)),
      hash = sha256(bytes);
    const previous = store.one(
      "SELECT id,replay_hash,status FROM scores WHERE session_id=?",
      sessionId,
    );
    if (previous) {
      if (previous.replay_hash !== hash)
        throw fail(409, "此会话已提交不同回放");
      return { id: previous.id, status: previous.status };
    }
    if (s.expires < Date.now()) throw fail(410, "游玩会话已过期");
    if (Date.now() - s.created_at + 2000 < replay.endTime)
      throw fail(400, "游玩时长与会话不符");
    if (
      store.one(
        "SELECT COUNT(*) n FROM scores WHERE uuid=? AND created_at>?",
        uuid,
        Date.now() - 86400000,
      ).n >= 100
    )
      throw fail(429, "今日上传额度已用完，请稍后重试");
    store.blobs.put(bytes);
    const id = randomUUID();
    store.transaction(() => {
      store.run(
        "INSERT INTO scores VALUES(?,?,?,?,?,?,NULL,?,NULL,?)",
        id,
        s.id,
        uuid,
        s.map_id,
        RULESET,
        "pending",
        hash,
        Date.now(),
      );
      queue.enqueue(id);
    });
    reply.code(202);
    return { id, status: "pending" };
  });
  async function drain() {
    for (const job of queue.pending(5)) {
      const score = store.one("SELECT * FROM scores WHERE id=?", job.scoreId);
      try {
        const replay = replaySchema.parse(
          JSON.parse(store.blobs.get(score.replay_hash).toString()),
        );
        const row = mapRow(score.map_id),
          chart = JSON.parse(row.chart);
        if (replay.endTime > chart.duration + 1000)
          throw Error("回放超出谱面时长");
        if (
          replay.endTime > 0 &&
          (!replay.frames.length ||
            replay.frames[0].t > 100 ||
            replay.endTime - replay.frames.at(-1)!.t > 100 ||
            replay.frames.some(
              (f, i) => i > 0 && f.t - replay.frames[i - 1].t > 100,
            ))
        )
          throw Error("回放缺少连续输入采样");
        const result = judge(chart, replay);
        const status =
          replay.paused || replay.assisted || !row.ranked || !result.passed
            ? "unranked"
            : "valid";
        store.run(
          "UPDATE scores SET status=?,result=? WHERE id=?",
          status,
          JSON.stringify(result),
          score.id,
        );
      } catch (e) {
        store.run(
          "UPDATE scores SET status=?,reason=? WHERE id=?",
          "rejected",
          (e as Error).message,
          score.id,
        );
      }
      queue.complete(job.id);
    }
  }
  const timer = setInterval(() => {
    drain().catch((e) => app.log.error(e));
  }, 500);
  timer.unref();
  app.addHook("onClose", async () => {
      clearInterval(timer);
    if (!options.store) store.close();
  });
  const staticRoot = options.staticRoot ?? resolve("dist/web");
  if (existsSync(staticRoot)) {
    await app.register(fastifyStatic, { root: staticRoot });
    app.setNotFoundHandler((req, reply) =>
      req.url.startsWith("/api/") || req.url.startsWith("/downloads/")
        ? reply.code(404).send({ error: "未找到资源" })
        : reply.type("text/html").sendFile("index.html"),
    );
  }
  app.get("/downloads/miningrhythms.jar", async (req, reply) => {
    const path = resolve("artifacts/miningrhythms.jar");
    if (!existsSync(path)) throw fail(404, "模组尚未发布");
    return reply
      .header("Content-Disposition", 'attachment; filename="miningrhythms.jar"')
      .type("application/java-archive")
      .send(createReadStream(path));
  });
  return { app, store, drain };
}
