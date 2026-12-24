import React, { useEffect, useRef, useState } from "react";
import { createRoot } from "react-dom/client";
import "./style.css";

type MapData = {
  id: string;
  title: string;
  artist: string;
  author: string;
  difficulty: string;
  bpm: number;
  duration: number;
  noteCount: number;
  holdCount: number;
  sliderCount?: number;
  downloads: number;
  playCount: number;
  ranked: boolean;
  audioUrl: string;
  downloadUrl: string;
  hash: string;
  version: number;
  license: string;
  source?: { kind: string; originalId?: string; converterVersion?: string };
  ruleset: string;
  leaderboard: Score[];
  preview: { time: number; type: string }[];
};
type Score = {
  id: string;
  player: { uuid: string; name: string };
  mapId: string;
  mapTitle: string;
  status: string;
  createdAt: number;
  reason?: string;
  result: {
    score: number;
    accuracy: number;
    maxCombo: number;
    rank: string;
    passed: boolean;
    counts: Record<string, number>;
  } | null;
};
function useData<T>(url: string) {
  const [state, set] = useState<{
    data: T | null;
    loading: boolean;
    error: string;
  }>({ data: null, loading: true, error: "" });
  const [retry, setRetry] = useState(0);
  useEffect(() => {
    const controller = new AbortController();
    set({ data: null, loading: true, error: "" });
    fetch(url, { signal: controller.signal })
      .then(async (r) => {
        const body = await r.json();
        if (!r.ok) throw Error(body.error || "请求失败");
        return body;
      })
      .then((data) => set({ data, loading: false, error: "" }))
      .catch((e) => {
        if (e.name !== "AbortError")
          set({
            data: null,
            loading: false,
            error: "暂时无法加载：" + e.message,
          });
      });
    return () => controller.abort();
  }, [url, retry]);
  return { ...state, reload: () => setRetry((r) => r + 1) };
}
function usePath() {
  const [path, set] = useState(location.pathname);
  useEffect(() => {
    const pop = () => set(location.pathname);
    const click = (e: MouseEvent) => {
      const a = (e.target as Element).closest("a");
      if (
        !a ||
        a.target ||
        a.hasAttribute("download") ||
        e.ctrlKey ||
        e.metaKey ||
        e.shiftKey ||
        e.altKey ||
        e.button !== 0
      )
        return;
      const url = new URL(a.href);
      if (
        url.origin !== location.origin ||
        url.pathname.startsWith("/api/") ||
        url.pathname.startsWith("/downloads/")
      )
        return;
      if (url.pathname === location.pathname && url.hash) return;
      e.preventDefault();
      history.pushState({}, "", url);
      set(url.pathname);
      window.scrollTo({ top: 0, behavior: "instant" });
    };
    addEventListener("popstate", pop);
    document.addEventListener("click", click);
    return () => {
      removeEventListener("popstate", pop);
      document.removeEventListener("click", click);
    };
  }, []);
  return path;
}
function Icon({ name, size = 20 }: { name: string; size?: number }) {
  const paths: Record<string, React.ReactNode> = {
    search: (
      <>
        <circle cx="10.5" cy="10.5" r="6.5" />
        <path d="m16 16 4 4" />
      </>
    ),
    arrow: <path d="M5 12h14m-6-6 6 6-6 6" />,
    down: (
      <>
        <path d="M12 3v12m-5-5 5 5 5-5M4 16v5h16v-5" />
      </>
    ),
    play: <path d="m8 4 12 8-12 8Z" />,
    pause: (
      <>
        <path d="M8 4v16M16 4v16" />
      </>
    ),
    pick: (
      <>
        <path d="m5 21 11-12M5 4c5-3 11 0 14 7l-5-3-3-1-6-3Z" />
        <path d="m12 7 3-4" />
      </>
    ),
    grid: (
      <>
        <rect x="3" y="3" width="7" height="7" rx="1" />
        <rect x="14" y="3" width="7" height="7" rx="1" />
        <rect x="3" y="14" width="7" height="7" rx="1" />
        <rect x="14" y="14" width="7" height="7" rx="1" />
      </>
    ),
    cup: (
      <>
        <path d="M7 3h10v7a5 5 0 0 1-10 0ZM12 15v6m-4 0h8M7 5H3v3a4 4 0 0 0 4 4m10-7h4v3a4 4 0 0 1-4 4" />
      </>
    ),
    users: (
      <>
        <circle cx="9" cy="7" r="3" />
        <path d="M3 21v-3a6 6 0 0 1 12 0v3m1-17a3 3 0 0 1 0 6m2 5a5 5 0 0 1 3 4v2" />
      </>
    ),
    clock: (
      <>
        <circle cx="12" cy="12" r="9" />
        <path d="M12 6v6l4 2" />
      </>
    ),
    music: (
      <>
        <path d="M9 18V5l11-2v13M9 8l11-2" />
        <ellipse cx="6" cy="18" rx="3" ry="2" />
        <ellipse cx="17" cy="16" rx="3" ry="2" />
      </>
    ),
    check: <path d="m5 12 4 4L19 6" />,
    spark: (
      <>
        <path d="m12 2 2.5 7.5L22 12l-7.5 2.5L12 22l-2.5-7.5L2 12l7.5-2.5Z" />
      </>
    ),
    menu: <path d="M3 6h18M3 12h18M3 18h18" />,
    link: (
      <>
        <path d="m10 13 4-4m-6 7-1 1a4 4 0 0 1-6-6l5-5a4 4 0 0 1 6 0m0 0 1-1a4 4 0 0 1 6 6l-5 5a4 4 0 0 1-6 0" />
      </>
    ),
  };
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.65"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      {paths[name] || paths.spark}
    </svg>
  );
}
const duration = (ms: number) =>
  `${Math.floor(ms / 60000)}:${String(Math.floor(ms / 1000) % 60).padStart(2, "0")}`;
