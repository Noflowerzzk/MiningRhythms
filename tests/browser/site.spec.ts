import { test, expect } from "@playwright/test";

test("osu conversion is client-only and legacy server entry is retired",async({page})=>{
  await page.goto("/beatmaps");
  await expect(page.getByText("osu! 谱面在客户端导入",{exact:false})).toBeVisible();
  const response=await page.request.post("/api/v1/osu/imports",{data:{url:"https://osu.ppy.sh/beatmapsets/2375698#osu/5139006"}});
  expect(response.status()).toBe(410);
});

test("converted osu map is discoverable, attributed and downloadable",async({page})=>{
  await page.goto("/beatmaps");
  await page.getByRole("textbox",{name:"搜索谱面"}).fill("osu 转换示例");
  await expect(page.locator(".map-card")).toHaveCount(1);
  await page.getByRole("link",{name:"查看 初光 · osu 转换示例"}).click();
  await page.getByRole("button",{name:"谱面信息",exact:true}).click();
  await expect(page.getByText("圆圈单击，滑条持续挖掘",{exact:false})).toBeVisible();
  const download=page.waitForEvent("download");
  await page.getByRole("link",{name:/下载谱面/}).click();
  expect((await download).suggestedFilename()).toMatch(/^osu-[a-f0-9]+-v1\.mrmap$/);
});

