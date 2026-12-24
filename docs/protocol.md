# 首版协议与扩展边界

## 路径滑条扩展（2026-10-14）

chart/replay 格式 5 使用格式 4 的坐标/射线范围及玩家眼睛位置，并增加 `type:"slider"`。`path` 必填：`points:[{x,z},...]`（2–128 个，沿 osu 像素弧长等间距采样）、`spans`（1–10000）、`spanDuration`（有限正毫秒，可为小数）。`endTime` 仍为整数；允许裁短后的 endTime 小于完整折返结束时间。首路径点必须与音符 x/z 对应，普通音符不允许带 path。所有路径点遵守平台坐标与出生半径界限。

路径位置由 `(time-start)/spanDuration` 计算当前 span 和正向/反向进度，再线性插值；结束后冻结在实际尾音位置，裁短不改变速度。首点击使用移动位置（开始前冻结在起点）及原时间窗。尾判在 endTime 自动发生：从 start+50 开始每 50 ms 查最近回放帧，帧龄不超过 100 ms，按住且瞄准当前位置才算跟随成功；成功检查点比例 >=98%/90%/75% 对应 Perfect/Great/Good，否则 Miss。首音 Miss 则尾判 Miss。总计两个判定单位，旧 hold 的首尾松开判定保留。

本地转换器 client-3.0.0 发布 manifest 2 / version 2 的包，旧包 immutable。标准管理员转换器 2.0.0 同样生成 chart 5。服务端复算核心支持格式 5，客户端本地包仍不自动上传/发布。TypeScript 的准确率计算运算顺序与 Java 统一，避免 IEEE754 最末位差异。


## 客户端本地谱扩展（2026-10-02）

`.mrlocal` 使用 manifest 2 / chart 4 / replay 4。新增 `local.json`：`audioFile`、`paddingMs`（0–1500）、`sounds`（note ID → head/tail 路径数组及 headVolume/tailVolume）、`skipped`、`shortened`。音频为原始 audio.ogg / audio.mp3 / audio.wav，采样为 `sounds/<sha256>.<wav|ogg|mp3>` 或内置 `default:<bank>-hit<kind>.wav`。自定义采样必须存在且匹配文件名哈希。JSON 时间严格整数，坐标必填且有限，音符 ID 与音效表对应。

本地包压缩上限 128 MiB，解压 256 MiB，单个打击音 2 MiB / 解码不超过 10 秒；最多 256 个不同预载采样。标准 `.mrmap` 仍为 manifest 1、OGG、压缩 32 MiB / 解压 64 MiB。本地包不经公开发布/排名链路。

chart 4 允许 x ±8 / z ±9，y=0，原点半径至少 1.6，射线距离 14 格；chart 2/3 射线距离仍为 10。回放 3/4 记录实际眼睛原点，x/z 安全界限 ±20，移动速度和时间连续性继续验证。判定窗口、分数与生命规则不变。格式不得混用。

服务端 `/api/v1/osu/imports` 和进度查询返回 410；新客户端不调用。标准身份、下载及成绩接口保留。


## 谱面包

### 可移动舞台坐标（版本 3）

新版 chart/replay.schemaVersion 为 3，音符位置沿用版本 2。玩家可以原生行走、跳跃、蹲下；每帧增加必填 ox/oy/oz，表示实际眼睛位置减 `(0.5,65,0.5)`。判定从这个位置向单位视线方向与矿石相交，客户端和服务端使用同一计算。服务器检查位置边界及相邻帧不合理位移；这只是基础回放验证。版本 1/2 仍使用历史固定站位。

移动版矿石统一使用原生展示实体，避免临时实体方块在玩家脚下出现导致顶起/卡位，也保证整数与非整数位置的行为一致。体素平台、玩家碰撞和行走仍是原生 Minecraft 世界。

### 环绕舞台坐标（版本 2）

新发布谱面的 chart.schemaVersion 为 2，清单格式仍为 1。x/z 可为小数，范围 -5…5，y 固定 0，水平半径至少 1.6。矿石底角为 `(x,65,z)`，在平台之上；玩家脚部固定 `(0.5,65,0.5)`，可环绕瞄准。

对应回放 schemaVersion 必须为 2，帧的 x/y/z 为单位视线向量。Java 和 TypeScript 对同一个单位立方体做射线相交验证：相对眼睛垂直范围 -1.62…-0.62，最远 10 格。以下版本 1 坐标说明仅用于兼容历史谱面；历史包不覆盖，判定不改变。

`.mrmap` 为 ZIP，仅允许 `manifest.json`、`chart.json`、`audio.ogg` 和可选 `cover.png` / `cover.jpg`。压缩大小 ≤32 MiB，声明解压总大小 ≤64 MiB，文件数 ≤8。拒绝任意其他文件名，包括绝对路径、目录穿越和脚本。JSON 使用 `shared/schema.ts` 验证；OGG 进行容器签名检查，实际解码能力由播放器确认。

```json
{
  "schemaVersion": 1,
  "id": "my-map",
  "version": 1,
  "title": "My Map",
  "artist": "Music Author",
  "author": "Chart Author",
  "difficulty": "普通",
  "bpm": 120,
  "audio": "audio.ogg",
  "chart": "chart.json",
  "license": "CC0-1.0",
  "source": { "kind": "original" }
}
```

谱面 JSON 包含 `schemaVersion:1`、`ruleset:"mining-v1"`、`duration` 和 `notes`。整数时间统一为音频起点后的毫秒。每个音符有唯一 `id`、`type:tap|hold`、`time`、`x/y/z`、`approach`；hold 另含 `endTime`。首个音符至少在 1500 ms；长按最少 200 ms；相邻音符须在上一音符尾部后至少 160 ms；尾音完整判定窗口必须包含在曲长内。首版不支持同时音符。