const number = (n: number) => new Intl.NumberFormat("zh-CN").format(n);
const date = (n: number) => new Date(n).toLocaleDateString("zh-CN");
const theme = (id: string) =>
  id.startsWith("first")
    ? "amber"
    : id.startsWith("crystal")
      ? "mint"
      : "violet";
function Heading({
  eyebrow,
  title,
  description,
  action,
}: {
  eyebrow: string;
  title: string;
  description?: string;
  action?: React.ReactNode;
}) {
  return (
    <div className="section-heading">
      <div>
        <div className="eyebrow">{eyebrow}</div>
        <h2>{title}</h2>
        {description && <p>{description}</p>}
      </div>
      {action}
    </div>
  );
}
function State({
  loading,
  error,
  reload,
  children,
}: {
  loading: boolean;
  error: string;
  reload: () => void;
  children: React.ReactNode;
}) {
  if (loading)
    return (
      <div className="loading" role="status">
        <span className="loader" />
        正在加载矿脉…
      </div>
    );
  if (error)
    return (
      <div className="empty" role="alert">
        <Icon name="link" size={32} />
        <h3>连接暂时中断</h3>
        <p>{error}</p>
        <button className="button secondary" onClick={reload}>
          重新加载
        </button>
      </div>
    );
  return <>{children}</>;
}
function Empty({
  title,
  description,
  icon = "pick",
  action,
}: {
  title: string;
  description: string;
  icon?: string;
  action?: React.ReactNode;
}) {
  return (
    <div className="empty">
      <span className="empty-icon">
        <Icon name={icon} size={28} />
      </span>
      <h3>{title}</h3>
      <p>{description}</p>
      {action}
    </div>
  );
}
function Cover({ id, large = false }: { id: string; large?: boolean }) {
  return (
    <div
      className={`cover ${theme(id)} ${large ? "large" : ""}`}
      aria-hidden="true"
    >
      <div className="cover-grid" />
      <div className="cover-orbit one" />
      <div className="cover-orbit two" />
      <div className="ore-cluster">
        <i className="ore ore-a" />
        <i className="ore ore-b" />
        <i className="ore ore-c" />
        <i className="ore ore-d" />
      </div>
      <span className="cover-coordinate">
        {theme(id) === "amber"
          ? "01 / SURFACE"
          : theme(id) === "mint"
            ? "02 / CRYSTALLINE"
            : "03 / UNDERGROUND"}
      </span>
      <span className="cover-wave">▁ ▂ ▅ ▃ ▇ ▅ ▂ ▄ ▆ ▂ ▁</span>
    </div>
  );
}
function MineScene() {
  const blocks = [];
  for (let z = 0; z < 5; z++)
    for (let x = 0; x < 7; x++) {
      const h = [1, 2, 1, 3, 2, 1, 2][(x + z * 2) % 7];
      blocks.push(
        <div
          key={`${x}-${z}`}
          className={`voxel ${(x + z * 3) % 6 === 0 ? "lit" : ""} ${(x * 2 + z) % 8 === 0 ? "gold" : ""}`}
          style={
            {
              left: `${x * 44 + z * 25}px`,
              top: `${z * 29 - x * 15 - h * 14 + 100}px`,
              "--depth": `${h * 14 + 22}px`,
            } as React.CSSProperties
          }
        >
          <i />
          <b />
          <em />
        </div>,
      );
    }
  return (
    <div className="mine-scene" aria-hidden="true">
      <div className="scene-halo" />
      <div className="scene-ring" />
      <div className="scene-ring second" />
      <div className="voxel-field">{blocks}</div>
      <span className="floating-cube cube-one" />
      <span className="floating-cube cube-two" />
      <div className="scene-cross c-one">+</div>
      <div className="scene-cross c-two">+</div>
      <div className="scene-label">
        <span /> 每一次敲击，都有回响 <span className="mono">♪</span>
      </div>
    </div>
  );
}
function MapCard({
  map,
  onPlay,
  playing,
}: {
  map: MapData;
  onPlay: (map: MapData) => void;
  playing: string | null;
}) {
  return (
    <article className="map-card">
      <a
        href={`/beatmaps/${map.id}`}
        className="cover-link"
        aria-label={`查看 ${map.title}`}
      >
        <Cover id={map.id} />
        <span className="badge rank-badge">
          <Icon name="check" size={12} />
          {map.ranked ? "RANKED" : "UNRANKED"}
        </span>
      </a>
      <button
        className={`preview-button ${playing === map.id ? "active" : ""}`}
        onClick={() => onPlay(map)}
        aria-label={`${playing === map.id ? "暂停" : "试听"} ${map.title}`}
      >
        <Icon name={playing === map.id ? "pause" : "play"} size={17} />
      </button>
      <div className="map-card-body">
        <div className="map-card-kicker">{map.artist}</div>
        <a className="map-title" href={`/beatmaps/${map.id}`}>
          {map.title.split(" · ")[0]}
          <span>{map.title.split(" · ")[1]}</span>
        </a>
        <p className="mapper">
          谱师 <strong>{map.author}</strong>
        </p>
        <div className="map-meta">
          <span className={`difficulty ${theme(map.id)}`}>
            <i />
            <i />
            <i />
            {map.difficulty}
          </span>
          <span>
            <Icon name="clock" size={13} />
            {duration(map.duration)}
          </span>
          <span>{map.bpm} BPM</span>
        </div>
        <div className="card-bottom">
          <span>
            <Icon name="down" size={13} />
            {number(map.downloads)} 次下载
          </span>
          <a href={map.downloadUrl} download title={`下载 ${map.title}`}>
            获取谱面 <Icon name="arrow" size={14} />
          </a>
        </div>
      </div>
    </article>
  );
}
function useAudio() {
  const audio = useRef<HTMLAudioElement | null>(null);
  const generation = useRef(0);
  const [playing, setPlaying] = useState<string | null>(null);
  const [current, setCurrent] = useState<MapData | null>(null);
  const [error, setError] = useState("");
  useEffect(
    () => () => {
      audio.current?.pause();
    },
    [],
  );
  const play = (map: MapData) => {
    const request = ++generation.current;
    setError("");
    if (playing === map.id) {
      audio.current?.pause();
      setPlaying(null);
      return;
    }
    audio.current?.pause();
    if (!audio.current || current?.id !== map.id) {
      audio.current = new Audio(map.audioUrl);
      audio.current.volume = 0.4;
    }
    const element = audio.current;
    element.onended = () => setPlaying(null);
    element.onerror = () => {
      if (request !== generation.current) return;
      setPlaying(null);
      setError("音频加载失败，请稍后重试");
    };
    element
      .play()
      .then(() => {
        if (request !== generation.current) return;
        setPlaying(map.id);
        setCurrent(map);
      })
      .catch(() => {
        if (request !== generation.current) return;
        setPlaying(null);
        setError("无法播放音频，请重试");
      });
  };
  return {
    playing,
    current,
    play,
    error,
    close: () => {
      generation.current++;
      audio.current?.pause();
      setPlaying(null);
      setCurrent(null);
      setError("");
    },
  };
}
type AudioControl = ReturnType<typeof useAudio>;
function Home({ audio }: { audio: AudioControl }) {
  const maps = useData<{ items: MapData[] }>("/api/v1/beatmaps?sort=newest");
  const stats = useData<{
    maps: number;
    players: number;
    plays: number;
    downloads: number;
  }>("/api/v1/stats");
  return (
    <>
      <section className="hero">
        <div className="hero-copy">
          <div className="release-pill">
            <span /> 音乐 × 挖矿{" "}
            <span className="pill-version">PREVIEW 0.1</span>
          </div>
          <h1>
            让每一次挖掘
            <br />都<span className="accent">踩在节拍上。</span>
          </h1>
          <p>下载谱面，跟着节拍挖矿。</p>
          <div className="hero-actions">
            <a className="button primary" href="/beatmaps">
              <Icon name="grid" size={17} />
              探索谱面
              <Icon name="arrow" size={17} />
            </a>
            <a className="button secondary" href="/download">
              <Icon name="down" size={17} />
              获取客户端
            </a>
          </div>
          <div className="hero-foot">
            <span className="tiny-squares">
              <i />
              <i />
              <i />
            </span>{" "}
            MINECRAFT JAVA <span>×</span> RHYTHM GAME
          </div>
        </div>
        <MineScene />
      </section>
      <div className="stats-strip">
        {[
          { label: "可探索谱面", value: stats.data?.maps, icon: "grid" },
          { label: "已加入玩家", value: stats.data?.players, icon: "users" },
          { label: "游玩记录", value: stats.data?.plays, icon: "music" },
          { label: "谱面下载", value: stats.data?.downloads, icon: "down" },
        ].map((s) => (
          <div key={s.label} className="stat-item">
            <span className="stat-symbol">
              <Icon name={s.icon} />
            </span>
            <div>
              <strong>{s.value === undefined ? "—" : number(s.value)}</strong>
              <span>{s.label}</span>
            </div>
          </div>
        ))}
      </div>
      <section className="section">
        <Heading
          eyebrow="FIND YOUR NEXT RHYTHM"
          title="精选谱面"

          action={
            <a className="text-link" href="/beatmaps">
              全部谱面 <Icon name="arrow" size={16} />
            </a>
          }
        />
        <State {...maps}>
          <div className="map-grid">
            {maps.data?.items
              .slice()
              .reverse()
              .slice(0, 3)
              .map((map) => (
                <MapCard
                  key={map.id}
                  map={map}
                  onPlay={audio.play}
                  playing={audio.playing}
                />
              ))}
          </div>
        </State>
      </section>
    </>
  );
}
function OsuImport() {
  return <div className="panel osu-import">
    <p>osu! 谱面在客户端导入：粘贴链接或拖入 .osz，音乐和打击音一起保存，无需本站服务器。</p>
    <a className="button primary" href="/download">下载客户端</a>
  </div>;
}
function Beatmaps({ audio }: { audio: AudioControl }) {
  const [q, setQ] = useState(""),
    [status, setStatus] = useState("all"),
    [sort, setSort] = useState("newest");
  const [search, setSearch] = useState("");
  useEffect(() => {
    const t = setTimeout(() => setSearch(q), 200);
    return () => clearTimeout(t);
  }, [q]);
  const maps = useData<{ items: MapData[] }>(
    `/api/v1/beatmaps?q=${encodeURIComponent(search)}&status=${status}&sort=${sort}`,
  );
  return (
    <section className="page">
      <Heading
        eyebrow="BEATMAP LIBRARY"
        title="谱面库"
        description="试听、下载，开始游玩。"
      />
      <OsuImport />
      <div className="filter-panel">
        <label className="search-field">
          <Icon name="search" />
          <input
            aria-label="搜索谱面"
            placeholder="搜索曲名、音乐人或谱师…"
            value={q}
            onChange={(e) => setQ(e.target.value)}
          />
          {q && (
            <button aria-label="清除搜索" onClick={() => setQ("")}>
              ×
            </button>
          )}
        </label>
        <div className="filter-row">
          <div className="tabs" aria-label="排名状态">
            {[
              ["all", "全部谱面"],
              ["ranked", "已排名"],
              ["unranked", "未排名"],
            ].map(([value, label]) => (
              <button
                key={value}
                className={value === status ? "selected" : ""}
                onClick={() => setStatus(value)}
              >
                {label}
              </button>
            ))}
          </div>
          <label className="sort-label">
            排序
            <select
              aria-label="谱面排序"
              value={sort}
              onChange={(e) => setSort(e.target.value)}
            >
              <option value="newest">最新发布</option>
              <option value="popular">最多下载</option>
              <option value="title">曲名 A–Z</option>
            </select>
          </label>
        </div>
      </div>
      <div className="results-count">
        {maps.data ? `${maps.data.items.length} 张谱面` : "正在寻找节奏…"}
        <span>MINING-V1</span>
      </div>
      <State {...maps}>
        {maps.data?.items.length ? (
          <div className="map-grid">
            {maps.data.items.map((map) => (
              <MapCard
                key={map.id}
                map={map}
                onPlay={audio.play}
                playing={audio.playing}
              />
            ))}
          </div>
        ) : (
          <Empty
            title="没有找到谱面"
            description="试试其他关键词，或切换排名状态。"
            icon="search"
            action={
              <button
                className="button secondary"
                onClick={() => {
                  setQ("");
                  setStatus("all");
                }}
              >
                重置筛选
              </button>
            }
          />
        )}
      </State>
      <div className="subtle-note">
        <Icon name="music" size={16} />
        音乐随谱面下载，来源与授权信息见各谱面详情。
      </div>
    </section>
  );
}
function ScoreTable({
  scores,
  showMap = false,
}: {
  scores: Score[];
  showMap?: boolean;
}) {
  return (
    <div className="table-scroll">
      <table>
        <thead>
          <tr>
            <th>#</th>
            <th>{showMap ? "谱面" : "玩家"}</th>
            <th>分数</th>
            <th>准确率</th>
            <th>最大连击</th>
            <th>日期</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {scores.map((s, i) => (
            <tr key={s.id}>
              <td className="table-position">
                {String(i + 1).padStart(2, "0")}
              </td>
              <td>
                {showMap ? (
                  <a href={`/beatmaps/${s.mapId}`}>{s.mapTitle}</a>
                ) : (
                  <a className="player-link" href={`/players/${s.player.uuid}`}>
                    <Avatar name={s.player.name} />
                    {s.player.name}
                  </a>
                )}
              </td>
              <td className="score-number">
                {s.result ? number(s.result.score) : "验证中"}
              </td>
              <td>{s.result ? s.result.accuracy.toFixed(2) + "%" : "—"}</td>
              <td>{s.result ? s.result.maxCombo + "×" : "—"}</td>
              <td className="muted">{date(s.createdAt)}</td>
              <td>
                <a
                  className="text-link"
                  href={`/scores/${s.id}`}
                  aria-label="查看成绩"
                >
                  <Icon name="arrow" size={16} />
                </a>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
function BeatmapDetail({ id, audio }: { id: string; audio: AudioControl }) {
  const state = useData<MapData>("/api/v1/beatmaps/" + encodeURIComponent(id));
  const map = state.data;
  const [tab, setTab] = useState("leaderboard");
  return (
    <section className="page">
      <a className="breadcrumb" href="/beatmaps">
        ← 谱面库
      </a>
      <State {...state}>
        {map && (
          <>
            <div className="detail-hero">
              <Cover id={map.id} large />
              <div className="detail-copy">
                <div className="inline-tags">
                  <span className="badge">
                    <Icon name="check" size={12} />
                    {map.ranked ? "RANKED" : "UNRANKED"}
                  </span>
                  <span className={`difficulty ${theme(map.id)}`}>
                    {map.difficulty}
                  </span>
                </div>
                <h1>{map.title.split(" · ")[0]}</h1>
                <h3>{map.title.split(" · ")[1]}</h3>
                <p>
                  {map.artist} <span className="muted"> / 谱师 </span>{" "}
                  {map.author}
                </p>
                <div className="detail-numbers">
                  <span>
                    <b>{map.bpm}</b>BPM
                  </span>
                  <span>
                    <b>{duration(map.duration)}</b>时长
                  </span>
                  <span>
                    <b>{map.noteCount}</b>音符
                  </span>
                  <span>
                    <b>{map.holdCount}</b>长按
                  </span>
                </div>
                <div className="hero-actions">
                  <a className="button primary" href={map.downloadUrl} download>
                    <Icon name="down" size={18} />
                    下载谱面 <span className="button-small">.mrmap</span>
                  </a>
                  <button
                    className="button secondary"
                    onClick={() => audio.play(map)}
                  >
                    <Icon
                      name={audio.playing === map.id ? "pause" : "play"}
                      size={17}
                    />
                    {audio.playing === map.id ? "暂停试听" : "试听音乐"}
                  </button>
                </div>
              </div>
            </div>
            <div className="detail-layout">
              <div>
                <div className="tabs section-tabs">
                  <button
                    className={tab === "leaderboard" ? "selected" : ""}
                    onClick={() => setTab("leaderboard")}
                  >
                    排行榜
                  </button>
                  <button
                    className={tab === "chart" ? "selected" : ""}
                    onClick={() => setTab("chart")}
                  >
                    谱面信息
                  </button>
                </div>
                {tab === "leaderboard" ? (
                  <div className="panel">
                    {map.leaderboard.length ? (
                      <ScoreTable scores={map.leaderboard} />
                    ) : (
                      <Empty
                        title="暂无成绩"
                        description="通关后自动上传成绩。"
                        icon="cup"
                        action={
                          <a className="text-link" href="/download">
                            下载模组 <Icon name="arrow" size={16} />
                          </a>
                        }
                      />
                    )}
                  </div>
                ) : (
                  <div className="panel prose">
                    <h3>音符时间线</h3>
                    <p>
                      短线为单击音符，长线为长按音符。此处展示前 100 个音符。
                    </p>
                    <div className="timeline">
                      {map.preview.map((n, i) => (
                        <i
                          key={i}
                          className={n.type}
                          style={{ left: `${(n.time / map.duration) * 100}%` }}
                        />
                      ))}
                    </div>
                    <h3>游玩规则</h3>
                    <p>
                      Perfect ±35 ms · Great ±80 ms · Good ±140 ms。每首满分
                      10,000；长按的起点与终点分别计分。
                    </p>
                    <h3>授权与来源</h3>
                    <p>{map.license}</p>
                    {map.source?.kind === "osu" && <p>osu! 转换 · {map.source.originalId && /^\d+$/.test(map.source.originalId) ? <a href={`https://osu.ppy.sh/beatmaps/${map.source.originalId}`} target="_blank" rel="noreferrer">原谱面</a> : "本地 .osu 谱面"} · {map.sliderCount ? "圆圈单击，滑条沿轨迹挖掘" : "圆圈单击，滑条持续挖掘"}</p>}
                  </div>
                )}
              </div>
              <aside className="panel map-sidebar">
                <h3>谱面档案</h3>
                <dl>
                  <dt>下载次数</dt>
                  <dd>{number(map.downloads)}</dd>
                  <dt>游玩记录</dt>
                  <dd>{number(map.playCount)}</dd>
                  <dt>版本</dt>
                  <dd>v{map.version}</dd>
                  <dt>判定规则</dt>
                  <dd>{map.ruleset}</dd>
                  <dt>文件格式</dt>
                  <dd>.mrmap</dd>
                </dl>
                <div className="hash">
                  <span>SHA-256</span>
                  <code>{map.hash}</code>
                </div>
                <a className="text-link" href="/guide">
                  如何导入谱面 <Icon name="arrow" size={15} />
                </a>
              </aside>
            </div>
          </>
        )}
      </State>
    </section>
  );
}
function Avatar({ name }: { name: string }) {
  return (
    <span className="avatar" aria-hidden="true">
      {name.slice(0, 2).toUpperCase()}
    </span>
  );
}
function Rankings() {
  const state = useData<{
    items: {
      uuid: string;
      name: string;
      rank: number;
      points: number;
      rankedMaps: number;
      accuracy: number;
    }[];
  }>("/api/v1/rankings");
  return (
    <section className="page">
      <Heading
        eyebrow="THE LEADERBOARD"
        title="排行榜"
        description="累计排名谱面的个人最佳分数。"
      />
      <div className="ranking-banner">
        <Icon name="cup" size={36} />
        <div>
          <h3>
            全球排行榜 <span className="tag">MINING-V1</span>
          </h3>
          <p>
            以实际成绩为起点。满分 10,000 / 谱面，同一谱面只计算一次最佳成绩。
          </p>
        </div>
      </div>
      <div className="panel">
        <State {...state}>
          {state.data?.items.length ? (
            <div className="table-scroll">
              <table>
                <thead>
                  <tr>
                    <th>排名</th>
                    <th>玩家</th>
                    <th>总积分</th>
                    <th>排名谱面</th>
                    <th>平均准确率</th>
                  </tr>
                </thead>
                <tbody>
                  {state.data.items.map((p) => (
                    <tr key={p.uuid}>
                      <td className="table-position">{p.rank}</td>
                      <td>
                        <a className="player-link" href={`/players/${p.uuid}`}>
                          <Avatar name={p.name} />
                          {p.name}
                        </a>
                      </td>
                      <td className="score-number">{number(p.points)}</td>
                      <td>{p.rankedMaps}</td>
                      <td>{p.accuracy.toFixed(2)}%</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : (
            <Empty
              title="暂无排名成绩"
              description="完成一张排名谱面即可上榜。"
              icon="cup"
              action={
                <a className="button primary" href="/beatmaps">
                  探索谱面
                  <Icon name="arrow" size={16} />
                </a>
              }
            />
          )}
        </State>
      </div>
      <p className="subtle-note">
        只有通过验证且通关的排名成绩计入总积分；暂停、辅助游玩和非排名谱面不计入。
      </p>
    </section>
  );
}
function Players() {
  const [q, setQ] = useState(""),
    [search, setSearch] = useState("");
  useEffect(() => {
    const t = setTimeout(() => setSearch(q), 200);
    return () => clearTimeout(t);
  }, [q]);
  const state = useData<{
    items: {
      uuid: string;
      name: string;
      rank: number | null;
      points: number;
    }[];
  }>("/api/v1/players?q=" + encodeURIComponent(search));
  return (
    <section className="page">
      <Heading
        eyebrow="FIND YOUR PEOPLE"
        title="玩家"
        description="搜索名称或 UUID。"
      />
      <label className="search-field player-search">
        <Icon name="search" />
        <input
          aria-label="搜索玩家"
          value={q}
          onChange={(e) => setQ(e.target.value)}
          placeholder="输入 Minecraft 玩家名称或 UUID…"
        />
        {q && (
          <button aria-label="清除玩家搜索" onClick={() => setQ("")}>
            ×
          </button>
        )}
      </label>
      <State {...state}>
        {state.data?.items.length ? (
          <div className="player-grid">
            {state.data.items.map((p) => (
              <a
                key={p.uuid}
                className="panel player-card"
                href={`/players/${p.uuid}`}
              >
                <Avatar name={p.name} />
                <div>
                  <h3>{p.name}</h3>
                  <p>
                    {p.rank
                      ? `#${p.rank} · ${number(p.points)} 积分`
                      : "尚无排名成绩"}
                  </p>
                </div>
                <Icon name="arrow" />
              </a>
            ))}
          </div>
        ) : (
          <Empty
            title={q ? "没有找到这位玩家" : "暂无玩家"}
            description={
              q
                ? "检查名称拼写；玩家需要先通过模组完成正版认证。"
                : "在模组中登录后即可查看资料。"
            }
            icon="users"
          />
        )}
      </State>
    </section>
  );
}
function Player({ uuid }: { uuid: string }) {
  const state = useData<{
    uuid: string;
    name: string;
    joinedAt: number;
    playCount: number;
    ranking: { rank: number; points: number; accuracy: number } | null;
    bestScores: Score[];
    recentScores: Score[];
  }>("/api/v1/players/" + encodeURIComponent(uuid));
  const [tab, setTab] = useState("best");
  const p = state.data;
  return (
    <section className="page">
      <a className="breadcrumb" href="/players">
        ← 玩家搜索
      </a>
      <State {...state}>
        {p && (
          <>
            <div className="profile-banner">
              <Avatar name={p.name} />
              <div>
                <span className="eyebrow">MINECRAFT PLAYER</span>
                <h1>{p.name}</h1>
                <p>{date(p.joinedAt)} 加入 · 已验证正版身份</p>
              </div>
              <span className="profile-rank">
                {p.ranking ? "#" + p.ranking.rank : "未排名"}
              </span>
            </div>
            <div className="stats-strip profile-stats">
              {[
                ["总积分", p.ranking ? number(p.ranking.points) : "—"],
                ["游玩次数", number(p.playCount)],
                ["排名谱面", p.bestScores.length],
                [
                  "平均准确率",
                  p.ranking ? p.ranking.accuracy.toFixed(2) + "%" : "—",
                ],
              ].map(([name, value]) => (
                <div className="stat-item" key={name}>
                  <div>
                    <strong>{value}</strong>
                    <span>{name}</span>
                  </div>
                </div>
              ))}
            </div>
            <div className="tabs section-tabs">
              <button
                className={tab === "best" ? "selected" : ""}
                onClick={() => setTab("best")}
              >
                最佳成绩
              </button>
              <button
                className={tab === "recent" ? "selected" : ""}
                onClick={() => setTab("recent")}
              >
                近期游玩
              </button>
            </div>
            <div className="panel">
              {(tab === "best" ? p.bestScores : p.recentScores).length ? (
                <ScoreTable
                  scores={tab === "best" ? p.bestScores : p.recentScores}
                  showMap
                />
              ) : (
                <Empty
                  title="暂无成绩"
                  description="这位玩家还没有可展示的成绩。"
                  icon="music"
                />
              )}
            </div>
          </>
        )}
      </State>
    </section>
  );
}
function ScorePage({ id }: { id: string }) {
  const state = useData<Score>("/api/v1/scores/" + encodeURIComponent(id));
  useEffect(() => {
    if (state.data?.status !== "pending") return;
    const t = setTimeout(state.reload, 2000);
    return () => clearTimeout(t);
  }, [state.data]);
  const s = state.data;
  const statuses: Record<string, string> = {
    pending: "验证中",
    valid: "已验证 · 排名成绩",
    unranked: "非排名成绩",
    rejected: "未通过验证",
  };
  return (
    <section className="page">
      <Heading eyebrow="PLAY RECORD" title="成绩详情" />
      <State {...state}>
        {s && (
          <div className="panel score-detail">
            <span className="badge">{statuses[s.status]}</span>
            <h1>
              <a href={`/beatmaps/${s.mapId}`}>{s.mapTitle}</a>
            </h1>
            <a href={`/players/${s.player.uuid}`} className="player-link">
              <Avatar name={s.player.name} />
              {s.player.name}
            </a>
            {s.result ? (
              <>
                <div className="score-hero">
                  <span className="grade">{s.result.rank}</span>
                  <div>
                    <span className="eyebrow">TOTAL SCORE</span>
                    <strong>{number(s.result.score)}</strong>
                  </div>
                  <div>
                    <span className="eyebrow">ACCURACY</span>
                    <b>{s.result.accuracy.toFixed(2)}%</b>
                  </div>
                  <div>
                    <span className="eyebrow">MAX COMBO</span>
                    <b>{s.result.maxCombo}×</b>
                  </div>
                </div>
                <div className="judgments">
                  {Object.entries(s.result.counts).map(([name, count]) => (
                    <div key={name} className={name}>
                      <span>{name.toUpperCase()}</span>
                      <strong>{count}</strong>
                    </div>
                  ))}
                </div>
                <p className="muted">
                  {s.result.passed ? "已通关" : "未通关"} · {date(s.createdAt)}
                </p>
              </>
            ) : (
              <Empty
                title={
                  s.status === "pending" ? "正在验证回放" : "成绩未通过验证"
                }
                description={
                  s.reason || "服务端正在根据回放重新计算判定与分数。"
                }
                icon="clock"
              />
            )}
          </div>
        )}
      </State>
    </section>
  );
}
function Download() {
  const release = useData<{
    modAvailable: boolean;
    modUrl: string | null;
    version: string;
  }>("/api/v1/releases");
  return (
    <section className="page">
      <Heading
        eyebrow="YOUR NEXT ADVENTURE"
        title="把节奏，带进 Minecraft"
        description="Fabric 1.21.11 · Java 21"
      />
      <div className="download-layout">
        <div className="panel download-main">
          <div className="download-logo">
            <Icon name="pick" size={54} />
          </div>
          <span className="badge">FABRIC · JAVA EDITION</span>
          <h2>MiningRhythms</h2>
          <p>为矿脉注入节奏。</p>
          <State {...release}>
            {release.data?.modAvailable ? (
              <a
                className="button primary"
                href={release.data.modUrl!}
                download
              >
                <Icon name="down" />
                下载模组 v{release.data.version}
              </a>
            ) : (
              <div className="availability">
                <span className="status-dot" />
                网站预览已开放 · 模组尚未发布
                <p>模组准备中。</p>
              </div>
            )}
          </State>
          <div className="requirements">
            <span>
              Minecraft <b>1.21.11</b>
            </span>
            <span>
              加载器 <b>Fabric</b>
            </span>
            <span>
              运行环境 <b>Java 21</b>
            </span>
          </div>
        </div>
        <div className="install-steps">
          <h3>准备开始</h3>
          {[
            {
              title: "准备正版 Minecraft",
              text: "使用启动器登录你的正版账号，选择 Java 版 1.21.11。",
            },
            {
              title: "安装 Fabric 与模组",
              text: "将下载的 JAR 放入游戏实例的 mods 文件夹。",
            },
            {
              title: "下载你喜欢的谱面",
              text: "模组内粘贴 osu! 链接，或拖入 .osz / .mrmap。",
            },
            {
              title: "让成绩留下来",
              text: "正版身份自动验证，在线通关后自动上传。",
            },
          ].map((step, i) => (
            <div className="install-step" key={step.title}>
              <span>{i + 1}</span>
              <div>
                <h4>{step.title}</h4>
                <p>{step.text}</p>
              </div>
            </div>
          ))}
          <a className="text-link" href="/guide">
            阅读游玩指南 <Icon name="arrow" size={16} />
          </a>
        </div>
      </div>
    </section>
  );
}
function Guide() {
  return (
    <section className="page">
      <Heading
        eyebrow="HOW TO PLAY"
        title="游玩指南"
        description="持镐，瞄准，跟上节拍。"
      />
      <div className="guide-grid">
        <article className="panel prose">
          <Icon name="pick" size={28} />
          <h2>开始挖矿</h2>
          <p>标题界面 → MiningRhythms → 选择谱面 → 游玩。</p>
          <p>
            模组会创建独立 Minecraft
            世界。转动视角，瞄准凸起的矿石：金矿单击，绿宝石矿长按，到尾音松开。迫近框收缩至矿石时击打。
          </p>
          <p>WASD 走动，经验条显示血量。Esc 暂停；osu! 谱面可在客户端转换、离线游玩。</p>
        </article>
        <article className="panel prose">
          <Icon name="spark" size={28} />
          <h2>判定</h2>
          <div className="judgment-list">
            {[
              ["PERFECT", "±35 ms", "10"],
              ["GREAT", "±80 ms", "8"],
              ["GOOD", "±140 ms", "5"],
              ["MISS", "超时", "0"],
            ].map(([name, time, points]) => (
              <div key={name} className={name.toLowerCase()}>
                <b>{name}</b>
                <span>{time}</span>
                <span>{points}</span>
              </div>
            ))}
          </div>
          <p>满分 10,000，长按头尾分别计分。HP 100，Miss 扣 10，归零结束。</p>
        </article>
        <article className="panel prose">
          <Icon name="cup" size={28} />
          <h2>排名</h2>
          <p>在线开始，通关后自动上传。暂停或辅助游玩不计入排行榜。</p>
          <p>单谱保留个人最佳；总榜累计各谱最佳分数。断网后自动重试上传。</p>
        </article>
        <article className="panel prose">
          <Icon name="users" size={28} />
          <h2>账号</h2>
          <p>
            使用启动器中的正版 Minecraft
            账号自动验证，无需注册。练习模式可离线游玩。
          </p>
          <p>网站无需登录，改名不影响已有成绩。</p>
        </article>
      </div>
    </section>
  );
}
function App() {
  const path = usePath(),
    audio = useAudio();
  const [menu, setMenu] = useState(false);
  useEffect(() => {
    setMenu(false);
    document.title =
      (
        {
          "/": "MiningRhythms · 让挖掘踩在节拍上",
          "/beatmaps": "谱面库 · MiningRhythms",
          "/rankings": "排行榜 · MiningRhythms",
          "/players": "玩家 · MiningRhythms",
          "/download": "下载 · MiningRhythms",
          "/guide": "游玩指南 · MiningRhythms",
        } as Record<string, string>
      )[path] || "MiningRhythms";
  }, [path]);
  const route = path.split("/").filter(Boolean);
  let page: React.ReactNode;
  if (path === "/") page = <Home audio={audio} />;
  else if (path === "/beatmaps") page = <Beatmaps audio={audio} />;
  else if (route[0] === "beatmaps" && route.length === 2)
    page = <BeatmapDetail key={path} id={route[1]} audio={audio} />;
  else if (path === "/rankings") page = <Rankings />;
  else if (path === "/players") page = <Players />;
  else if (route[0] === "players" && route.length === 2)
    page = <Player key={path} uuid={route[1]} />;
  else if (route[0] === "scores" && route.length === 2)
    page = <ScorePage key={path} id={route[1]} />;
  else if (path === "/download") page = <Download />;
  else if (path === "/guide") page = <Guide />;
  else
    page = (
      <section className="page">
        <Empty
          title="这条矿道还未开通"
          description="页面不存在，回到首页寻找新的节奏吧。"
          action={
            <a className="button primary" href="/">
              返回首页
            </a>
          }
        />
      </section>
    );
  return (
    <>
      <header className="site-header">
        <div className="header-inner">
          <a className="brand" href="/" aria-label="MiningRhythms 首页">
            <span className="brand-mark">
              <Icon name="pick" size={23} />
            </span>
            <span>
              Mining<span>Rhythms</span>
              <small>音律矿脉</small>
            </span>
          </a>
          <nav className={menu ? "open" : ""} aria-label="主导航">
            {[
              ["/beatmaps", "谱面库"],
              ["/rankings", "排行榜"],
              ["/players", "玩家"],
              ["/guide", "游玩指南"],
            ].map(([url, label]) => (
              <a
                key={url}
                className={path.startsWith(url) ? "active" : ""}
                href={url}
              >
                {label}
              </a>
            ))}
          </nav>
          <a className="header-download" href="/download">
            <Icon name="down" size={16} />
            下载客户端
          </a>
          <button
            className="menu-button"
            aria-label="切换导航"
            aria-expanded={menu}
            onClick={() => setMenu(!menu)}
          >
            <Icon name="menu" />
          </button>
        </div>
      </header>
      <main className="container">{page}</main>
      <footer className="footer">
        <div>
          <a className="footer-brand" href="/">
            MiningRhythms<span>让每一次挖掘，都有回响。</span>
          </a>
          <p>独立社区项目 · 非 Minecraft 官方产品。</p>
        </div>
        <div className="footer-links">
          <a href="/guide">游玩指南</a>
          <a href="/api/v1/openapi.json" target="_blank" rel="noreferrer">
            开发者 API <span>↗</span>
          </a>
          <span className="local-badge">
            <i />
            本地预览 · v0.1.0
          </span>
        </div>
      </footer>
      {(audio.current || audio.error) && (
        <div className="audio-dock" role="status">
          <span className={`mini-cover ${theme(audio.current?.id || "")}`}>
            <Icon name="music" />
          </span>
          <div>
            <strong>{audio.error || audio.current?.title}</strong>
            <span>
              {audio.error
                ? "请稍后重试"
                : "谱面音乐试听"}
            </span>
          </div>
          {audio.current && (
            <button
              aria-label={audio.playing ? "暂停音乐" : "播放音乐"}
              onClick={() => audio.play(audio.current!)}
            >
              <Icon name={audio.playing ? "pause" : "play"} />
            </button>
          )}
          <button aria-label="关闭播放器" onClick={audio.close}>
            ×
          </button>
        </div>
      )}
    </>
  );
}
createRoot(document.getElementById("root")!).render(<App />);
