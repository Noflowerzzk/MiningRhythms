# 本地验证记录

## 2026-10-14 去掉文字返回标签、加入点击反馈

- 返回提示只显示金色双箭头、端点框与转向符号；源码 StageScene 不再含返回描述或次数字符串。已查看真实截图 `artifacts/return-symbol-only.png`。
- 矿石首击约 45 ms 缩至 84%，随后小幅回弹，190 ms 恢复；普通点击/尾击生成约 140 ms 的淡出残影。碎屑伴随两枚小亮点，亮点最多 8 ticks（约 0.4 秒）。Miss 不触发成功动画，缩放不修改判定范围。
- 最终真实客户端原创测试谱 13 个判定全部 Perfect / 10,000 分：记录 4 次首击缩放、9 次完成残影。回放独立复算一致。日志 `artifacts/hit-effects.log`，报告 `artifacts/hit-effects-verification.json`，缩放瞬间截图 `artifacts/hit-pulse.png`。
- 场景关闭清理残影；本轮 99 项 Java 测试与 JAR 构建通过，本地下载产物哈希一致。此为辅助自动测试，人工手感仍待体验。

下方含文字返回标签的截图与说明为历史版本。


## 2026-10-14 立体轨迹与明显折返

- 已查看最终真实客户端截图：`artifacts/solid-slider-arrows.png`（绿色方柱轨迹、白色粗箭头与朝向镜头的方向符号），`artifacts/solid-slider-return.png`（金色双箭头、端点框和「折返 ×2」悬浮标签）。
- 返回标识随当前 span 切换端点、递减剩余次数；单段滑条不创建标识，裁短后的不可达返回不显示。新增测试覆盖三段/两次返回、边界时刻切换、尾音恰在折返点和裁短后的剩余次数。
- 真实客户端辅助运行原创折返测试谱（9 音符、4 滑条，含三段圆弧），13 判定全部 Perfect / 10,000 分；独立 TypeScript 复算与 Java 一致。日志 `artifacts/solid-slider-return.log`，报告 `artifacts/solid-slider-verification.json`。平台地址仍为不可用端口 9。
- 最终 99 项 Java 测试通过，JAR 更新。判定规则、包版本与音乐保持原流程；本轮仅更新视觉，无需重新转换既有路径谱。


## 2026-10-14 原版 Glowing、关闭选项与浮空线

- 以原版 Glowing 实体标记驱动原版 outline framebuffer / post effect，已移除自制光晕和额外发光立方体；轮廓仅用于当前目标。
- SettingsScreen 提供「原版发光：开/关」，Config.noteGlow 默认 true，保存至实例 config.json；旧配置缺少该字段时默认启用。
- 轨迹、箭头与相邻音符连接线均悬浮于平台上约 0.45 格；路径宽度收窄。判定与谱面无需重新转换。
- 真实客户端开启/关闭各运行一局原创路径谱，两局均 13 Perfect / 10,000 分，回放独立复算一致。开启记录 1,161 次原版轮廓绘制，关闭记录 0 次，浮空高度 0.45。关闭后迫近框和引导线仍正常。
- 日志 `artifacts/native-glow-on.log` / `artifacts/native-glow-off.log`；对应回放复算报告 `artifacts/native-glow-on-replay.json` / `artifacts/native-glow-off-replay.json`。
- 已查看开启/关闭真实截图，保存在 `artifacts/floating-slider-glow-on.png` / `artifacts/floating-slider-glow-off.png`；JAR 构建与既有 97 项 Java 测试通过，本地下载内容哈希与产物一致。

下方发光线框/贴地轨迹为之前版本的历史验收。


## 2026-10-14 时间优先显示与路径滑条

- 已查看真实 Minecraft 截图：`artifacts/note-priority-visual.png` 显示当前不透明、发光，后续矿石半透明；`artifacts/slider-visual.png` 显示贴地路径、移动绿宝石、方向箭头与跟随进度。原生玩家/世界/矿石纹理保留。
- D/N/A Easy 使用纯客户端 converter client-3.0.0 / chart 5 / manifest version 2：169 音符中 75 个路径滑条，音乐及五个采样保留，无删减/缩短。真实辅助整曲 9,589 分、233 Perfect / 3 Great / 1 Good / 9 Miss、6,874 帧回放，Java 与 TypeScript 结果一致；见 `artifacts/slider-dna-verification.json`。平台地址为不可用的端口 9，未使用平台认证或 API。
- 最终纹理渲染版本的原创路径测试谱：9 音符 / 4 滑条，覆盖 L/B/P/C 与折返，13 判定全 Perfect / 10,000 分、1,023 帧回放，独立复算一致；`artifacts/slider-original-verification.json`。
- 当前显示/音效版本的两轮真实游玩返回选曲，耗时 224 / 270 ms，未卡死。日志 `artifacts/slider-visual-return.log`。
- Java 97 项测试通过（82 组跨语言夹具）；Node 39 项通过。覆盖静止在起点失败、松手失跟、自动尾判、途中恢复、跟随率边界、曲线路径/重复控制点、声明长度裁剪/延伸、裁短后保持原始速度及旧谱兼容。生产网站/API 与 JAR 构建通过。
- 自动游玩不代替人工手感确认，也不代替真实正版人工排名验收。旧的格式 4 转换包仍保留原长按玩法，重新导入生成新版本。