test("populated player and score views render from isolated API fixtures", async ({
  page,
}) => {
  const uuid = "1234567890abcdef1234567890abcdef";
  const score = {
    id: "fixture-score",
    player: { uuid, name: "TestMiner" },
    mapId: "first-light-v1",
    mapTitle: "初光 · First Light",
    status: "valid",
    createdAt: 1790780000000,
    ruleset: "mining-v1",
    result: {
      score: 10000,
      accuracy: 100,
      maxCombo: 32,
      rank: "X",
      passed: true,
      counts: { perfect: 32, great: 0, good: 0, miss: 0 },
    },
  };
  await page.route(`**/api/v1/players/${uuid}`, (route) =>
    route.fulfill({
      json: {
        uuid,
        name: "TestMiner",
        joinedAt: 1790780000000,
        playCount: 1,
        ranking: { rank: 1, points: 10000, accuracy: 100 },
        bestScores: [score],
        recentScores: [score],
      },
    }),
  );
  await page.route("**/api/v1/scores/fixture-score", (route) =>
    route.fulfill({ json: score }),
  );
  await page.goto(`/players/${uuid}`);
  await expect(
    page.getByRole("heading", { name: "TestMiner", exact: true }),
  ).toBeVisible();
  await page.getByRole("button", { name: "近期游玩" }).click();
  await page.getByRole("link", { name: "查看成绩" }).click();
  await expect(
    page.getByText("已验证 · 排名成绩", { exact: true }),
  ).toBeVisible();
  await expect(page.getByText("100.00%", { exact: true })).toBeVisible();
  await expect(page.getByText("PERFECT", { exact: true })).toBeVisible();
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBeTruthy();
});
test("browse, filter, preview and download maps", async ({ page }, info) => {
  const errors: string[] = [];
  page.on("pageerror", (e) => errors.push(e.message));
  await page.goto("/");
  await expect(
    page.getByRole("heading", { name: "让每一次挖掘 都踩在节拍上。" }),
  ).toBeVisible();
  await expect(page.locator(".map-card")).toHaveCount(3);
  await page.screenshot({
    path: `artifacts/home-${info.project.name}.png`,
    fullPage: true,
  });
  await page
    .getByRole("link", { name: "探索谱面", exact: true })
    .first()
    .click();
  await page.getByRole("textbox", { name: "搜索谱面" }).fill("晶洞");
  await expect(page.locator(".map-card")).toHaveCount(1);
  await page
    .getByRole("button", { name: "试听 晶洞回声 · Crystal Cavern" })
    .click();
  await expect(page.locator(".audio-dock")).toBeVisible();
  await page.getByRole("button", { name: "关闭播放器" }).click();
  await page
    .getByRole("link", { name: "查看 晶洞回声 · Crystal Cavern" })
    .click();
  await expect(
    page.getByRole("heading", { name: "晶洞回声", exact: true }),
  ).toBeVisible();
  const download = page.waitForEvent("download");
  await page.getByRole("link", { name: /下载谱面/ }).click();
  expect((await download).suggestedFilename()).toBe("crystal-cavern-v3.mrmap");
  await page.getByRole("button", { name: "谱面信息", exact: true }).click();
  await expect(page.getByRole("heading", { name: "音符时间线" })).toBeVisible();
  await page.screenshot({
    path: `artifacts/detail-${info.project.name}.png`,
    fullPage: true,
  });
  expect(errors).toEqual([]);
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBeTruthy();
});
test("truthful empty states, deep links, download status and navigation", async ({
  page,
}) => {
  await page.goto("/rankings");
  await expect(
    page.getByRole("heading", { name: "暂无排名成绩" }),
  ).toBeVisible();
  await page.goto("/players");
  await page.getByRole("textbox", { name: "搜索玩家" }).fill("UnknownMiner");
  await expect(
    page.getByRole("heading", { name: "没有找到这位玩家" }),
  ).toBeVisible();
  await page.goto("/download");
  await expect(
    page.getByRole("link", { name: "下载模组 v0.1.0" }),
  ).toBeVisible();
  await page.goto("/beatmaps");
  await page.getByRole("button", { name: "未排名", exact: true }).click();
  await expect(page.locator(".map-card").first()).toBeVisible();
  await page.getByRole("textbox", { name: "搜索谱面" }).fill("no-such-beatmap-xyz");
  await expect(
    page.getByRole("heading", { name: "没有找到谱面" }),
  ).toBeVisible();
  await page.getByRole("button", { name: "重置筛选" }).click();
  await expect(page.locator(".map-card")).toHaveCount((await (await page.request.get("/api/v1/beatmaps")).json()).items.length);
  await page.goto("/no-such-page");
  await expect(
    page.getByRole("heading", { name: "这条矿道还未开通" }),
  ).toBeVisible();
  await page.getByRole("link", { name: "返回首页" }).click();
  await expect(page.locator(".hero")).toBeVisible();
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBeTruthy();
});
test("API errors have retry affordance", async ({ page }) => {
  await page.route("**/api/v1/beatmaps?*", (route) =>
    route.fulfill({
      status: 503,
      contentType: "application/json",
      body: JSON.stringify({ error: "测试连接失败" }),
    }),
  );
  await page.goto("/beatmaps");
  await expect(
    page.getByRole("heading", { name: "连接暂时中断" }),
  ).toBeVisible();
  await page.unroute("**/api/v1/beatmaps?*");
  await page.getByRole("button", { name: "重新加载" }).click();
  await expect(page.locator(".map-card")).toHaveCount((await (await page.request.get("/api/v1/beatmaps")).json()).items.length);
});


test("concise guide and installable mod download", async ({page, request}, info) => {
  await page.goto("/guide");
  await expect(page.getByRole("heading",{name:"游玩指南",exact:true})).toBeVisible();
  await expect(page.getByRole("heading",{name:"开始挖矿",exact:true})).toBeVisible();
  await page.screenshot({path:`artifacts/guide-${info.project.name}.png`,fullPage:true});
  expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBeTruthy();
  await page.goto("/download");
  const download=page.waitForEvent("download");
  await page.getByRole("link",{name:"下载模组 v0.1.0"}).click();
  expect((await download).suggestedFilename()).toBe("miningrhythms.jar");
  const jar=await request.get("/downloads/miningrhythms.jar");
  expect(jar.ok()).toBeTruthy();expect(jar.headers()["content-type"]).toContain("application/java-archive");
  expect((await jar.body()).subarray(0,2).toString()).toBe("PK");
});