坐标为整数格：x 范围 -3…3，y 范围 -2…2，z 范围 3…5。首版原生 Minecraft 地面映射为 `BlockPos(x, 64, z+y)`；y 是谱面行偏移，所有矿块位于地面，不是竖直屏幕。玩家脚部固定 `(0.5,65,0.5)`，站立眼高约 1.62，朝正 Z 方向。

回放 x/y 是原生玩家视线向量 `(dx/dz, dy/dz)`，不是方块 ID。对地面顶面求交：`depth=-1.62/frame.y`，要求 frame.y<0、`abs(frame.x*depth-note.x)<=0.5`、`abs(depth-(note.z+note.y))<=0.5`。朝后或地平线上方不能命中。Java 与 TypeScript 使用同一逻辑。场景生成和方块更新使用原生集成服务器；判定使用音频时钟，不以方块更新的 20 TPS 为时间窗。

谱面 ZIP 的 SHA-256 为下载版本校验值，音频另有存储哈希。发布后同一 `id/version` 不允许内容变更。未来转换器实现 `BeatmapConverter`，输出相同清单、谱面、音频后复用发布验证；`source` 支持 `osu`、`community`、原始 ID、转换器版本，不意味着当前已有转换器。

## 正版身份

1. `POST /api/v1/auth/challenges`，传 `{username}`，获得 `id/serverId/expiresAt`，有效期 2 分钟。
2. 模组使用 Minecraft 自带会话服务，对当前正版 access token、profile UUID 调用 join，serverId 使用本站随机挑战。Minecraft token **仅发送 Mojang，不发送本站**。
3. `POST /api/v1/auth/exchange`，传 `{challengeId}`。本站通过 Mojang `hasJoined` 验证用户名与 UUID，并一次性消耗挑战。
4. 返回 24 小时有效的平台随机 token，后续使用 `Authorization: Bearer …`。数据库只保存平台 token 的 SHA-256。改名时按 UUID 更新显示名称。

验证服务异常时不降级为离线身份。网站所有资料页面公开读取，不设置密码登录。本地测试注入 verifier 仅通过代码测试选项启用，没有 HTTP 开关或环境变量后门。

## 游玩与回放

`POST /api/v1/sessions` 传 `{mapId,hash,ruleset}`。服务端建立 24 小时有效的玩家/谱面绑定会话，数据库预留可空 `room_id`。

`POST /api/v1/scores` 传 `{sessionId,replay}`。会话 ID 即幂等键，同一回放重试返回原成绩，不重复计分；替换回放返回 409。响应 202 表示排队，并通过 `GET /api/v1/scores/:id` 查询结果。

```json
{
  "schemaVersion": 1,
  "ruleset": "mining-v1",
  "endTime": 40000,
  "paused": false,
  "assisted": false,
  "offset": 0,
  "frames": [{ "t": 0, "x": 0, "y": 0, "down": false }]
}
```

上例只说明形状，不是可提交的完整回放。客户端应记录每次按下/松开及准星变化，并至少每 50 ms 记录一次状态；服务端拒绝超过 100 ms 的采样缺口，包括开始和结尾。音频时间先按校准转换为标准谱面时间，再写入 `t`；`offset` 仅记录使用的偏移，不在服务端重复相加。最多 75,000 帧、10 MiB 请求体。时间必须非递减且不大于 `endTime`。

头判消费一次按下事件，长按必须持续瞄准直到松开，偏离立即失去尾判。服务端重算 35/80/140 ms 窗口、10/8/5/0 权重、HP 和连击。完整结束且 HP>0 才视为通关；规则版本为 `mining-v1`。分数为 `floor(10000 × points / (判定总数 × 10))`，准确率为相同分数比例但不取整。

状态：`pending` → `valid` / `unranked` / `rejected`。练习、辅助、未通关或谱面未排名归入 `unranked`；结构或时序验证失败为 `rejected`。验证队列存入 SQLite，重启后继续消费。单进程每 500 ms 消费最多五项；判定在时间排序数据中二分定位窗口，避免每个音符全量扫描帧。

这些校验能发现部分伪造与不一致，但本地客户端仍可制造输入，不能等同于可信反作弊系统。未来正式竞争需要加强客户端版本策略、审计与异常检测。

## 排名

仅 `valid`、谱面当前 ranked、规则版本匹配的成绩可上榜。单谱每玩家只保留榜上最佳条目，按分数降序、最大连击降序、达成时间升序排序。全站按各谱面版本的最佳分数累计；不同版本视为独立谱面，当前规则独立汇总。出现并列总分使用 UUID 排序以保持稳定。不实现或宣传 PP。

撤榜后该谱面立即从累计榜排除。把未排名谱面设为排名不会追认历史 `unranked` 成绩；需要新游玩才获得排名成绩。

## 存储、队列与维护

`BlobStore` 封装哈希资源读写；`VerificationQueue` 封装验证任务；`migrations.ts` 按事务执行版本化 SQLite 迁移。目前为单实例单 worker，迁移到 PostgreSQL/多 worker 时需替换数据库 SQL 和任务租约实现，不能直接启动多个 SQLite 消费进程。

单次回放请求最多 10 MiB，每个正版 UUID 滚动 24 小时最多 100 个新提交；相同会话重试不消耗新额度。哈希文件写入保留至少 100 MiB 磁盘空间；完整备份额外检查 128 MiB 余量。

服务启动 60 秒后生成当日快照，之后每小时检查 UTC 日期，每日一份。快照包含 SQLite 在线一致性备份及引用的不可变资源。备份不自动删除；需定期移出旧备份，避免长期占满小容量磁盘。未完成目录带 `.partial-`，不能用于恢复。
