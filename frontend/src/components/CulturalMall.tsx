import { useEffect, useMemo, useState } from "react";
import { fetchPickupPoints, fetchProducts } from "../api/client";
import type { MallProduct, PickupPoint } from "../types";

interface Props {
  onLocateSpot?: (spotId: string) => void;
  onBookSpot?: (spotId: string) => void;
}

interface CartEntry {
  product: MallProduct;
  spec: string;
  qty: number;
}

interface CouponTemplate {
  id: string;
  title: string;
  threshold: number;
  discount: number;
  desc: string;
}

interface WebMallOrder {
  orderNo: string;
  createdAt: string;
  mode: "EXPRESS" | "PICKUP";
  pickupPoint?: PickupPoint;
  pickupCode?: string;
  itemsSummary: string;
  totalAmount: number;
  discountAmount: number;
}

const COUPONS: CouponTemplate[] = [
  { id: "cp_new_15", title: "新人文旅专享券", threshold: 99, discount: 15, desc: "商城全品类满 ¥99 立减 ¥15" },
  { id: "cp_pickup_10", title: "景区自提立减券", threshold: 59, discount: 10, desc: "18城景区驿站自提满 ¥59 减 ¥10" },
  { id: "cp_central_20", title: "荆楚湘韵风物券", threshold: 119, discount: 20, desc: "满 ¥119 减 ¥20，华中/津门风物通用" },
  { id: "cp_intangible_25", title: "非遗手作专享券", threshold: 129, discount: 25, desc: "非遗手作馆满 ¥129 立减 ¥25" },
  { id: "cp_culture_35", title: "山河文创满减券", threshold: 199, discount: 35, desc: "满 ¥199 减 ¥35，自提快递通用" },
  { id: "cp_gear_45", title: "高原户外装备券", threshold: 249, discount: 45, desc: "极地户外馆满 ¥249 立减 ¥45" },
  { id: "cp_vip_60", title: "精选礼盒大额券", threshold: 299, discount: 60, desc: "满 ¥299 立减 ¥60，礼盒组合专属" },
  { id: "cp_festival_80", title: "山河臻享满减券", threshold: 399, discount: 80, desc: "满 ¥399 减 ¥80，全场联动立享" },
];

const PAVILIONS = [
  { id: "博物馆文创", badge: "文创馆", desc: "故宫 / 黄鹤楼 / 湘博 / 敦煌", color: "#0f766e" },
  { id: "地方特产", badge: "风物馆", desc: "热干面 / 单丛 / 十八街麻花", color: "#b45309" },
  { id: "非遗手作", badge: "非遗馆", desc: "泥人张 / 汉绣 / 云锦 / 扎染", color: "#9333ea" },
  { id: "户外装备", badge: "户外馆", desc: "冲锋衣 / 碳纤登山杖 / 氧气瓶", color: "#0369a1" },
];

const CART_KEY = "roam_web_cart_v1";
const COUPON_KEY = "roam_web_coupons_v1";
const ORDER_KEY = "roam_web_orders_v1";

