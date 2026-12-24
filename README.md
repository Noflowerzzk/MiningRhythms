# MiningRhythms · 音律矿脉

实施进度、已完成项与剩余计划见 [进度与剩余计划](docs/implementation-status.md)。

最新版本支持音符按时间优先显示、可关闭的原版 Glowing 轮廓、浮空引导线与真正沿路径挖掘的 osu! 滑条，也支持原生行走与经验条血量；osu!standard `.osz` 可转换为单击/长按谱面并发布到本地谱面库，见 [osu 转换与分发](docs/osu-conversion.md)。

在模组「导入谱面」粘贴 osu! 链接或拖入 .osz，由客户端获取音乐并转换。无需平台服务、Node 或 FFmpeg，导入后可完全离线游玩。默认打击音为 osu!lazer Argon，优先使用谱面自带采样。平台扩大到 25×25，新转换谱位置间距为旧版的 1.6 倍。

Minecraft 节奏成绩平台。本地首版包含网站、API 与 Fabric 模组。游玩使用**真实 Minecraft 世界、持镐玩家和地面矿石方块**；服务端暂不部署到远程。

## 本地运行

需要 Node.js 22.16+；重新生成原创示例音乐时还需要 `ffmpeg`。

```powershell
npm ci
npm run seed
npm run build
npm start
```

访问 **http://127.0.0.1:18340**。也可在项目根目录运行 `./scripts/start-local.ps1`。

`npm run seed` 生成并发布三首 CC0 原创合成音乐及配套谱面：初光、晶洞回声、深层脉冲。没有导入参考地图的音乐、代码或场景。重复运行不增加谱面版本；修改生成器后应增加谱面版本号，已发布的版本不可覆盖。

前端开发：一个终端运行 `npm run dev`，另一个运行 `npm run dev:web`，使用 Vite 打印的本地地址。API 默认仅监听回环地址，不会暴露到局域网；`HOST`、`PORT`、`DATA_DIR` 可通过环境变量设置。

## 当前可用

- 中文响应式首页；原创 CSS 方块矿脉视觉，无外部字体或图像依赖。
- 谱面搜索、排名状态筛选、排序、详情、音符时间线、真实 OGG 试听和 `.mrmap` 下载。
- 玩家搜索与资料、最佳和近期成绩、成绩详情、谱面榜及全站榜。
- SQLite WAL 持久化、内容哈希文件存储、不可变谱面版本、发布/撤榜/撤销成绩管理命令。
- 正版挑战认证、游玩会话、幂等回放上传、持久化验证队列和服务端判定重算接口。
- `/api/v1/openapi.json`、`/api/v1/health`；错误提示、重试和真实空状态。
- Fabric 1.21.11 模组：原生独立练习世界、选曲、在线下载/本地导入、音频校准、单击/长按、结算、本地记录及断线重试。
- Java / TypeScript 一致判定；每日 SQLite 与引用资源快照、安全恢复到新目录。

**仍待验收**：真实正版启动器账号的 Mojang 认证 → 人工游玩 → 正式上榜完整闭环。已执行的开发客户端真实世界自动演示使用辅助标记和隔离 API 测试身份，不代表此项通过。远端部署和 TLS 按要求暂缓。对战、在线制谱尚未实现。

## 安装模组

从 [本地下载页](http://127.0.0.1:18340/download) 下载 `artifacts/miningrhythms.jar`，放到 Fabric 1.21.11 实例的 `mods` 文件夹，用 Java 21 启动。标题界面点击 **MiningRhythms**，在线选择谱面、粘贴 osu! 链接或拖入 `.osz` / `.mrmap`。默认服务地址为 `http://127.0.0.1:18340`。

金矿单击，路径滑条按住并跟随移动绿宝石矿，尾音自动结算；普通固定长按仍需松开尾音。鼠标使用 Minecraft 原生视角，Esc 暂停。独立练习存档与现有生存存档隔离。详见 [模组安装与构建](docs/mod.md)。

本地初始数据只有三张真实示例谱面，不注入虚构玩家、成绩或排行榜。浏览器测试中的测试玩家仅在浏览器路由模拟中出现，不写入数据库。

## 工程结构

| 目录         | 用途                                              |
| ------------ | ------------------------------------------------- |
| `mod/`       | Fabric 客户端、原生世界玩法、Java 判定与测试      |
| `web/`       | React 页面、响应式样式及 CSS 图形                 |
| `server/`    | Fastify、SQLite、正版身份接口、成绩队列、管理命令 |
| `shared/`    | Zod 谱面/回放格式、版本化判定核心、转换器扩展接口 |
| `scripts/`   | 原创音频与示例谱面生成、本地启动                  |
| `tests/`     | 判定、谱面验证、API 集成与浏览器测试              |
| `data/`      | 本地 SQLite、音频/谱面/回放内容哈希存储，忽略提交 |
| `artifacts/` | 可安装 JAR、谱面包、音频、截图与验收报告          |

## 测试

```powershell
npm test
npm run build
./mod/gradlew.bat -p mod build publishLocal
npx playwright install chromium
npm run test:browser
```

已有 Microsoft Edge 时可以免下载测试浏览器：

```powershell
$env:PLAYWRIGHT_CHANNEL = 'msedge'
npm run test:browser
```

浏览器测试会自动启动本地已构建服务，或复用正在运行的实例；应对开发用样本数据库运行。测试下载会真实增加该数据库下载计数。API 测试在独立临时数据库中执行，不改动本地玩家数据。

## 谱面管理与备份

```powershell
npm run admin -- publish ./artifacts/maps/first-light.mrmap --ranked
npm run admin -- unrank first-light-v1
npm run admin -- rank first-light-v1
npm run admin -- revoke <score-id> "管理员撤销原因"
npm run admin -- snapshot
npm run admin -- restore ./data/backups/<snapshot> ./data-restored
```

服务启动 60 秒后生成当日一致性快照，随后每小时检查，每个 UTC 日期一份。`snapshot` 命令也可立即备份；包含 SQLite、引用的谱面/音频/回放。恢复会验证数据库完整性及资源 SHA-256，只写入不存在的新目录，不覆盖当前数据。恢复后先停止服务，设置 `DATA_DIR` 为新目录再启动。

备份不自动删除，需定期归档旧快照。配置和发布产物请同时保留 `compose.yaml`、实际部署的环境配置、`dist/` 与模组 JAR；数据库快照本身不包含这些发布文件。

## 之后再部署

`Dockerfile` 和 `compose.yaml` 已准备，**没有运行远端部署、scp、Nginx 修改或证书申请**。正式目标仍为 `rhythm.noflowerzzk.cn`，目录 `/home/ubuntu/MiningRhythmsServer`。

收到后续部署指令后，先重新检查服务器健康、磁盘和端口，再上传源码/锁文件/`dist` 及备份后的数据。Compose 将端口绑定 `127.0.0.1:18340`，通过已有 Nginx 新增独立站点；不能停止其他服务来抢占端口。容器限制为 384 MiB，日志轮转 10 MiB × 3。Node 运行时放在容器内，不升级主机 Node。

当前后端是单实例本地首版：SQLite 和文件存储可以通过存储边界迁移；公开列表暂有上限（榜单与玩家结果 100 条、近期成绩 100 条），大规模上线前需要数据库侧榜单聚合、分页、独立任务进程、容量监控及保留策略。本地每日备份已实现；证书和远端发布回滚在实际部署时验收。

详细协议见 [docs/protocol.md](docs/protocol.md)，本轮验证见 [docs/verification.md](docs/verification.md)。