## 2026-10-02 客户端转换、音效和大场地

- 平台配置 `http://127.0.0.1:9`（不可用），模组直接导入指定 osu! URL，完成 Azari D/N/A Easy 整首辅助游玩。169 音符，原始 OGG 2,850,650 字节，5 个谱面自定义采样。无服务器转换或 API 认证参与。
- 实际结算 9,382 分 / 93.8211%，230 Perfect、1 Great、15 Miss，HP 80，通过；8,080 帧 Java 结果与独立 TypeScript 重算完全一致。此为辅助测试，不是人工手感或正版上榜验收。
- 日志记录 231 次成功判定音效触发、17 个已预载采样。已确认资源解码与播放调用，无人工听感验收。
- `artifacts/client-offline-dna.log`、`artifacts/client-offline-verification.json`；验证脚本 `scripts/verify-client-replay.ts` 不使用平台或模拟身份。
- 返回选曲回归：先本地 D/N/A，再标准谱失败局，各自完成音频释放、世界保存/退出，返回 302 / 211 ms；`artifacts/client-hitsounds-return.log`。
- `mod/build/reports/tests/core-summary.txt`：83 项通过，包括 70 组跨语言判定、扩展场地与行走、MP3/WAV 内置解码、免网络缓存、非法本地包。
- Node 35 项与桌面/手机 14 项通过。服务端转换测试已随旧模块删除；客户端承担新增转换测试。生产构建通过。

以下为历史阶段证据；旧版服务端导入流程已被客户端实现替代。


## osu 链接导入：D/N/A Easy（2026-10-02）

- 从用户指定 `https://osu.ppy.sh/beatmapsets/2375698#osu/5139006` 获取 Sayo 镜像的实际含音乐 `.osz`，精确选择 Easy。输入/输出均为 169 音符，无删减、无缩短。
- 模组实际通过「导入谱面」提交链接、轮询后台任务、下载并校验包含 OGG 音乐的 `.mrmap`，随后进入原生世界完成整首自动演示。
- 7,424 帧回放：9,837 分，242 Perfect / 4 Miss，准确率 98.37%，通关。TypeScript 与隔离 API 复算一致；辅助游玩为 unranked，不表示真实正版人工上榜。
- Node 37 项、Java 64 项、桌面/手机浏览器 14 项通过；浏览器覆盖真实链接导入、进度完成、Easy 详情和下载。
- 证据：`artifacts/dna-import-job.json`、`artifacts/dna-easy-client.log`、`artifacts/dna-easy-replay-verification.json`、`artifacts/dna-easy-result.png`、`artifacts/osu-link-import-mobile.png`。
- 新版 JAR 已重新生成；没有远程部署。

## 可移动舞台、血条与 osu 转换（2026-10-01）

- 原版经验条和等级数字展示 HP，生存红心/饥饿条隐藏，精简顶部显示；截图 `artifacts/walking-world.png`。
- 原生移动回放：晶洞回声 v3 4,599 帧，94 Perfect，10,000 分。玩家 X 约 -4.93…3.80、Z 约 -3.86…3.92，非固定站位；隔离 API 复算一致。证据 `artifacts/walking-client.log`、`artifacts/walking-replay-verification.json`。
- 原创 `.osz` 经实际 FFmpeg 转换、标准包校验和非排名发布；8 音符包含圆圈、折返滑条与转盘。真实客户端走动游玩 1,089 帧、11 Perfect、10,000 分，API 复算一致。证据 `artifacts/osu-converted-replay-verification.json`、`artifacts/osu-converted-client.log`、`artifacts/converted/*.report.json`。
- Java 64 项通过（57 个跨语言夹具）；Node 全套 34 项通过，随后新增首节拍点回溯用例，转换专项 5 项通过；类型检查通过。
- 桌面/手机浏览器 12 项通过，新增转换谱搜索、来源说明及实际下载检查。
- 新版 HP 归零与返回选曲再次完成两轮真实客户端回归：224 / 169 ms，世界均卸载。证据 `artifacts/movement-return-regression.log`、`artifacts/hp-loss-world.png`、`artifacts/movement-failure-verification.json`。
- 已修复移动版预备阶段音频时间仍为 0 时，出生帧没有同步位置导致移动检查误报的问题；修复后上述两次完整客户端运行通过。
- 这些均为辅助输入与隔离身份验证。真实正版人工上榜仍待验收，未执行远程部署。

日期：2026-09-30 至 2026-10-01（北京时间）。Windows、Java 21、Minecraft 1.21.11 / Fabric Loader 0.19.5、Node 22.20.0、Microsoft Edge。

