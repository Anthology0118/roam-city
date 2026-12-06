import { useEffect, useMemo, useState } from "react";
import { fetchSpots } from "../api/client";
import type { Spot } from "../types";

interface Props {
  onLocateSpot?: (spotId: string) => void;
  onBookSpot?: (spotId: string) => void;
}

const CATS = ["全部", "自然山水", "人文历史", "古城古镇", "海岛海滨"];
const PAGE_SIZE = 36;

export function GalleryView({ onLocateSpot, onBookSpot }: Props) {
  const [spots, setSpots] = useState<Spot[]>([]);
  const [loading, setLoading] = useState(true);
  const [cat, setCat] = useState("全部");
  const [keyword, setKeyword] = useState("");
  const [mode, setMode] = useState<"highlight" | "all">("all");
  const [visibleCount, setVisibleCount] = useState(PAGE_SIZE);
  const [lightboxIdx, setLightboxIdx] = useState<number | null>(null);
  const [activePhotoIdx, setActivePhotoIdx] = useState(0);
  const [likedSet, setLikedSet] = useState<Record<string, boolean>>({});

  useEffect(() => {
    fetchSpots()
      .then((list) => setSpots(list))
      .finally(() => setLoading(false));
  }, []);

  const pool = useMemo(() => {
    const base =
      mode === "highlight"
        ? [...spots].sort((a, b) => b.rating - a.rating || b.views - a.views).slice(0, 96)
        : spots;
    const kw = keyword.trim().toLowerCase();
    return base.filter((s) => {
      if (cat !== "全部" && s.category !== cat) return false;
      if (kw) {
        const hay = `${s.name} ${s.city} ${s.category} ${s.description} ${s.tags.join(" ")}`.toLowerCase();
        if (!hay.includes(kw)) return false;
      }
      return true;
    });
  }, [spots, mode, cat, keyword]);

  const visible = useMemo(() => pool.slice(0, visibleCount), [pool, visibleCount]);

  useEffect(() => {
    setVisibleCount(PAGE_SIZE);
    setLightboxIdx(null);
  }, [cat, keyword, mode]);

  useEffect(() => {
    function onKey(e: KeyboardEvent) {
      if (lightboxIdx === null || visible.length === 0) return;
      if (e.key === "Escape") setLightboxIdx(null);
      else if (e.key === "ArrowRight") {
        setLightboxIdx((i) => (i === null ? null : (i + 1) % visible.length));
        setActivePhotoIdx(0);
      } else if (e.key === "ArrowLeft") {
        setLightboxIdx((i) => (i === null ? null : (i - 1 + visible.length) % visible.length));
        setActivePhotoIdx(0);
      }
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [lightboxIdx, visible.length]);

  const activeSpot = lightboxIdx !== null ? visible[lightboxIdx] : null;
  const activePhotos = activeSpot
    ? activeSpot.gallery && activeSpot.gallery.length > 0
      ? activeSpot.gallery
      : [activeSpot.scene]
    : [];

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 20 }}>
      <div className="hero-banner">
        <h1>山河实景视觉图集 · {spots.length || 766} 景 × {(spots.length || 766) * 3} 张高清实景</h1>
        <p>
          动态直连全国 {spots.length || 766} 处景点一景三视角摄影库；支持分品类筛选、实时检索、三视角全屏灯箱切换及一键联动 3D 沙盘与门票预约。
        </p>
      </div>

      <div className="panel" style={{ display: "flex", flexDirection: "column", gap: 12 }}>
        <div style={{ display: "flex", gap: 10, flexWrap: "wrap", alignItems: "center" }}>
          <input
            style={{ flex: "1 1 260px" }}
            placeholder="🔍 搜地标画廊：武汉、黄鹤楼、九寨沟、五大道、哈尔滨..."
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
          />
          <button
            type="button"
            className={`chip ${mode === "all" ? "active" : ""}`}
            onClick={() => setMode("all")}
          >
            🏔️ 全部地标画廊 ({spots.length})
          </button>
          <button
            type="button"
            className={`chip ${mode === "highlight" ? "active" : ""}`}
            onClick={() => setMode("highlight")}
          >
            ✨ 口碑精选 Top96
          </button>
        </div>

        <div className="chips" style={{ marginBottom: 0 }}>
          {CATS.map((c) => (
            <button
              key={c}
              type="button"
              className={`chip ${cat === c ? "active" : ""}`}
              onClick={() => setCat(c)}
            >
              {c}
            </button>
          ))}
          <span style={{ marginLeft: "auto", fontSize: "0.85rem", color: "var(--ink-soft)" }}>
            已匹配 {pool.length} 处地标 · 当前显示 {visible.length} 处
          </span>
        </div>
      </div>

      {loading && <div className="panel">正在加载全国实景摄影库...</div>}

      <div className="card-grid">
        {visible.map((s, idx) => {
          const liked = !!likedSet[s.id];
          const photoCount = s.gallery?.length || 3;
          return (
            <article className="spot-card" key={s.id} style={{ cursor: "pointer" }}>
              <div
                className="spot-media"
                onClick={() => {
                  setLightboxIdx(idx);
                  setActivePhotoIdx(0);
                }}
              >
                <img src={`/scenes/${s.scene}`} alt={s.name} loading="lazy" />
                <div className="spot-media-overlay" />
                <div className="spot-media-top">
                  <span className="spot-glass-badge">{s.category}</span>
                  <span className="spot-glass-badge">{photoCount} 视角</span>
                </div>
                <div className="spot-media-bottom">
                  <span>📍 {s.city}</span>
                  <span>⭐ {s.rating}</span>
                </div>
              </div>
              <div className="spot-card-body" style={{ padding: "14px 16px" }}>
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 8 }}>
                  <h3
                    style={{ fontSize: "1.04rem" }}
                    onClick={() => {
                      setLightboxIdx(idx);
                      setActivePhotoIdx(0);
                    }}
                  >
                    {s.name}
                  </h3>
                  <button
                    type="button"
                    className="chip"
                    style={{
                      padding: "3px 10px",
                      fontSize: "0.78rem",
                      color: liked ? "#e11d48" : undefined,
                      borderColor: liked ? "#fda4af" : undefined,
                      background: liked ? "#fff1f2" : undefined,
                    }}
                    onClick={() => setLikedSet((prev) => ({ ...prev, [s.id]: !prev[s.id] }))}
                  >
                    ♥ {Math.round(s.views / 40) + (liked ? 1 : 0)}
                  </button>
                </div>
              </div>
            </article>
          );
        })}
      </div>

      {visible.length < pool.length && (
        <div style={{ display: "flex", justifyContent: "center", gap: 10 }}>
          <button
            type="button"
            className="btn btn-outline"
            onClick={() => setVisibleCount((c) => Math.min(pool.length, c + PAGE_SIZE))}
          >
            加载更多 ({pool.length - visible.length} 处剩余)
          </button>
          <button type="button" className="btn btn-primary" onClick={() => setVisibleCount(pool.length)}>
            展开全部 {pool.length} 处
          </button>
        </div>
      )}

      {activeSpot && (
        <div className="modal-backdrop" onClick={() => setLightboxIdx(null)}>
          <div className="modal-card" style={{ maxWidth: 840 }} onClick={(e) => e.stopPropagation()}>
            <img
              src={`/scenes/${activePhotos[activePhotoIdx] || activeSpot.scene}`}
              alt={activeSpot.name}
              style={{ width: "100%", maxHeight: 460, objectFit: "cover", display: "block" }}
            />
            {activePhotos.length > 1 && (
              <div style={{ display: "flex", gap: 8, padding: "10px 20px 0", flexWrap: "wrap" }}>
                {activePhotos.map((fn, pi) => (
                  <button
                    key={fn}
                    type="button"
                    onClick={() => setActivePhotoIdx(pi)}
                    style={{
                      padding: 0,
                      border: pi === activePhotoIdx ? "2px solid var(--teal-700)" : "2px solid transparent",
                      borderRadius: 8,
                      overflow: "hidden",
                      cursor: "pointer",
                      background: "none",
                    }}
                  >
                    <img
                      src={`/scenes/${fn}`}
                      alt={`${activeSpot.name}-${pi + 1}`}
                      style={{ width: 76, height: 50, objectFit: "cover", display: "block" }}
                    />
                  </button>
                ))}
              </div>
            )}
            <div
              style={{
                padding: 20,
                display: "flex",
                justifyContent: "space-between",
                alignItems: "center",
                gap: 12,
                flexWrap: "wrap",
              }}
            >
              <div>
                <h3 style={{ fontSize: "1.2rem" }}>
                  {activeSpot.name}（视角 {activePhotoIdx + 1}/{activePhotos.length}）
                </h3>
                <div style={{ fontSize: "0.88rem", color: "var(--ink-soft)", marginTop: 2 }}>
                  {activeSpot.category} · {activeSpot.city} · ⭐ {activeSpot.rating} · 方向键 ← / → 切换景别
                </div>
              </div>
              <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
                {onLocateSpot && (
                  <button
                    className="btn btn-outline"
                    type="button"
                    onClick={() => {
                      const sid = activeSpot.id;
                      setLightboxIdx(null);
                      onLocateSpot(sid);
                    }}
                  >
                    🗺️ 3D 定位
                  </button>
                )}
                {onBookSpot && (
                  <button
                    className="btn btn-outline"
                    type="button"
                    onClick={() => {
                      const sid = activeSpot.id;
                      setLightboxIdx(null);
                      onBookSpot(sid);
                    }}
                  >
                    🎫 预约门票
                  </button>
                )}
                <button
                  className="btn btn-outline"
                  type="button"
                  onClick={() => {
                    setLightboxIdx((i) => (i === null ? null : (i - 1 + visible.length) % visible.length));
                    setActivePhotoIdx(0);
                  }}
                >
                  ← 上一景
                </button>
                <button
                  className="btn btn-outline"
                  type="button"
                  onClick={() => {
                    setLightboxIdx((i) => (i === null ? null : (i + 1) % visible.length));
                    setActivePhotoIdx(0);
                  }}
                >
                  下一景 →
                </button>
                <button className="btn btn-primary" type="button" onClick={() => setLightboxIdx(null)}>
                  关闭
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
