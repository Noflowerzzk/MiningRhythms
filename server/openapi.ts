const json = (schema: object) => ({ "application/json": { schema } });
const string = { type: "string" };
const response = { description: "成功", content: json({ type: "object" }) };
const query = (name: string) => ({ name, in: "query", schema: string });
const path = (name: string) => ({
  name,
  in: "path",
  required: true,
  schema: string,
});
const get = (summary: string, parameters: object[] = []) => ({
  get: {
    summary,
    parameters,
    responses: { 200: response, 404: { description: "资源不存在" } },
  },
});
const post = (summary: string, schema: object, auth = false) => ({
  post: {
    summary,
    ...(auth ? { security: [{ bearerAuth: [] }] } : {}),
    requestBody: { required: true, content: json(schema) },
    responses: {
      200: response,
      202: { description: "成绩等待验证" },
      400: { description: "参数错误" },
      401: { description: "正版认证无效或令牌过期" },
      409: { description: "版本或提交冲突" },
    },
  },
});
const object = (properties: object, required: string[]) => ({
  type: "object",
  properties,
  required,
  additionalProperties: false,
});
export const openapi = {
  openapi: "3.1.0",
  info: {
    title: "MiningRhythms API",
    version: "0.1.0",
    description:
      "首版公开读取接口与正版模组成绩接口。时间为毫秒，UUID 为无横线小写字符串。",
  },
  servers: [{ url: "/" }],
  components: {
    securitySchemes: { bearerAuth: { type: "http", scheme: "bearer" } },
    schemas: {
      Replay: object(
        {
          schemaVersion: { type: "integer", enum: [1, 2, 3, 4, 5] },
          ruleset: { const: "mining-v1" },
          endTime: { type: "integer", minimum: 0, maximum: 610000 },
          offset: { type: "integer", minimum: -500, maximum: 500 },
          paused: { type: "boolean" },
          assisted: { type: "boolean" },
          frames: {
            type: "array",
            maxItems: 75000,
            items: object(
              {
                t: { type: "integer", minimum: 0 },
                x: { type: "number" },
                y: { type: "number" },
                z: { type: "number", description: "版本 2 必填；x/y/z 为单位视线向量" },
                ox: { type: "number", description: "版本 3 必填：眼睛位置减 (0.5,65,0.5) 的 X" },
                oy: { type: "number", description: "版本 3 必填：相对眼高" },
                oz: { type: "number", description: "版本 3 必填：相对 Z" },
                down: { type: "boolean" },
              },
              ["t", "x", "y", "down"],
            ),
          },
        },
        [
          "schemaVersion",
          "ruleset",
          "endTime",
          "offset",
          "paused",
          "assisted",
          "frames",
        ],
      ),
    },
  },
  paths: {
    "/api/v1/health": get("服务健康"),
    "/api/v1/stats": get("平台统计"),
    "/api/v1/releases": get("客户端下载状态"),
    "/api/v1/beatmaps": get("谱面库", [
      query("q"),
      query("status"),
      query("sort"),
    ]),
    "/api/v1/beatmaps/{id}": get("谱面详情和最佳成绩", [path("id")]),
    "/api/v1/beatmaps/{id}/download": {
      get: {
        summary: "下载 .mrmap 谱面包",
        parameters: [path("id")],
        responses: {
          200: {
            description: "ZIP 格式谱面包",
            content: {
              "application/zip": {
                schema: { type: "string", format: "binary" },
              },
            },
          },
        },
      },
    },
    "/api/v1/beatmaps/{id}/audio": {
      get: {
        summary: "试听原创音频",
        parameters: [path("id")],
        responses: {
          200: {
            description: "OGG Vorbis 音频",
            content: {
              "audio/ogg": { schema: { type: "string", format: "binary" } },
            },
          },
        },
      },
    },
    "/api/v1/players": get("按玩家名称或 UUID 搜索", [query("q")]),
    "/api/v1/players/{uuid}": get("玩家资料、最佳和近期成绩", [path("uuid")]),
    "/api/v1/rankings": get("排名谱面最佳分数累计榜"),
    "/api/v1/scores/{id}": get("成绩与验证状态", [path("id")]),
    "/api/v1/auth/challenges": post(
      "请求正版认证挑战",
      object(
        { username: { type: "string", pattern: "^[A-Za-z0-9_]{1,16}$" } },
        ["username"],
      ),
    ),
    "/api/v1/auth/exchange": post(
      "客户端完成 Mojang join 后兑换平台令牌",
      object({ challengeId: { type: "string", format: "uuid" } }, [
        "challengeId",
      ]),
    ),
    "/api/v1/sessions": post(
      "开始一局在线游玩",
      object({ mapId: string, hash: string, ruleset: { const: "mining-v1" } }, [
        "mapId",
        "hash",
        "ruleset",
      ]),
      true,
    ),
    "/api/v1/scores": post(
      "幂等提交会话回放；服务端重算成绩",
      object(
        {
          sessionId: { type: "string", format: "uuid" },
          replay: { $ref: "#/components/schemas/Replay" },
        },
        ["sessionId", "replay"],
      ),
      true,
    ),
  },
};