export function CulturalMall({ onLocateSpot, onBookSpot }: Props) {
  const [products, setProducts] = useState<MallProduct[]>([]);
  const [stations, setStations] = useState<PickupPoint[]>([]);
  const [loading, setLoading] = useState(true);
  const [err, setErr] = useState("");

  const [category, setCategory] = useState<string>("全部");
  const [flashOnly, setFlashOnly] = useState(false);
  const [keyword, setKeyword] = useState("");
  const [sortBy, setSortBy] = useState<"default" | "sales" | "price_asc" | "price_desc">("default");
  const [countdownSec, setCountdownSec] = useState(2 * 3600 + 48 * 60 + 30);

  const [activeProd, setActiveProd] = useState<MallProduct | null>(null);
  const [activeSpec, setActiveSpec] = useState("");
  const [activeQty, setActiveQty] = useState(1);

  const [cart, setCart] = useState<CartEntry[]>(() => {
    try {
      const raw = localStorage.getItem(CART_KEY);
      return raw ? JSON.parse(raw) : [];
    } catch {
      return [];
    }
  });
  const [claimedCoupons, setClaimedCoupons] = useState<string[]>(() => {
    try {
      const raw = localStorage.getItem(COUPON_KEY);
      return raw ? JSON.parse(raw) : ["cp_new_15", "cp_culture_35"];
    } catch {
      return ["cp_new_15", "cp_culture_35"];
    }
  });
  const [orders, setOrders] = useState<WebMallOrder[]>(() => {
    try {
      const raw = localStorage.getItem(ORDER_KEY);
      return raw ? JSON.parse(raw) : [];
    } catch {
      return [];
    }
  });

  const [showCart, setShowCart] = useState(false);
  const [showCoupons, setShowCoupons] = useState(false);
  const [showStations, setShowStations] = useState(false);
  const [deliveryMode, setDeliveryMode] = useState<"EXPRESS" | "PICKUP">("PICKUP");
  const [selectedStationId, setSelectedStationId] = useState("pk_wuhan_yellowcrane");
  const [toastMsg, setToastMsg] = useState("");

  useEffect(() => {
    Promise.all([fetchProducts(), fetchPickupPoints()])
      .then(([pList, sList]) => {
        setProducts(pList);
        setStations(sList);
        if (sList.length && !sList.some((s) => s.id === selectedStationId)) {
          setSelectedStationId(sList[0].id);
        }
      })
      .catch((e) => setErr(e instanceof Error ? e.message : "加载商城失败"))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    const t = window.setInterval(() => {
      setCountdownSec((s) => (s > 1 ? s - 1 : 3 * 3600));
    }, 1000);
    return () => window.clearInterval(t);
  }, []);

  useEffect(() => {
    try {
      localStorage.setItem(CART_KEY, JSON.stringify(cart));
    } catch {
      /* ignore */
    }
  }, [cart]);

  useEffect(() => {
    try {
      localStorage.setItem(COUPON_KEY, JSON.stringify(claimedCoupons));
    } catch {
      /* ignore */
    }
  }, [claimedCoupons]);

  useEffect(() => {
    try {
      localStorage.setItem(ORDER_KEY, JSON.stringify(orders));
    } catch {
      /* ignore */
    }
  }, [orders]);

  useEffect(() => {
    if (!toastMsg) return;
    const t = window.setTimeout(() => setToastMsg(""), 2800);
    return () => window.clearTimeout(t);
  }, [toastMsg]);

  const counts = useMemo(() => {
    const map: Record<string, number> = { 全部: products.length, flash: 0 };
    for (const p of products) {
      map[p.category] = (map[p.category] || 0) + 1;
      if (p.isFlashSale) map.flash++;
    }
    return map;
  }, [products]);

  const filtered = useMemo(() => {
    const kw = keyword.trim().toLowerCase();
    const list = products.filter((p) => {
      if (category !== "全部" && p.category !== category) return false;
      if (flashOnly && !p.isFlashSale) return false;
      if (kw) {
        const hay = `${p.title} ${p.subtitle} ${p.origin} ${p.category} ${p.desc} ${p.tags.join(" ")}`.toLowerCase();
        if (!hay.includes(kw)) return false;
      }
      return true;
    });
    if (sortBy === "sales") return [...list].sort((a, b) => b.sales - a.sales);
    if (sortBy === "price_asc") return [...list].sort((a, b) => a.price - b.price);
    if (sortBy === "price_desc") return [...list].sort((a, b) => b.price - a.price);
    return list;
  }, [products, category, flashOnly, keyword, sortBy]);

  const cartCount = useMemo(() => cart.reduce((acc, item) => acc + item.qty, 0), [cart]);
  const cartRawTotal = useMemo(() => cart.reduce((acc, item) => acc + item.product.price * item.qty, 0), [cart]);
  const bestCoupon = useMemo(() => {
    let best: CouponTemplate | null = null;
    for (const c of COUPONS) {
      if (!claimedCoupons.includes(c.id)) continue;
      if (cartRawTotal >= c.threshold && (!best || c.discount > best.discount)) best = c;
    }
    return best;
  }, [claimedCoupons, cartRawTotal]);

  const fmtCountdown = `${String(Math.floor(countdownSec / 3600)).padStart(2, "0")}:${String(
    Math.floor((countdownSec % 3600) / 60),
  ).padStart(2, "0")}:${String(countdownSec % 60).padStart(2, "0")}`;

  function openDetail(p: MallProduct) {
    setActiveProd(p);
    setActiveSpec(p.specs?.[0] || "标准款");
    setActiveQty(1);
  }

  function addToCart(p: MallProduct, spec: string, qty: number) {
    setCart((prev) => {
      const idx = prev.findIndex((it) => it.product.id === p.id && it.spec === spec);
      if (idx >= 0) {
        const copy = [...prev];
        copy[idx] = { ...copy[idx], qty: copy[idx].qty + qty };
        return copy;
      }
      return [...prev, { product: p, spec, qty }];
    });
    setToastMsg(`已加入购物车：${p.title}（${spec} × ${qty}）`);
  }

  function checkoutCart() {
    if (!cart.length) return;
    const discount = bestCoupon ? bestCoupon.discount : 0;
    const totalAmount = Math.max(1, cartRawTotal - discount);
    const station = stations.find((s) => s.id === selectedStationId);
    const code = deliveryMode === "PICKUP" ? String(100000 + Math.floor(Math.random() * 900000)) : undefined;
    const order: WebMallOrder = {
      orderNo: `SH${Math.floor(10000000 + Math.random() * 89999999)}`,
      createdAt: new Date().toLocaleString("zh-CN", { hour12: false }),
      mode: deliveryMode,
      pickupPoint: deliveryMode === "PICKUP" ? station : undefined,
      pickupCode: code,
      itemsSummary: cart.map((it) => `${it.product.title}×${it.qty}`).join("、"),
      totalAmount,
      discountAmount: discount,
    };
    setOrders((prev) => [order, ...prev]);
    setCart([]);
    setToastMsg(
      code
        ? `下单成功！6 位核验自提码：${code}（${station?.name || "景区驿站"}）`
        : `下单成功！订单 ${order.orderNo} 将尽快快递发出`,
    );
  }

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 18 }}>
      <div className="hero-banner">
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 16, flexWrap: "wrap" }}>
          <div>
            <h1>山河文旅严选商城 · {products.length || 64} 款文创非遗与极地装备</h1>
            <p>
              联动全国 766 处精选地标与 18 城景区自提驿站：线上下单可享 6 位数字核验码免提货负重，支持 8 张满减神券自动抵扣。
            </p>
          </div>
          <div style={{ display: "flex", gap: 8, flexWrap: "wrap", alignItems: "center" }}>
            <span className="spot-glass-badge" style={{ background: "rgba(254,240,138,0.22)", color: "#fef08a" }}>
              ⚡ 限时特惠 {fmtCountdown}
            </span>
            <button type="button" className="btn btn-outline" onClick={() => setShowCoupons(true)}>
              🎟️ 领券中心 ({COUPONS.length})
            </button>
            <button type="button" className="btn btn-outline" onClick={() => setShowStations(true)}>
              📍 18 城自提驿站
            </button>
            <button type="button" className="btn btn-primary" onClick={() => setShowCart(true)}>
              🛒 购物车 ({cartCount})
            </button>
          </div>
        </div>
      </div>

      {toastMsg && (
        <div
          className="panel"
          style={{
            background: "#ecfdf5",
            borderColor: "#6ee7b7",
            color: "#065f46",
            padding: "10px 14px",
            fontWeight: 600,
          }}
        >
          ✓ {toastMsg}
        </div>
      )}

      {/* 4 Thematic Pavilions */}
      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(220px, 1fr))", gap: 12 }}>
        {PAVILIONS.map((pv) => {
          const active = category === pv.id && !flashOnly;
          return (
            <button
              key={pv.id}
              type="button"
              className="panel"
              onClick={() => {
                setCategory(active ? "全部" : pv.id);
                setFlashOnly(false);
              }}
              style={{
                textAlign: "left",
                cursor: "pointer",
                padding: "14px 16px",
                borderColor: active ? pv.color : undefined,
                background: active ? "rgba(15,118,110,0.06)" : undefined,
              }}
            >
              <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
                <strong style={{ fontSize: "1rem", color: pv.color }}>{pv.id}</strong>
                <span className="chip" style={{ padding: "2px 8px", fontSize: "0.75rem" }}>
                  {counts[pv.id] || 0} 件
                </span>
              </div>
              <div style={{ fontSize: "0.82rem", color: "var(--ink-soft)", marginTop: 4 }}>{pv.desc}</div>
            </button>
          );
        })}
      </div>

      {/* Filters */}
      <div className="panel" style={{ display: "flex", flexDirection: "column", gap: 12 }}>
        <div style={{ display: "flex", gap: 10, flexWrap: "wrap", alignItems: "center" }}>
          <input
            style={{ flex: "1 1 260px" }}
            placeholder="🔍 搜索商品、非遗手艺、产地城市（如：黄鹤楼、热干面、泥人张、汉绣、登山杖）..."
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
          />
          <button
            type="button"
            className={`chip ${flashOnly ? "active" : ""}`}
            onClick={() => setFlashOnly((v) => !v)}
          >
            🔥 仅看秒杀 ({counts.flash || 0})
          </button>
          <select value={sortBy} onChange={(e) => setSortBy(e.target.value as typeof sortBy)} style={{ width: 150 }}>
            <option value="default">默认精选排序</option>
            <option value="sales">按月销从高到低</option>
            <option value="price_asc">按价格从低到高</option>
            <option value="price_desc">按价格从高到低</option>
          </select>
        </div>

        <div className="chips" style={{ marginBottom: 0 }}>
          {["全部", "博物馆文创", "地方特产", "非遗手作", "户外装备"].map((c) => (
            <button
              key={c}
              type="button"
              className={`chip ${category === c ? "active" : ""}`}
              onClick={() => setCategory(c)}
            >
              {c} ({counts[c] || 0})
            </button>
          ))}
          <span style={{ marginLeft: "auto", fontSize: "0.85rem", color: "var(--ink-soft)" }}>
            共展示 {filtered.length} 件好物
          </span>
        </div>
      </div>

      {err && <div style={{ color: "#c8321e" }}>{err}</div>}
      {loading && <div className="panel">正在加载商城商品与 18 城景区驿站...</div>}

      <div className="card-grid">
        {filtered.map((p) => (
          <article className="spot-card" key={p.id}>
            <div className="spot-media" style={{ cursor: "pointer" }} onClick={() => openDetail(p)}>
              <img src={p.image_jpg} alt={p.title} loading="lazy" />
              <div className="spot-media-overlay" />
              <div className="spot-media-top">
                <span className="spot-glass-badge">{p.category}</span>
                {p.isFlashSale && (
                  <span className="spot-glass-badge" style={{ background: "rgba(220,38,38,0.85)", color: "#fff" }}>
                    🔥 秒杀直降
                  </span>
                )}
              </div>
              <div className="spot-media-bottom">
                <span>📍 {p.origin}</span>
                <span>⭐ {p.rating} · 月销 {p.sales}</span>
              </div>
            </div>

            <div className="spot-card-body">
              <h3 style={{ fontSize: "1.02rem", cursor: "pointer" }} onClick={() => openDetail(p)}>
                {p.title}
              </h3>
              <p className="spot-desc">{p.subtitle} — {p.desc}</p>
              <div className="spot-tags">
                {p.tags.map((t) => (
                  <span key={t} className="tag">
                    {t}
                  </span>
                ))}
              </div>
              <div className="spot-card-actions" style={{ alignItems: "center" }}>
                <div>
                  <strong style={{ fontSize: "1.15rem", color: "#dc2626" }}>¥{p.price}</strong>
                  <span style={{ marginLeft: 6, textDecoration: "line-through", fontSize: "0.82rem", color: "var(--ink-soft)" }}>
                    ¥{p.originalPrice}
                  </span>
                </div>
                <div style={{ display: "flex", gap: 6 }}>
                  {onLocateSpot && (
                    <button
                      type="button"
                      className="btn btn-outline"
                      style={{ padding: "5px 9px", fontSize: "0.8rem" }}
                      onClick={() => onLocateSpot(p.spotId)}
                    >
                      🗺️ 地标
                    </button>
                  )}
                  <button
                    type="button"
                    className="btn btn-primary"
                    style={{ padding: "5px 11px", fontSize: "0.8rem" }}
                    onClick={() => addToCart(p, p.specs?.[0] || "标准款", 1)}
                  >
                    + 加购
                  </button>
                </div>
              </div>
            </div>
          </article>
        ))}
      </div>

      {/* Product Detail Modal */}
      {activeProd && (
        <div className="modal-backdrop" onClick={() => setActiveProd(null)}>
          <div className="modal-card" style={{ maxWidth: 680 }} onClick={(e) => e.stopPropagation()}>
            <img
              src={activeProd.image_jpg}
              alt={activeProd.title}
              style={{ width: "100%", height: 280, objectFit: "cover", display: "block" }}
            />
            <div style={{ padding: 20, display: "flex", flexDirection: "column", gap: 12 }}>
              <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 12 }}>
                <div>
                  <span className="tag">{activeProd.category} · {activeProd.origin}</span>
                  <h2 style={{ marginTop: 6 }}>{activeProd.title}</h2>
                  <div style={{ fontSize: "0.86rem", color: "var(--ink-soft)" }}>{activeProd.subtitle}</div>
                </div>
                <div style={{ textAlign: "right" }}>
                  <div style={{ fontSize: "1.4rem", fontWeight: 700, color: "#dc2626" }}>¥{activeProd.price}</div>
                  <div style={{ fontSize: "0.82rem", textDecoration: "line-through", color: "var(--ink-soft)" }}>
                    ¥{activeProd.originalPrice}
                  </div>
                </div>
              </div>

              <p style={{ lineHeight: 1.65 }}>{activeProd.desc}</p>

              <div>
                <div style={{ fontSize: "0.85rem", fontWeight: 600, marginBottom: 6 }}>选择规格：</div>
                <div className="chips" style={{ marginBottom: 0 }}>
                  {activeProd.specs.map((sp) => (
                    <button
                      key={sp}
                      type="button"
                      className={`chip ${activeSpec === sp ? "active" : ""}`}
                      onClick={() => setActiveSpec(sp)}
                    >
                      {sp}
                    </button>
                  ))}
                </div>
              </div>

              <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 10, flexWrap: "wrap" }}>
                <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
                  <span style={{ fontSize: "0.85rem", fontWeight: 600 }}>数量：</span>
                  <button type="button" className="btn btn-outline" onClick={() => setActiveQty((q) => Math.max(1, q - 1))}>
                    -
                  </button>
                  <strong>{activeQty}</strong>
                  <button type="button" className="btn btn-outline" onClick={() => setActiveQty((q) => Math.min(20, q + 1))}>
                    +
                  </button>
                </div>
                <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
                  {onLocateSpot && (
                    <button
                      type="button"
                      className="btn btn-outline"
                      onClick={() => {
                        setActiveProd(null);
                        onLocateSpot(activeProd.spotId);
                      }}
                    >
                      🗺️ 3D 沙盘看关联景区
                    </button>
                  )}
                  {onBookSpot && (
                    <button
                      type="button"
                      className="btn btn-outline"
                      onClick={() => {
                        setActiveProd(null);
                        onBookSpot(activeProd.spotId);
                      }}
                    >
                      🎫 预约景区门票
                    </button>
                  )}
                  <button
                    type="button"
                    className="btn btn-primary"
                    onClick={() => {
                      addToCart(activeProd, activeSpec, activeQty);
                      setActiveProd(null);
                      setShowCart(true);
                    }}
                  >
                    加入购物车并结算 (¥{activeProd.price * activeQty})
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Coupon Center Modal */}
      {showCoupons && (
        <div className="modal-backdrop" onClick={() => setShowCoupons(false)}>
          <div className="modal-card" style={{ maxWidth: 640, padding: 22 }} onClick={(e) => e.stopPropagation()}>
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 14 }}>
              <h3>🎟️ 山河行领券中心（{claimedCoupons.length} / {COUPONS.length} 已领）</h3>
              <div style={{ display: "flex", gap: 8 }}>
                <button
                  type="button"
                  className="btn btn-primary"
                  onClick={() => {
                    setClaimedCoupons(COUPONS.map((c) => c.id));
                    setToastMsg(`已一键领取全部 ${COUPONS.length} 张满减神券！`);
                  }}
                >
                  一键全部领取
                </button>
                <button type="button" className="btn btn-outline" onClick={() => setShowCoupons(false)}>
                  关闭
                </button>
              </div>
            </div>
            <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(260px, 1fr))", gap: 10 }}>
              {COUPONS.map((c) => {
                const owned = claimedCoupons.includes(c.id);
                return (
                  <div
                    key={c.id}
                    style={{
                      border: "1px dashed #f59e0b",
                      borderRadius: 12,
                      padding: 12,
                      background: owned ? "#fffbeb" : "#fff",
                      display: "flex",
                      justifyContent: "space-between",
                      alignItems: "center",
                      gap: 10,
                    }}
                  >
                    <div>
                      <strong style={{ color: "#b45309", fontSize: "1.1rem" }}>¥{c.discount}</strong>{" "}
                      <span style={{ fontWeight: 600 }}>{c.title}</span>
                      <div style={{ fontSize: "0.78rem", color: "var(--ink-soft)", marginTop: 2 }}>{c.desc}</div>
                    </div>
                    <button
                      type="button"
                      className={`btn ${owned ? "btn-outline" : "btn-primary"}`}
                      disabled={owned}
                      style={{ padding: "5px 10px", fontSize: "0.8rem" }}
                      onClick={() => setClaimedCoupons((prev) => (prev.includes(c.id) ? prev : [...prev, c.id]))}
                    >
                      {owned ? "已领取" : "领取"}
                    </button>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {/* 18 Pickup Stations Modal */}
      {showStations && (
        <div className="modal-backdrop" onClick={() => setShowStations(false)}>
          <div
            className="modal-card"
            style={{ maxWidth: 760, maxHeight: "82vh", overflow: "auto", padding: 22 }}
            onClick={(e) => e.stopPropagation()}
          >
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 14 }}>
              <h3>📍 全国 {stations.length} 城景区见面自提驿站</h3>
              <button type="button" className="btn btn-outline" onClick={() => setShowStations(false)}>
                关闭
              </button>
            </div>
            <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(290px, 1fr))", gap: 10 }}>
              {stations.map((st) => (
                <div key={st.id} style={{ border: "1px solid var(--line)", borderRadius: 12, padding: 12 }}>
                  <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
                    <strong>{st.name}</strong>
                    <span className="tag">{st.city}</span>
                  </div>
                  <div style={{ fontSize: "0.82rem", color: "var(--ink-soft)", marginTop: 4 }}>{st.address}</div>
                  <div style={{ fontSize: "0.78rem", color: "var(--teal-700)", marginTop: 4 }}>
                    🕒 {st.business_hours} · ☎️ {st.contact_phone}
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Cart & Orders Modal */}
      {showCart && (
        <div className="modal-backdrop" onClick={() => setShowCart(false)}>
          <div
            className="modal-card"
            style={{ maxWidth: 720, maxHeight: "86vh", overflow: "auto", padding: 22 }}
            onClick={(e) => e.stopPropagation()}
          >
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 14 }}>
              <h3>🛒 购物袋与自提结算 ({cartCount} 件)</h3>
              <button type="button" className="btn btn-outline" onClick={() => setShowCart(false)}>
                关闭
              </button>
            </div>

            {cart.length === 0 ? (
              <p style={{ color: "var(--ink-soft)" }}>购物袋暂无待结算商品，挑几件地标文创与装备吧。</p>
            ) : (
              <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
                {cart.map((it) => (
                  <div
                    key={`${it.product.id}-${it.spec}`}
                    style={{
                      display: "flex",
                      alignItems: "center",
                      gap: 12,
                      border: "1px solid var(--line)",
                      borderRadius: 10,
                      padding: 10,
                    }}
                  >
                    <img
                      src={it.product.image_jpg}
                      alt={it.product.title}
                      style={{ width: 64, height: 48, objectFit: "cover", borderRadius: 8 }}
                    />
                    <div style={{ flex: 1 }}>
                      <strong style={{ fontSize: "0.94rem" }}>{it.product.title}</strong>
                      <div style={{ fontSize: "0.8rem", color: "var(--ink-soft)" }}>
                        {it.spec} · ¥{it.product.price}/件
                      </div>
                    </div>
                    <div style={{ display: "flex", alignItems: "center", gap: 6 }}>
                      <button
                        type="button"
                        className="btn btn-outline"
                        style={{ padding: "2px 8px" }}
                        onClick={() =>
                          setCart((prev) =>
                            prev
                              .map((x) =>
                                x.product.id === it.product.id && x.spec === it.spec ? { ...x, qty: x.qty - 1 } : x,
                              )
                              .filter((x) => x.qty > 0),
                          )
                        }
                      >
                        -
                      </button>
                      <span>{it.qty}</span>
                      <button
                        type="button"
                        className="btn btn-outline"
                        style={{ padding: "2px 8px" }}
                        onClick={() => addToCart(it.product, it.spec, 1)}
                      >
                        +
                      </button>
                    </div>
                  </div>
                ))}

                <div style={{ border: "1px solid var(--line)", borderRadius: 12, padding: 12, marginTop: 6 }}>
                  <div style={{ display: "flex", gap: 8, marginBottom: 10 }}>
                    <button
                      type="button"
                      className={`chip ${deliveryMode === "PICKUP" ? "active" : ""}`}
                      onClick={() => setDeliveryMode("PICKUP")}
                    >
                      📍 18城景区见面自提（立出 6 位核验码）
                    </button>
                    <button
                      type="button"
                      className={`chip ${deliveryMode === "EXPRESS" ? "active" : ""}`}
                      onClick={() => setDeliveryMode("EXPRESS")}
                    >
                      📦 顺丰快递直邮到家
                    </button>
                  </div>

                  {deliveryMode === "PICKUP" && stations.length > 0 && (
                    <label style={{ display: "block", marginBottom: 10 }}>
                      选择取货驿站
                      <select value={selectedStationId} onChange={(e) => setSelectedStationId(e.target.value)}>
                        {stations.map((s) => (
                          <option key={s.id} value={s.id}>
                            {s.city} · {s.name} ({s.business_hours})
                          </option>
                        ))}
                      </select>
                    </label>
                  )}

                  <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 8 }}>
                    <div style={{ fontSize: "0.88rem" }}>
                      原价 ¥{cartRawTotal}
                      {bestCoupon ? ` · 自动匹配「${bestCoupon.title}」-¥${bestCoupon.discount}` : " · 暂无可用满减券"}
                    </div>
                    <button type="button" className="btn btn-primary" onClick={checkoutCart}>
                      立即支付 ¥{Math.max(1, cartRawTotal - (bestCoupon?.discount || 0))}
                    </button>
                  </div>
                </div>
              </div>
            )}

            {orders.length > 0 && (
              <div style={{ marginTop: 18 }}>
                <h4 style={{ marginBottom: 8 }}>近期商城订单（{orders.length} 笔）</h4>
                <div style={{ display: "flex", flexDirection: "column", gap: 8 }}>
                  {orders.slice(0, 6).map((o) => (
                    <div key={o.orderNo} style={{ border: "1px solid var(--line)", borderRadius: 10, padding: 10 }}>
                      <div style={{ display: "flex", justifyContent: "space-between", fontSize: "0.88rem" }}>
                        <strong>{o.orderNo}</strong>
                        <span style={{ color: "var(--teal-700)", fontWeight: 600 }}>
                          {o.pickupCode ? `自提核验码 ${o.pickupCode}` : "快递待揽收"} · 实付 ¥{o.totalAmount}
                        </span>
                      </div>
                      <div style={{ fontSize: "0.8rem", color: "var(--ink-soft)", marginTop: 2 }}>
                        {o.itemsSummary}
                        {o.pickupPoint ? ` · ${o.pickupPoint.name}` : ""}
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