## 最新舞台与返回选曲回归（2026-10-01）

读取实例存档的数据包及平台方块布局后，使用原版资源独立实现：13×13 棕色棋盘、去皮深色橡木边框、凸起金矿/绿宝石矿、三倍收缩立方体迫近框、长按头尾框、白色引导线、音符/碎屑/经验球。新版坐标支持环绕和非整数位置，原生方块展示实体与射线判定边界一致。

- 卡死线程显示旧退出路径等待内置服务器停止，却未先断开玩家连接；改用原版带原因的断开入口。真实客户端连续两次游玩、失败结算、返回选曲及重新开始通过，返回耗时 207 / 214 ms，世界与服务器均已卸载。证据：`artifacts/return-regression.log`。
- 新版 `crystal-cavern-v2` 在真实客户端完成自动演示：10,000 分、94 Perfect、94 连击。4,453 帧实际回放经过 TypeScript 和隔离 API 复算完全一致，标记 `unranked`。证据：`artifacts/stage-v2-replay-verification.json`、`artifacts/stage-v2-world.png`。
- 当前 Node 测试 28 项、Java 测试 51 项通过，包括 44 个跨语言夹具；新增全方向和小数坐标射线检查、版本混用与非法向量拒绝。
- 以上是辅助输入验收，不能替代正版账号人工操作与正式上榜验收。未进行远程部署。

## 原生 Minecraft 世界（历史版本 1 验收）

已删除原先的自绘 3D Screen 和 SceneRenderer。开发验收实际启动 Minecraft 客户端与集成服务器，创建并保存独立原生世界；玩家持下界合金镐，地面钻石/绿宝石矿是原生 BlockState，破坏使用 ServerWorld.breakBlock，显示原版手部动作、粒子和裂纹。

- 通关演示：`深层脉冲`，118 个方块实际破坏，4,676 帧输入，9,761 分，123 Perfect / 3 Miss，最大连击 101，通关。
- API 复算读取上述 Java 产生的实际回放：分数、判定分布、HP、连击与 Java 结果完全一致，幂等重试返回相同成绩。辅助标记使成绩为 `unranked`，未写入本地公开榜。
- 关闭客户端后再次启动，成功载入相同独立世界。失败演示连续 10 Miss，HP 归零、0 分、未通关，正确进入结算；回放亦通过隔离 API 复算。
- 模组记录保存在磁盘，重新启动仍可读取。Java 上传队列测试覆盖首发失败、实例重建后重试、同一会话/同一内容以及已完成后不重复发送。

证据：

- `artifacts/minecraft-world.png` / `minecraft-result.png`：真实客户端画面。
- `artifacts/minecraft-world-smoke.log`：集成世界启动、真实方块破坏及结算日志。
- `artifacts/world-replay-verification.json`：通关回放服务端复算。
- `artifacts/minecraft-failure.png` / `minecraft-failure-smoke.log`：重启与失败局。
- `artifacts/world-failure-verification.json`：失败局复算。

自动演示真实运行游戏，但输入由辅助代码产生。开发账号没有正版登录令牌；Minecraft 的 Realms/用户属性请求会出现预期的认证失败日志。**这不等于真实正版账号人工游玩和正式上榜验收。**

## 构建、接口与网页

- `gradlew build publishLocal` 成功，生成可安装的 `artifacts/miningrhythms.jar` 和源码 JAR。
- Java JUnit 38 项通过，其中 31 组从 TypeScript 生成的跨语言判定夹具；包含时间窗边界、长按偏离、校准元数据、ZIP 路径校验、整数时序/坐标校验、资源哈希、队列重试。
- Node 单元/接口测试共 26 项通过：认证失败与挑战重放、令牌过期、谱面篡改、幂等提交、结果重算、非排名标记、规则隔离、连续采样、ZIP/谱面验证、数据库持久化及一致性备份恢复。
- 备份恢复测试验证数据库/资源一致、不覆盖现有目录，并拒绝资源哈希不匹配。修正了测试夹具重复生成 ZIP 时自带时间戳导致的非确定性比较。
- TypeScript 类型检查、Vite 与 esbuild 生产构建通过。
- 桌面/手机 8 项原有浏览器检查通过；另补充 2 项精简指南及真实 JAR 下载检查。测试玩家仅存在于隔离接口夹具，不进入本地公开数据。
- 首页、谱面详情及指南截图位于 `artifacts/home-*.png`、`detail-*.png`、`guide-*.png`。

## 仍需完成的外部验收

- 使用正版启动器登录实际账号，安装最终 JAR，完成自动 Mojang 认证 → 在线下载 → 人工游玩 → 正式榜单。当前没有可用的交互式正版会话，不能以模拟身份替代此项。
- 用户明确暂缓的远端部署、域名 HTTPS、端口与既有站点检查。
- 公网长期运行与高并发验收。对战、在线编辑器和 osu 转换器按计划不属于首版实现。
