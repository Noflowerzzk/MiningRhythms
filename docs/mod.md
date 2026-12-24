# 模组安装与游玩

需要 Minecraft Java **1.21.11**、**Java 21** 和 Fabric Loader（已验证 **0.19.5**）。首版不依赖 Fabric API。

1. 从本地网站 `/download` 下载 `miningrhythms.jar`，放入所选游戏实例的 `mods/`。
2. 用启动器启动游戏。纯客户端导入和练习不需要启动平台服务；在线谱面与排名才需要服务。
3. 标题界面点击 **MiningRhythms**。默认连接 `http://127.0.0.1:18340`，设置可修改服务器地址。
4. 切换到「在线谱面」，选择曲目；「排名游玩」先验证正版会话，「离线练习」不需要认证。也可拖入 `.osz` / `.mrlocal` / `.mrmap`，或从「导入谱面」粘贴 osu! 链接。
5. 模组自动创建独立的原生 Minecraft 单人存档。玩家出生在 25×25 棕色棋盘平台中心，可 WASD 行走，手持下界合金镐，转动原生视角瞄准四周凸起的矿石。金矿单击；固定长按绿宝石矿到尾音松开；路径滑条则按住并跟随移动绿宝石矿，尾音自动结算；立方体迫近框从三倍大小收缩至矿石大小，白线引导下一音符。命中产生音符、碎屑与经验球效果。新版谱面支持非整数位置，使用原生方块展示实体和同位置射线判定。
6. Esc 打开原版暂停菜单。暂停或失去窗口焦点会暂停音频，并使本局退出正式排名。结算页可返回选曲、查看网站成绩和重试上传。

**最新版本 3**：WASD 可自由走动，支持原生跳跃/蹲下，不再固定站位。血量显示在经验条及等级数字。当前待打矿石使用原版 Glowing 轮廓且不透明，后续矿石更淡并按时间层叠。矿石统一使用原生展示实体，避免生成在脚下的实体方块顶起玩家；射线判定记录实际眼睛位置。上面的整数方块载体说明仅适用于历史版本。osu 谱面转换与分发见 [osu-conversion.md](osu-conversion.md)。

模组设置中的「原版发光：开/关」控制当前音符的原版 Glowing 轮廓，默认开启；点击切换后保存，重启会保留。关闭发光仍保留判定迫近框、透明度与时间优先显示。滑条轨迹是有实际厚度的浮空绿色方柱，中心约在平台上方 0.45 格，与矿石中部对齐。白色粗箭头和面向镜头的方向符号提示行进方向；返回位置只显示金色双箭头、转向符号与端点框，不显示文字或次数。裁短后不会发生的折返不显示。

命中后矿石轻微缩小、回弹；普通点击和滑条完成会保留约 140 ms 的淡出残影，滑条/长按首击的缩放在约 190 ms 内恢复。碎屑配合短促的小亮点，亮点只存活约 0.4 秒。缩放仅影响画面，判定范围不变。

鼠标灵敏度使用 Minecraft 自身设置。音频偏移、音乐音量及打击音量在模组设置中独立调整；「校准」跟随节拍按空格，至少采集 8 次后保存偏移。正偏移使输入对应更早的谱面时间。

如果从其他世界按 F8 打开选曲，需要先正常保存退出该世界，再从标题界面开始。模组不载入或改写玩家已有生存存档，也不使用参考地图的存档或资源。

## 本地数据

都位于当前 Minecraft 实例目录下：

- `miningrhythms/config.json`：服务器、偏移、音量。
- `miningrhythms/maps/`：标准 `.mrmap` 和客户端转换的 `.mrlocal`（包含音乐与打击音）。
- `miningrhythms/records/`：本地结果和待上传回放；重启保留。
- `miningrhythms/arena-id.txt`：独立世界 ID。
- `saves/MiningRhythms-<UUID>/`：真实练习世界，带归属标记。标记不匹配时拒绝修改。

平台令牌仅放内存。重启后通过正版会话重新认证，再重试该 UUID 的待上传记录。Minecraft access token 只通过游戏会话库提交 Mojang，不发送本站。远程服务器必须 HTTPS，本机回环地址允许 HTTP。

离线开始的练习不能事后转为排名成绩。在线开始后断网会保留同一会话的回放并重试；服务端会话有效期 24 小时。输入采样中断的局仅保存本地。

## 构建

在项目根目录执行（`JAVA_HOME` 指向 Java 21）：

```powershell
npx tsx scripts/judge-fixtures.ts
./mod/gradlew.bat -p mod build publishLocal
```

产物：`artifacts/miningrhythms.jar`。Linux/macOS 使用 `mod/gradlew`。

Windows 非 ASCII 用户目录下，Gradle 自身测试 worker 的路径编码存在问题；构建会转用 `verifyCore` 的 ASCII URI classpath JAR 启动同一套 JUnit 测试，失败会令构建失败。结果在 `mod/build/reports/tests/core-summary.txt`。

## 开发验收

```powershell
./mod/gradlew.bat -p mod runClient -Psmoke
npx tsx scripts/verify-world-replay.ts
./mod/gradlew.bat -p mod runClient -Psmoke -PsmokeFailure
npx tsx scripts/verify-world-replay.ts artifacts/world-failure-verification.json
```

这些命令启动真正的 Minecraft 客户端、集成服务器和原生存档，自动演示被标记为辅助，绝不上传正式榜。API 复算验证使用隔离临时数据库和测试身份验证器，不能替代真实正版身份验收。不要把开发账号误当作正版登录。
