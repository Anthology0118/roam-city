import { geoMercator } from "d3-geo";
import * as THREE from "three";
import { OrbitControls } from "three/examples/jsm/controls/OrbitControls.js";
import chinaGeoJson from "china-map-geojson/lib/china.js";
import {
  buildExtrudedChinaProvinces,
  classifyChinaClimate,
  climateToColor,
  elevationToWorldY,
  getSpotWorldY,
  holoToColor,
  PROJ_H,
  PROJ_W,
  PROVINCE_MEAN_ELEVATION,
  sampleChinaElevationMeters,
  TerrainColorMode,
  toWorldXZ,
} from "./utils/chinaTerrain";

declare global {
  interface Window {
    AndroidBridge?: {
      onSpotSelected?: (jsonStr: string) => void;
      onProvinceHover?: (jsonStr: string) => void;
      onFlightStep?: (jsonStr: string) => void;
      onMapReady?: () => void;
    };
    RoamMap?: {
      setSpots: (spotsJson: string | SpotItem[]) => void;
      setRoute: (routeJson: string | RouteStop[] | { days?: Array<{ day?: string; stops?: RouteStop[] }> }) => void;
      setMode: (mode: TerrainColorMode) => void;
      setShowLabels: (show: boolean) => void;
      setAutoRotate: (enabled: boolean) => void;
      setCamera: (preset: "3d" | "top") => void;
      focusSpot: (spotId: string) => void;
      zoom: (factor: number) => void;
      startFlightTour: () => void;
      pauseFlightTour: () => void;
      setFlightProgress: (t: number) => void;
    };
  }
}

interface SpotItem {
  id: string;
  name: string;
  city: string;
  price: number;
  lat: number;
  lng: number;
  scene_webp?: string;
}

interface RouteStop {
  spot_id: string;
  name: string;
  city: string;
  price: number;
  lat: number;
  lng: number;
  day: string;
  day_idx: number;
  distance_from_prev_km: number;
  scene_webp?: string;
}

const DAY_COLORS = ["#f97316", "#22d3ee", "#60a5fa", "#c084fc", "#34d399", "#fbbf24", "#fb7185"];
const KEY_PROVS = ["新疆", "西藏", "青海", "甘肃", "内蒙古", "四川", "云南", "黑龙江", "陕西", "湖北", "广东", "北京", "浙江", "台湾", "山东", "广西"];

const rootEl = document.getElementById("map-root") as HTMLElement;
const labelLayer = document.getElementById("label-layer") as HTMLElement;

const projection = geoMercator().fitExtent(
  [
    [24, 24],
    [PROJ_W - 24, PROJ_H - 24],
  ],
  chinaGeoJson
);

function getViewportSize(): { w: number; h: number } {
  const w = Math.max(1, window.innerWidth || document.documentElement.clientWidth || rootEl.clientWidth || 360);
  const h = Math.max(1, window.innerHeight || document.documentElement.clientHeight || rootEl.clientHeight || 640);
  return { w, h };
}

function callBridge(name: "onSpotSelected" | "onProvinceHover" | "onFlightStep" | "onMapReady", payload?: string) {
  const b = window.AndroidBridge;
  if (!b) return;
  const fn = b[name];
  if (typeof fn === "function") {
    if (name === "onMapReady") {
      (fn as () => void).call(b);
    } else if (typeof payload === "string") {
      (fn as (s: string) => void).call(b, payload);
    }
  }
}

function flattenRouteInput(input: string | RouteStop[] | { days?: Array<{ day?: string; stops?: RouteStop[] }> }): RouteStop[] {
  const parsed = typeof input === "string" ? JSON.parse(input) : input;
  if (Array.isArray(parsed)) {
    return parsed;
  }
  if (parsed && Array.isArray(parsed.days)) {
    const flat: RouteStop[] = [];
    parsed.days.forEach((d: { day?: string; stops?: RouteStop[] }, dIdx: number) => {
      const stops = d && Array.isArray(d.stops) ? d.stops : [];
      stops.forEach((st: RouteStop) => {
        flat.push(Object.assign({}, st, { day: d.day || "D" + (dIdx + 1), day_idx: dIdx }));
      });
    });
    return flat;
  }
  return [];
}

function elevationHexColor(y: number): string {
  const stops: Array<{ y: number; r: number; g: number; b: number }> = [
    { y: 1.25, r: 47, g: 111, b: 78 },
    { y: 2.05, r: 92, g: 152, b: 94 },
    { y: 2.95, r: 147, g: 175, b: 100 },
    { y: 4.15, r: 200, g: 168, b: 107 },
    { y: 5.55, r: 150, g: 116, b: 91 },
    { y: 7.10, r: 207, g: 219, b: 227 },
    { y: 8.60, r: 248, g: 250, b: 252 },
  ];
  if (y <= stops[0].y) {
    return "rgb(" + stops[0].r + "," + stops[0].g + "," + stops[0].b + ")";
  }
  for (let i = 0; i < stops.length - 1; i++) {
    const a = stops[i];
    const b = stops[i + 1];
    if (y <= b.y) {
      const t = Math.max(0, Math.min(1, (y - a.y) / (b.y - a.y)));
      const r = Math.round(a.r + (b.r - a.r) * t);
      const g = Math.round(a.g + (b.g - a.g) * t);
      const bl = Math.round(a.b + (b.b - a.b) * t);
      return "rgb(" + r + "," + g + "," + bl + ")";
    }
  }
  const last = stops[stops.length - 1];
  return "rgb(" + last.r + "," + last.g + "," + last.b + ")";
}

type WebGLTier = "full" | "lite" | "none";

function detectWebGLTier(): WebGLTier {
  try {
    const probe = document.createElement("canvas");
    probe.width = 4;
    probe.height = 4;
    const gl = probe.getContext("webgl2", { antialias: false, alpha: true }) as WebGL2RenderingContext | null;
    if (!gl) return "none";
    let tier: WebGLTier = "full";
    const dbg = gl.getExtension("WEBGL_debug_renderer_info");
    if (dbg) {
      const rendererStr = String(gl.getParameter(dbg.UNMASKED_RENDERER_WEBGL) || "").toLowerCase();
      if (
        rendererStr.indexOf("swiftshader") >= 0 ||
        rendererStr.indexOf("llvmpipe") >= 0 ||
        rendererStr.indexOf("software") >= 0 ||
        rendererStr.indexOf("goldfish") >= 0 ||
        rendererStr.indexOf("android emulator") >= 0 ||
        rendererStr.indexOf("virgl") >= 0 ||
        rendererStr.indexOf("lavapipe") >= 0 ||
        rendererStr.indexOf("microsoft basic") >= 0 ||
        rendererStr.indexOf("gdi generic") >= 0 ||
        rendererStr.indexOf("mesa offscreen") >= 0
      ) {
        tier = "lite";
      }
    }
    const loseExt = gl.getExtension("WEBGL_lose_context");
    if (loseExt && typeof loseExt.loseContext === "function") {
      loseExt.loseContext();
    }
    return tier;
  } catch (_e) {
    return "none";
  }
}

function startCanvas3DFallback(initialSpots: SpotItem[], initialRoute: RouteStop[], initialMode: TerrainColorMode) {
  rootEl.innerHTML = "";
  labelLayer.innerHTML = "";

  const canvas = document.createElement("canvas");
  canvas.style.position = "absolute";
  canvas.style.top = "0";
  canvas.style.left = "0";
  canvas.style.width = "100%";
  canvas.style.height = "100%";
  canvas.style.display = "block";
  canvas.style.touchAction = "none";
  rootEl.appendChild(canvas);

  const ctx = canvas.getContext("2d");
  if (!ctx) {
    callBridge("onMapReady");
    return;
  }

  let spotsData: SpotItem[] = initialSpots.slice();
  let routeStops: RouteStop[] = initialRoute.slice();
  let mode: TerrainColorMode = initialMode;
  let showLabels = true;
  let autoRotate = false;
  let flightPlaying = false;
  let flightProgress = 0;
  let lastFlightEmitAt = 0;

  let yaw = 0.03;
  let pitch = 0.78;
  let dist = 98;
  let targetX = 0;
  let targetY = 2.2;
  let targetZ = 1.5;

  let targetAnim: { yaw: number; pitch: number; dist: number; tx: number; tz: number } | null = null;

  interface RingPt {
    x: number;
    z: number;
    y: number;
  }
  interface ProvPoly {
    name: string;
    meanElev: number;
    climate: string;
    cx: number;
    cz: number;
    cy: number;
    rings: RingPt[][];
    elevCol: string;
    climCol: string;
    holoCol: string;
    depth: number;
    screenTops: Array<Array<{ x: number; y: number }>>;
  }

  const provPolys: ProvPoly[] = [];
  for (let fi = 0; fi < chinaGeoJson.features.length; fi++) {
    const feat = chinaGeoJson.features[fi];
    const props = (feat.properties || {}) as unknown as Record<string, unknown>;
    const rawName = String(props.name || "");
    const geom = feat.geometry;
    if (!geom) continue;
    const rawPolys = geom.type === "Polygon" ? [geom.coordinates] : geom.type === "MultiPolygon" ? geom.coordinates : [];
    const cp: [number, number] = Array.isArray(props.cp)
      ? [Number(props.cp[0]), Number(props.cp[1])]
      : [Number(props.longitude || 105), Number(props.latitude || 35)];
    const cpt = projection(cp) || [PROJ_W / 2, PROJ_H / 2];
    const cXZ = toWorldXZ(cpt);
    const meanElev =
      PROVINCE_MEAN_ELEVATION[rawName] ||
      PROVINCE_MEAN_ELEVATION[rawName.replace(/省|市|自治区|壮族|回族|维吾尔|特别行政区/g, "")] ||
      sampleChinaElevationMeters(cp[0], cp[1]);
    const cy = elevationToWorldY(meanElev);
    const provClimate = classifyChinaClimate(cp[0], cp[1], meanElev).label;

    const elevCol = elevationHexColor(cy);
    const climCol = "#" + climateToColor(cp[0], cp[1], meanElev).getHexString();
    const holoCol = "#" + holoToColor(meanElev).getHexString();

    const rings: RingPt[][] = [];
    for (let pi = 0; pi < rawPolys.length; pi++) {
      const outer = rawPolys[pi][0];
      if (!outer || outer.length < 3) continue;
      const step = outer.length > 90 ? Math.max(1, Math.floor(outer.length / 48)) : 1;
      const pts: RingPt[] = [];
      for (let k = 0; k < outer.length; k += step) {
        const ll = outer[k] as [number, number];
        const p2 = projection(ll);
        if (!p2) continue;
        const xz = toWorldXZ(p2);
        const ev = sampleChinaElevationMeters(ll[0], ll[1]);
        pts.push({ x: xz[0], z: xz[1], y: elevationToWorldY(ev) });
      }
      if (pts.length >= 3) {
        rings.push(pts);
      }
    }
    if (rings.length === 0) continue;
    provPolys.push({
      name: rawName,
      meanElev,
      climate: provClimate,
      cx: cXZ[0],
      cz: cXZ[1],
      cy,
      rings,
      elevCol,
      climCol,
      holoCol,
      depth: 0,
      screenTops: [],
    });
  }

  interface ProjectedPt {
    x: number;
    y: number;
    z: number;
    scale: number;
  }

  let vw = 360;
  let vh = 640;
  function resizeCanvas() {
    const vp = getViewportSize();
    vw = vp.w;
    vh = vp.h;
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.max(1, Math.round(vw * dpr));
    canvas.height = Math.max(1, Math.round(vh * dpr));
    ctx!.setTransform(dpr, 0, 0, dpr, 0, 0);
  }
  resizeCanvas();

  function projectPoint(wx: number, wy: number, wz: number): ProjectedPt | null {
    const dx = wx - targetX;
    const dy = wy - targetY;
    const dz = wz - targetZ;
    const cy = Math.cos(yaw);
    const sy = Math.sin(yaw);
    const cp = Math.cos(pitch);
    const sp = Math.sin(pitch);

    const rx = dx * cy - dz * sy;
    const rz0 = dx * sy + dz * cy;
    const ry = dy * cp - rz0 * sp;
    const rz = dy * sp + rz0 * cp + dist;
    if (rz < 5) return null;
    const fov = Math.min(vw, vh) * 1.18;
    const scale = fov / rz;
    return {
      x: vw * 0.5 + rx * scale,
      y: vh * 0.5 - ry * scale,
      z: rz,
      scale,
    };
  }

  interface HitSpot {
    id: string;
    name: string;
    city: string;
    price: number;
    elev: number;
    climate: string;
    wx: number;
    wz: number;
    sx: number;
    sy: number;
    r: number;
  }

  interface RouteLeg2D {
    p0: { x: number; y: number; z: number };
    pc: { x: number; y: number; z: number };
    p1: { x: number; y: number; z: number };
    color: string;
    from: RouteStop;
    to: RouteStop;
  }

  let hitSpots: HitSpot[] = [];
  let routeLegs: RouteLeg2D[] = [];
  let lastBgSpots: Array<{
    id: string;
    name: string;
    city: string;
    price: number;
    elev: number;
    climate: string;
    wx: number;
    wy: number;
    wz: number;
  }> = [];
  let contrailPts: Array<{ x: number; y: number; z: number }> = [];

  function evalBezier(leg: RouteLeg2D, t: number): { x: number; y: number; z: number } {
    const u = 1 - t;
    return {
      x: u * u * leg.p0.x + 2 * u * t * leg.pc.x + t * t * leg.p1.x,
      y: u * u * leg.p0.y + 2 * u * t * leg.pc.y + t * t * leg.p1.y,
      z: u * u * leg.p0.z + 2 * u * t * leg.pc.z + t * t * leg.p1.z,
    };
  }

  function rebuildData() {
    const activeIds: Record<string, boolean> = {};
    for (let i = 0; i < routeStops.length; i++) {
      activeIds[routeStops[i].spot_id] = true;
    }

    routeLegs = [];
    for (let i = 1; i < routeStops.length; i++) {
      const prev = routeStops[i - 1];
      const st = routeStops[i];
      const pA = projection([prev.lng, prev.lat]);
      const pB = projection([st.lng, st.lat]);
      if (!pA || !pB) continue;
      const xzA = toWorldXZ(pA);
      const xzB = toWorldXZ(pB);
      const yA = getSpotWorldY(prev.lng, prev.lat) + 0.55;
      const yB = getSpotWorldY(st.lng, st.lat) + 0.55;
      const d = Math.hypot(xzB[0] - xzA[0], xzB[1] - xzA[1]);
      const midY = getSpotWorldY((prev.lng + st.lng) / 2, (prev.lat + st.lat) / 2);
      const peak = Math.max(yA, yB, midY) + Math.min(14, Math.max(3.6, d * 0.28));
      routeLegs.push({
        p0: { x: xzA[0], y: yA, z: xzA[1] },
        pc: { x: (xzA[0] + xzB[0]) / 2, y: peak, z: (xzA[1] + xzB[1]) / 2 },
        p1: { x: xzB[0], y: yB, z: xzB[1] },
        color: DAY_COLORS[st.day_idx % DAY_COLORS.length],
        from: prev,
        to: st,
      });
    }

    lastBgSpots = [];
    for (let i = 0; i < spotsData.length; i++) {
      const s = spotsData[i];
      if (activeIds[s.id]) continue;
      const pt = projection([s.lng, s.lat]);
      if (!pt) continue;
      const xz = toWorldXZ(pt);
      const wy = getSpotWorldY(s.lng, s.lat);
      const elev = sampleChinaElevationMeters(s.lng, s.lat);
      lastBgSpots.push({
        id: s.id,
        name: s.name,
        city: s.city,
        price: s.price,
        elev,
        climate: classifyChinaClimate(s.lng, s.lat, elev).label,
        wx: xz[0],
        wy,
        wz: xz[1],
      });
    }
    contrailPts = [];
  }

  function pointInPoly(px: number, py: number, poly: Array<{ x: number; y: number }>): boolean {
    let inside = false;
    for (let i = 0, j = poly.length - 1; i < poly.length; j = i++) {
      const xi = poly[i].x;
      const yi = poly[i].y;
      const xj = poly[j].x;
      const yj = poly[j].y;
      const intersect = yi > py !== yj > py && px < ((xj - xi) * (py - yi)) / (yj - yi + 1e-6) + xi;
      if (intersect) inside = !inside;
    }
    return inside;
  }

  function drawDiscRing(radius: number, y: number, strokeStyle: string, fillStyle: string | null, lineWidth: number) {
    ctx!.beginPath();
    let started = false;
    const segs = 64;
    for (let i = 0; i <= segs; i++) {
      const a = (i / segs) * Math.PI * 2;
      const pt = projectPoint(Math.cos(a) * radius, y, Math.sin(a) * radius);
      if (!pt) continue;
      if (!started) {
        ctx!.moveTo(pt.x, pt.y);
        started = true;
      } else {
        ctx!.lineTo(pt.x, pt.y);
      }
    }
    ctx!.closePath();
    if (fillStyle) {
      ctx!.fillStyle = fillStyle;
      ctx!.fill();
    }
    if (strokeStyle) {
      ctx!.strokeStyle = strokeStyle;
      ctx!.lineWidth = lineWidth;
      ctx!.stroke();
    }
  }

  let lastFrameMs = performance.now();
  let startMs = lastFrameMs;

  function renderFrame() {
    const now = performance.now();
    const dt = Math.min(0.08, (now - lastFrameMs) / 1000);
    lastFrameMs = now;
    const elapsed = (now - startMs) / 1000;

    if (autoRotate && !flightPlaying) {
      yaw += dt * 0.22;
    }
    if (!flightPlaying && targetAnim) {
      yaw += (targetAnim.yaw - yaw) * 0.1;
      pitch += (targetAnim.pitch - pitch) * 0.1;
      dist += (targetAnim.dist - dist) * 0.1;
      targetX += (targetAnim.tx - targetX) * 0.1;
      targetZ += (targetAnim.tz - targetZ) * 0.1;
      if (
        Math.abs(targetAnim.pitch - pitch) < 0.008 &&
        Math.abs(targetAnim.dist - dist) < 0.3 &&
        Math.abs(targetAnim.tx - targetX) < 0.2 &&
        Math.abs(targetAnim.tz - targetZ) < 0.2
      ) {
        targetAnim = null;
      }
    }

    // Background ocean gradient
    const bgGrad = ctx!.createRadialGradient(vw * 0.5, vh * 0.35, 10, vw * 0.5, vh * 0.45, Math.max(vw, vh) * 0.85);
    bgGrad.addColorStop(0, "#103247");
    bgGrad.addColorStop(0.65, "#091d2c");
    bgGrad.addColorStop(1, "#06131d");
    ctx!.fillStyle = bgGrad;
    ctx!.fillRect(0, 0, vw, vh);

    // Base disc & halo rings
    drawDiscRing(59, -0.4, "rgba(20,184,166,0.22)", "rgba(8,29,44,0.92)", 1.5);
    drawDiscRing(52.8, -0.05, "rgba(20,184,166,0.34)", "rgba(14,58,82,0.24)", 1.2);
    drawDiscRing(43.5, -0.02, "rgba(56,189,248,0.16)", null, 0.9);

    // Sort provinces back-to-front by center depth
    for (let i = 0; i < provPolys.length; i++) {
      const p = provPolys[i];
      const cp = projectPoint(p.cx, p.cy, p.cz);
      p.depth = cp ? cp.z : 9999;
    }
    provPolys.sort((a, b) => b.depth - a.depth);

    // Render province extruded side walls & top faces
    for (let i = 0; i < provPolys.length; i++) {
      const p = provPolys[i];
      const topFill = mode === "climate" ? p.climCol : mode === "holo" ? p.holoCol : p.elevCol;
      const sideFill = mode === "holo" ? "#1e295b" : "#1c3339";
      p.screenTops = [];

      for (let ri = 0; ri < p.rings.length; ri++) {
        const ring = p.rings[ri];
        const tops: Array<{ x: number; y: number }> = [];
        const bots: Array<{ x: number; y: number }> = [];
        let valid = true;
        for (let k = 0; k < ring.length; k++) {
          const rp = ring[k];
          const tp = projectPoint(rp.x, rp.y, rp.z);
          const bp = projectPoint(rp.x, 0, rp.z);
          if (!tp || !bp) {
            valid = false;
            break;
          }
          tops.push({ x: tp.x, y: tp.y });
          bots.push({ x: bp.x, y: bp.y });
        }
        if (!valid || tops.length < 3) continue;

        // Extruded skirt/side faces
        ctx!.fillStyle = sideFill;
        for (let k = 0; k < tops.length; k++) {
          const nxt = (k + 1) % tops.length;
          if (bots[k].y <= tops[k].y + 0.3 && bots[nxt].y <= tops[nxt].y + 0.3) continue;
          ctx!.beginPath();
          ctx!.moveTo(tops[k].x, tops[k].y);
          ctx!.lineTo(tops[nxt].x, tops[nxt].y);
          ctx!.lineTo(bots[nxt].x, bots[nxt].y);
          ctx!.lineTo(bots[k].x, bots[k].y);
          ctx!.closePath();
          ctx!.fill();
        }

        // Top relief surface
        ctx!.beginPath();
        ctx!.moveTo(tops[0].x, tops[0].y);
        for (let k = 1; k < tops.length; k++) {
          ctx!.lineTo(tops[k].x, tops[k].y);
        }
        ctx!.closePath();
        ctx!.fillStyle = topFill;
        ctx!.fill();
        ctx!.strokeStyle = mode === "holo" ? "rgba(56,189,248,0.58)" : "rgba(226,241,232,0.42)";
        ctx!.lineWidth = 0.8;
        ctx!.stroke();

        p.screenTops.push(tops);
      }
    }

    // Background 766 spots
    hitSpots = [];
    for (let i = 0; i < lastBgSpots.length; i++) {
      const b = lastBgSpots[i];
      const base = projectPoint(b.wx, b.wy, b.wz);
      const tip = projectPoint(b.wx, b.wy + 0.85, b.wz);
      if (!base || !tip) continue;
      if (base.x < -10 || base.x > vw + 10 || base.y < -10 || base.y > vh + 10) continue;

      ctx!.strokeStyle = "rgba(245,158,11,0.75)";
      ctx!.lineWidth = 1.2;
      ctx!.beginPath();
      ctx!.moveTo(base.x, base.y);
      ctx!.lineTo(tip.x, tip.y);
      ctx!.stroke();

      const r = Math.max(2.1, Math.min(4.2, tip.scale * 0.2));
      ctx!.fillStyle = "#fef3c7";
      ctx!.beginPath();
      ctx!.arc(tip.x, tip.y, r, 0, Math.PI * 2);
      ctx!.fill();

      hitSpots.push({
        id: b.id,
        name: b.name,
        city: b.city,
        price: b.price,
        elev: b.elev,
        climate: b.climate,
        wx: b.wx,
        wz: b.wz,
        sx: tip.x,
        sy: tip.y,
        r: Math.max(8, r + 4),
      });
    }

    // Route arcs
    for (let i = 0; i < routeLegs.length; i++) {
      const leg = routeLegs[i];
      ctx!.beginPath();
      let started = false;
      for (let s = 0; s <= 28; s++) {
        const w = evalBezier(leg, s / 28);
        const pp = projectPoint(w.x, w.y, w.z);
        if (!pp) continue;
        if (!started) {
          ctx!.moveTo(pp.x, pp.y);
          started = true;
        } else {
          ctx!.lineTo(pp.x, pp.y);
        }
      }
      ctx!.strokeStyle = leg.color;
      ctx!.lineWidth = 2.6;
      ctx!.stroke();
    }

    // Active route stop beacons & label collision boxes
    const boxes: Array<[number, number, number, number]> = [];
    for (let i = 0; i < routeStops.length; i++) {
      const st = routeStops[i];
      const p2 = projection([st.lng, st.lat]);
      if (!p2) continue;
      const xz = toWorldXZ(p2);
      const wy = getSpotWorldY(st.lng, st.lat);
      const color = DAY_COLORS[st.day_idx % DAY_COLORS.length];
      const base = projectPoint(xz[0], wy, xz[1]);
      const tip = projectPoint(xz[0], wy + 3.4, xz[1]);
      if (!base || !tip) continue;

      const pulse = 1 + 0.4 * Math.sin(elapsed * 3.2 + i * 0.8);
      ctx!.strokeStyle = color;
      ctx!.lineWidth = 1.6;
      ctx!.beginPath();
      ctx!.ellipse(base.x, base.y, 7.5 * pulse, 4.2 * pulse, 0, 0, Math.PI * 2);
      ctx!.stroke();

      ctx!.strokeStyle = color;
      ctx!.lineWidth = 3.2;
      ctx!.beginPath();
      ctx!.moveTo(base.x, base.y);
      ctx!.lineTo(tip.x, tip.y);
      ctx!.stroke();

      ctx!.fillStyle = "#ffffff";
      ctx!.beginPath();
      ctx!.arc(tip.x, tip.y, 5, 0, Math.PI * 2);
      ctx!.fill();
      ctx!.strokeStyle = color;
      ctx!.lineWidth = 2;
      ctx!.stroke();

      const elev = sampleChinaElevationMeters(st.lng, st.lat);
      hitSpots.push({
        id: st.spot_id,
        name: st.name,
        city: st.city,
        price: st.price,
        elev,
        climate: classifyChinaClimate(st.lng, st.lat, elev).label,
        wx: xz[0],
        wz: xz[1],
        sx: tip.x,
        sy: tip.y,
        r: 14,
      });

      const txt = i + 1 + ". " + st.name.split(" · ")[0];
      ctx!.font = "bold 11px sans-serif";
      const tw = ctx!.measureText(txt).width + 14;
      const th = 19;
      const lx = tip.x - tw / 2;
      const ly = tip.y - th - 6;
      ctx!.fillStyle = color;
      ctx!.beginPath();
      const anyCtx = ctx as any;
      if (typeof anyCtx.roundRect === "function") {
        anyCtx.roundRect(lx, ly, tw, th, 9);
      } else {
        ctx!.rect(lx, ly, tw, th);
      }
      ctx!.fill();
      ctx!.strokeStyle = "#ffffff";
      ctx!.lineWidth = 1.2;
      ctx!.stroke();
      ctx!.fillStyle = "#ffffff";
      ctx!.textAlign = "center";
      ctx!.textBaseline = "middle";
      ctx!.fillText(txt, tip.x, ly + th / 2);
      boxes.push([lx, ly, lx + tw, ly + th]);
    }

    // Distance badges
    for (let i = 0; i < routeLegs.length; i++) {
      const leg = routeLegs[i];
      if (!leg.to.distance_from_prev_km || leg.to.distance_from_prev_km <= 0) continue;
      const mid = evalBezier(leg, 0.5);
      const mp = projectPoint(mid.x, mid.y + 0.9, mid.z);
      if (!mp) continue;
      const lbl = Math.round(leg.to.distance_from_prev_km) + "km";
      ctx!.font = "bold 10px sans-serif";
      const tw = ctx!.measureText(lbl).width + 10;
      const th = 16;
      const lx = mp.x - tw / 2;
      const ly = mp.y - th / 2;
      ctx!.fillStyle = "rgba(15,23,42,0.9)";
      ctx!.fillRect(lx, ly, tw, th);
      ctx!.strokeStyle = leg.color;
      ctx!.lineWidth = 1;
      ctx!.strokeRect(lx, ly, tw, th);
      ctx!.fillStyle = leg.color;
      ctx!.textAlign = "center";
      ctx!.textBaseline = "middle";
      ctx!.fillText(lbl, mp.x, mp.y);
      boxes.push([lx, ly, lx + tw, ly + th]);
    }

    // Flight animation marker
    if (routeLegs.length > 0) {
      if (flightPlaying) {
        const stepPerSec = 1 / Math.max(5, routeLegs.length * 3.0);
        flightProgress += dt * stepPerSec;
        if (flightProgress >= 1) {
          flightProgress = 0;
          contrailPts = [];
        }
      } else {
        const dur = routeLegs.length * 1.85;
        flightProgress = (elapsed % dur) / dur;
      }

      const scaled = Math.min(routeLegs.length - 0.0001, Math.max(0, flightProgress * routeLegs.length));
      const legIdx = Math.floor(scaled);
      const localT = scaled - legIdx;
      const leg = routeLegs[legIdx];
      const curPos = evalBezier(leg, localT);
      const aheadPos = evalBezier(leg, Math.min(1, localT + 0.04));

      if (contrailPts.length === 0 || Math.hypot(contrailPts[0].x - curPos.x, contrailPts[0].z - curPos.z) > 0.45) {
        contrailPts.unshift(curPos);
        if (contrailPts.length > 12) contrailPts.pop();
      }
      for (let i = 1; i < contrailPts.length; i++) {
        const cp = projectPoint(contrailPts[i].x, contrailPts[i].y, contrailPts[i].z);
        if (!cp) continue;
        ctx!.fillStyle = "rgba(224,242,254," + Math.max(0.1, 0.65 - i * 0.05) + ")";
        ctx!.beginPath();
        ctx!.arc(cp.x, cp.y, Math.max(1.2, 3.2 - i * 0.18), 0, Math.PI * 2);
        ctx!.fill();
      }

      const pCur = projectPoint(curPos.x, curPos.y, curPos.z);
      const pAhead = projectPoint(aheadPos.x, aheadPos.y, aheadPos.z);
      if (pCur) {
        const ang = pAhead ? Math.atan2(pAhead.y - pCur.y, pAhead.x - pCur.x) : 0;
        ctx!.save();
        ctx!.translate(pCur.x, pCur.y);
        ctx!.rotate(ang);
        ctx!.fillStyle = "#f8fafc";
        ctx!.strokeStyle = "#0f766e";
        ctx!.lineWidth = 1;
        ctx!.beginPath();
        ctx!.moveTo(8, 0);
        ctx!.lineTo(-6, -5.5);
        ctx!.lineTo(-3, 0);
        ctx!.lineTo(-6, 5.5);
        ctx!.closePath();
        ctx!.fill();
        ctx!.stroke();
        ctx!.restore();
      }

      if (flightPlaying && now - lastFlightEmitAt > 240) {
        lastFlightEmitAt = now;
        const curLat = leg.from.lat + (leg.to.lat - leg.from.lat) * localT;
        const curLng = leg.from.lng + (leg.to.lng - leg.from.lng) * localT;
        const elev = Math.round(sampleChinaElevationMeters(curLng, curLat));
        const climate = classifyChinaClimate(curLng, curLat, elev).label;
        callBridge(
          "onFlightStep",
          JSON.stringify({
            legIdx,
            totalLegs: routeLegs.length,
            fromName: leg.from.name,
            toName: leg.to.name,
            distKm: Math.round(leg.to.distance_from_prev_km || 0),
            elevMeters: elev,
            climate,
            progress: flightProgress,
          })
        );
      }
    }

    // Province labels
    if (showLabels) {
      ctx!.font = "600 10px sans-serif";
      ctx!.textAlign = "center";
      ctx!.textBaseline = "middle";
      for (let i = 0; i < provPolys.length; i++) {
        const p = provPolys[i];
        const shortName = p.name.replace(/省|市|自治区|壮族|回族|维吾尔|特别行政区/g, "");
        if (KEY_PROVS.indexOf(p.name) < 0 && KEY_PROVS.indexOf(shortName) < 0) continue;
        const cp = projectPoint(p.cx, p.cy + 0.35, p.cz);
        if (!cp) continue;
        const bw = 42;
        const bh = 16;
        const x1 = cp.x - bw / 2;
        const y1 = cp.y - bh / 2;
        const x2 = cp.x + bw / 2;
        const y2 = cp.y + bh / 2;
        let overlap = false;
        for (let b = 0; b < boxes.length; b++) {
          const bx = boxes[b];
          if (!(x2 < bx[0] - 4 || x1 > bx[2] + 4 || y2 < bx[1] - 3 || y1 > bx[3] + 3)) {
            overlap = true;
            break;
          }
        }
        if (overlap) continue;
        boxes.push([x1, y1, x2, y2]);
        ctx!.fillStyle = "rgba(0,0,0,0.65)";
        ctx!.fillText(shortName, cp.x + 1, cp.y + 1);
        ctx!.fillStyle = "rgba(224,242,254,0.82)";
        ctx!.fillText(shortName, cp.x, cp.y);
      }
    }

    // Engine badge in bottom-left corner so it's clear rendering succeeded
    ctx!.font = "600 9.5px sans-serif";
    ctx!.textAlign = "left";
    ctx!.textBaseline = "bottom";
    ctx!.fillStyle = "rgba(186,230,253,0.45)";
    ctx!.fillText("3D Canvas 兼容渲染模式", 10, vh - 8);

    requestAnimationFrame(renderFrame);
  }

  // Pointer & touch controls (drag rotate, pinch/wheel zoom, tap select)
  const activePts: Record<number, { x: number; y: number }> = {};
  let downPos = { x: 0, y: 0 };
  let lastPinchDist = 0;

  canvas.addEventListener("pointerdown", (e) => {
    canvas.setPointerCapture && canvas.setPointerCapture(e.pointerId);
    activePts[e.pointerId] = { x: e.clientX, y: e.clientY };
    downPos = { x: e.clientX, y: e.clientY };
    targetAnim = null;
    const keys = Object.keys(activePts);
    if (keys.length === 2) {
      const a = activePts[Number(keys[0])];
      const b = activePts[Number(keys[1])];
      lastPinchDist = Math.hypot(a.x - b.x, a.y - b.y);
    }
  });

  canvas.addEventListener("pointermove", (e) => {
    if (!activePts[e.pointerId]) return;
    const prev = activePts[e.pointerId];
    activePts[e.pointerId] = { x: e.clientX, y: e.clientY };
    const keys = Object.keys(activePts);
    if (keys.length === 2) {
      const a = activePts[Number(keys[0])];
      const b = activePts[Number(keys[1])];
      const d = Math.hypot(a.x - b.x, a.y - b.y);
      if (lastPinchDist > 5 && d > 5) {
        dist = Math.max(38, Math.min(160, dist * (lastPinchDist / d)));
      }
      lastPinchDist = d;
    } else if (keys.length === 1) {
      yaw -= (e.clientX - prev.x) * 0.008;
      pitch = Math.max(0.25, Math.min(1.52, pitch + (e.clientY - prev.y) * 0.007));
    }
  });

  function onPointerFinish(e: PointerEvent) {
    const moved = Math.hypot(e.clientX - downPos.x, e.clientY - downPos.y);
    delete activePts[e.pointerId];
    if (Object.keys(activePts).length < 2) lastPinchDist = 0;
    if (e.type !== "pointerup" || moved > 10) return;

    const rect = canvas.getBoundingClientRect();
    const px = e.clientX - rect.left;
    const py = e.clientY - rect.top;

    let bestSpot: HitSpot | null = null;
    let bestD = 999;
    for (let i = hitSpots.length - 1; i >= 0; i--) {
      const hs = hitSpots[i];
      const d = Math.hypot(px - hs.sx, py - hs.sy);
      if (d <= hs.r && d < bestD) {
        bestD = d;
        bestSpot = hs;
      }
    }
    if (bestSpot) {
      targetAnim = { yaw, pitch: 0.72, dist: 72, tx: bestSpot.wx * 0.45, tz: bestSpot.wz * 0.45 };
      callBridge("onSpotSelected", JSON.stringify(bestSpot));
      return;
    }

    for (let i = provPolys.length - 1; i >= 0; i--) {
      const p = provPolys[i];
      for (let t = 0; t < p.screenTops.length; t++) {
        if (pointInPoly(px, py, p.screenTops[t])) {
          callBridge(
            "onProvinceHover",
            JSON.stringify({ name: p.name, meanElev: p.meanElev, climate: p.climate })
          );
          return;
        }
      }
    }
  }

  canvas.addEventListener("pointerup", onPointerFinish);
  canvas.addEventListener("pointercancel", onPointerFinish);
  canvas.addEventListener(
    "wheel",
    (e) => {
      e.preventDefault();
      dist = Math.max(38, Math.min(160, dist * (e.deltaY > 0 ? 1.08 : 0.92)));
    },
    { passive: false }
  );

  window.addEventListener("resize", resizeCanvas);
  window.addEventListener("load", resizeCanvas);

  window.RoamMap = {
    setSpots(input) {
      try {
        spotsData = typeof input === "string" ? JSON.parse(input) : input;
        rebuildData();
      } catch (_e) {}
    },
    setRoute(input) {
      try {
        routeStops = flattenRouteInput(input);
        flightProgress = 0;
        rebuildData();
      } catch (_e) {}
    },
    setMode(m: TerrainColorMode) {
      mode = m;
    },
    setShowLabels(show: boolean) {
      showLabels = show;
    },
    setAutoRotate(enabled: boolean) {
      autoRotate = enabled;
    },
    setCamera(preset: "3d" | "top") {
      flightPlaying = false;
      targetAnim =
        preset === "3d"
          ? { yaw: 0.03, pitch: 0.78, dist: 98, tx: 0, tz: 1.5 }
          : { yaw: 0, pitch: 1.5, dist: 108, tx: 0, tz: 1.5 };
    },
    focusSpot(spotId: string) {
      flightPlaying = false;
      for (let i = 0; i < spotsData.length; i++) {
        const s = spotsData[i];
        if (s.id !== spotId) continue;
        const pt = projection([s.lng, s.lat]);
        if (!pt) return;
        const xz = toWorldXZ(pt);
        targetAnim = { yaw, pitch: 0.72, dist: 68, tx: xz[0] * 0.45, tz: xz[1] * 0.45 };
        return;
      }
    },
    zoom(factor: number) {
      targetAnim = null;
      dist = Math.max(38, Math.min(160, dist * factor));
    },
    startFlightTour() {
      if (routeLegs.length === 0) return;
      targetAnim = null;
      flightPlaying = true;
    },
    pauseFlightTour() {
      flightPlaying = false;
    },
    setFlightProgress(t: number) {
      flightProgress = Math.max(0, Math.min(0.999, t));
    },
  };

  rebuildData();
  renderFrame();
  callBridge("onMapReady");
}

function startWebGL3D(tier: "full" | "lite") {
  const isLite = tier === "lite";
  let spotsData: SpotItem[] = [];
  let routeStops: RouteStop[] = [];
  let currentMode: TerrainColorMode = "elevation";
  let switchedToFallback = false;

  const vp = getViewportSize();
  const renderer = new THREE.WebGLRenderer({
    antialias: !isLite,
    alpha: true,
    powerPreference: isLite ? "low-power" : "high-performance",
  });
  renderer.setPixelRatio(isLite ? 1 : Math.min(window.devicePixelRatio || 1, 2));
  renderer.setSize(vp.w, vp.h);
  renderer.shadowMap.enabled = !isLite;
  if (!isLite) {
    renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.15;
  } else {
    renderer.toneMapping = THREE.NoToneMapping;
  }
  rootEl.appendChild(renderer.domElement);

  renderer.domElement.addEventListener("webglcontextlost", (e) => {
    e.preventDefault();
    if (switchedToFallback) return;
    switchedToFallback = true;
    try {
      renderer.dispose();
    } catch (_err) {}
    startCanvas3DFallback(spotsData, routeStops, currentMode);
  });

  const scene = new THREE.Scene();
  scene.fog = new THREE.FogExp2(0x090d16, 0.0032);

  const camera = new THREE.PerspectiveCamera(40, vp.w / vp.h, 0.5, 500);
  camera.position.set(1.5, 72, 70);

  const controls = new OrbitControls(camera, renderer.domElement);
  controls.enableDamping = true;
  controls.dampingFactor = 0.08;
  controls.maxPolarAngle = Math.PI * 0.45;
  controls.minPolarAngle = 0.08;
  controls.minDistance = 24;
  controls.maxDistance = 145;
  controls.target.set(0, 2.2, 1.5);
  controls.update();

  let flyTarget: { camPos: THREE.Vector3; target: THREE.Vector3 } | null = null;
  controls.addEventListener("start", () => {
    flyTarget = null;
  });

  scene.add(new THREE.HemisphereLight(0xfef9ee, 0x0b2938, isLite ? 1.25 : 1.05));
  const sunLight = new THREE.DirectionalLight(0xfff6e5, isLite ? 2.0 : 2.35);
  sunLight.position.set(48, 72, 34);
  sunLight.castShadow = !isLite;
  if (!isLite) {
    sunLight.shadow.mapSize.set(1024, 1024);
  }
  scene.add(sunLight);

  const rimLight = new THREE.DirectionalLight(0xbae6fd, 0.85);
  rimLight.position.set(-54, 38, -42);
  scene.add(rimLight);

  const baseDisc = new THREE.Mesh(
    new THREE.CylinderGeometry(58, 60, 0.45, isLite ? 40 : 72),
    isLite
      ? new THREE.MeshLambertMaterial({ color: 0x0b2538, transparent: true, opacity: 0.94 })
      : new THREE.MeshStandardMaterial({ color: 0x0b2538, roughness: 0.65, metalness: 0.12, transparent: true, opacity: 0.94 })
  );
  baseDisc.position.y = -0.24;
  scene.add(baseDisc);

  const outerRing = new THREE.Mesh(
    new THREE.RingGeometry(52.4, 52.85, 84),
    new THREE.MeshBasicMaterial({ color: 0x14b8a6, side: THREE.DoubleSide, transparent: true, opacity: 0.28 })
  );
  outerRing.rotation.x = -Math.PI / 2;
  outerRing.position.y = -0.01;
  scene.add(outerRing);

  const coastalHalo = new THREE.Mesh(
    new THREE.RingGeometry(43.5, 52.4, 72),
    new THREE.MeshBasicMaterial({ color: 0x0e3a52, side: THREE.DoubleSide, transparent: true, opacity: 0.35 })
  );
  coastalHalo.rotation.x = -Math.PI / 2;
  coastalHalo.position.y = -0.02;
  scene.add(coastalHalo);

  function computeNaturalReliefColors(geom: THREE.BufferGeometry): Float32Array {
    const posAttr = geom.getAttribute("position") as THREE.BufferAttribute;
    const normAttr = geom.getAttribute("normal") as THREE.BufferAttribute;
    const arr = new Float32Array(posAttr.count * 3);
    const cDeepSide = new THREE.Color("#16282e");
    const cTopSide = new THREE.Color("#3b5249");
    const stops: Array<{ y: number; c: THREE.Color }> = [
      { y: 1.25, c: new THREE.Color("#2f6f4e") },
      { y: 2.05, c: new THREE.Color("#5c985e") },
      { y: 2.95, c: new THREE.Color("#93af64") },
      { y: 4.15, c: new THREE.Color("#c8a86b") },
      { y: 5.55, c: new THREE.Color("#96745b") },
      { y: 7.10, c: new THREE.Color("#cfdbe3") },
      { y: 8.60, c: new THREE.Color("#f8fafc") },
    ];
    const tmp = new THREE.Color();
    for (let i = 0; i < posAttr.count; i++) {
      const wy = posAttr.getY(i);
      const ny = normAttr ? Math.abs(normAttr.getY(i)) : 1;
      if (wy < 1.24 || ny < 0.32) {
        const t = Math.max(0, Math.min(1, wy / 5.0));
        tmp.copy(cDeepSide).lerp(cTopSide, t);
      } else {
        tmp.copy(stops[stops.length - 1].c);
        for (let s = 0; s < stops.length - 1; s++) {
          if (wy <= stops[s + 1].y) {
            const lt = Math.max(0, Math.min(1, (wy - stops[s].y) / (stops[s + 1].y - stops[s].y)));
            tmp.copy(stops[s].c).lerp(stops[s + 1].c, lt);
            break;
          }
        }
      }
      arr[i * 3] = tmp.r;
      arr[i * 3 + 1] = tmp.g;
      arr[i * 3 + 2] = tmp.b;
    }
    return arr;
  }

  const provincesGroup = new THREE.Group();
  scene.add(provincesGroup);

  const extruded = buildExtrudedChinaProvinces(chinaGeoJson, projection);
  const provItems = extruded.map((pData) => {
    pData.elevationColors = computeNaturalReliefColors(pData.geometry);
    const attr = pData.geometry.getAttribute("color") as THREE.BufferAttribute;
    (attr.array as Float32Array).set(pData.elevationColors);
    attr.needsUpdate = true;

    const mat: THREE.Material = isLite
      ? new THREE.MeshLambertMaterial({
          vertexColors: true,
          side: THREE.DoubleSide,
        })
      : new THREE.MeshPhysicalMaterial({
          vertexColors: true,
          roughness: 0.72,
          metalness: 0.04,
          clearcoat: 0.05,
          side: THREE.DoubleSide,
        });
    const mesh = new THREE.Mesh(pData.geometry, mat);
    mesh.userData = { kind: "province", name: pData.name, meanElev: pData.meanElevMeters, climate: pData.climateLabel };
    provincesGroup.add(mesh);

    const borders = pData.borderLinePoints.map((pts) => {
      const lineMat = new THREE.LineBasicMaterial({ color: 0xe2f1e8, transparent: true, opacity: 0.42 });
      const line = new THREE.Line(new THREE.BufferGeometry().setFromPoints(pts), lineMat);
      provincesGroup.add(line);
      return { line, mat: lineMat };
    });
    return { data: pData, mesh, mat, borders };
  });

  const dynamicGroup = new THREE.Group();
  scene.add(dynamicGroup);

  function buildAirplaneMesh(): THREE.Group {
    const jet = new THREE.Group();
    const bodyMat: THREE.Material = isLite
      ? new THREE.MeshLambertMaterial({ color: 0xf8fafc })
      : new THREE.MeshStandardMaterial({ color: 0xf8fafc, roughness: 0.25, metalness: 0.35 });
    const wingMat: THREE.Material = isLite
      ? new THREE.MeshLambertMaterial({ color: 0xe2e8f0 })
      : new THREE.MeshStandardMaterial({ color: 0xe2e8f0, roughness: 0.35, metalness: 0.4 });
    const liveryMat: THREE.Material = isLite
      ? new THREE.MeshLambertMaterial({ color: 0x0f766e, emissive: 0x0d9488, emissiveIntensity: 0.25 })
      : new THREE.MeshStandardMaterial({ color: 0x0f766e, emissive: 0x0d9488, emissiveIntensity: 0.25, roughness: 0.3 });
    const goldMat: THREE.Material = isLite
      ? new THREE.MeshLambertMaterial({ color: 0xf59e0b, emissive: 0xd97706, emissiveIntensity: 0.35 })
      : new THREE.MeshStandardMaterial({ color: 0xf59e0b, emissive: 0xd97706, emissiveIntensity: 0.35 });
    const glassMat: THREE.Material = isLite
      ? new THREE.MeshLambertMaterial({ color: 0x0f172a })
      : new THREE.MeshStandardMaterial({ color: 0x0f172a, roughness: 0.1, metalness: 0.9 });

    const fuselage = new THREE.Mesh(new THREE.CylinderGeometry(0.20, 0.16, 1.9, 14), bodyMat);
    fuselage.rotation.x = Math.PI / 2;
    jet.add(fuselage);

    const nose = new THREE.Mesh(new THREE.ConeGeometry(0.20, 0.56, 14), bodyMat);
    nose.rotation.x = Math.PI / 2;
    nose.position.z = 1.23;
    jet.add(nose);

    const tailCone = new THREE.Mesh(new THREE.ConeGeometry(0.16, 0.48, 12), liveryMat);
    tailCone.rotation.x = -Math.PI / 2;
    tailCone.position.z = -1.19;
    jet.add(tailCone);

    const cockpit = new THREE.Mesh(new THREE.BoxGeometry(0.22, 0.10, 0.28), glassMat);
    cockpit.position.set(0, 0.13, 0.95);
    cockpit.rotation.x = 0.28;
    jet.add(cockpit);

    const wingShape = new THREE.Shape();
    wingShape.moveTo(0, 0.35);
    wingShape.lineTo(1.55, -0.58);
    wingShape.lineTo(1.55, -0.82);
    wingShape.lineTo(0, -0.32);
    wingShape.closePath();
    const wingGeo = new THREE.ExtrudeGeometry(wingShape, {
      depth: 0.05,
      bevelEnabled: true,
      bevelThickness: 0.015,
      bevelSize: 0.015,
      bevelSegments: 1,
    });
    wingGeo.rotateX(Math.PI / 2);

    const rightWing = new THREE.Mesh(wingGeo, wingMat);
    rightWing.position.set(0.12, -0.02, 0.20);
    jet.add(rightWing);

    const leftWing = rightWing.clone();
    leftWing.scale.x = -1;
    leftWing.position.set(-0.12, -0.02, 0.20);
    jet.add(leftWing);

    const wingletGeo = new THREE.BoxGeometry(0.05, 0.22, 0.22);
    const wR = new THREE.Mesh(wingletGeo, liveryMat);
    wR.position.set(1.65, 0.08, -0.48);
    wR.rotation.z = -0.25;
    jet.add(wR);
    const wL = wR.clone();
    wL.position.x = -1.65;
    wL.rotation.z = 0.25;
    jet.add(wL);

    for (const sx of [-0.62, 0.62]) {
      const pod = new THREE.Mesh(new THREE.CylinderGeometry(0.10, 0.09, 0.44, 12), wingMat);
      pod.rotation.x = Math.PI / 2;
      pod.position.set(sx, -0.15, 0.14);
      jet.add(pod);
      const glow = new THREE.Mesh(new THREE.SphereGeometry(0.075, 8, 8), goldMat);
      glow.position.set(sx, -0.15, -0.10);
      jet.add(glow);
    }

    const finShape = new THREE.Shape();
    finShape.moveTo(0, 0);
    finShape.lineTo(-0.55, 0);
    finShape.lineTo(-0.78, 0.68);
    finShape.lineTo(-0.46, 0.68);
    finShape.closePath();
    const finGeo = new THREE.ExtrudeGeometry(finShape, { depth: 0.04, bevelEnabled: false });
    finGeo.rotateY(Math.PI / 2);
    const fin = new THREE.Mesh(finGeo, liveryMat);
    fin.position.set(-0.02, 0.10, -0.68);
    jet.add(fin);

    const hStab = new THREE.Mesh(new THREE.BoxGeometry(1.05, 0.04, 0.28), wingMat);
    hStab.position.set(0, 0.06, -0.96);
    jet.add(hStab);

    jet.scale.setScalar(1.22);
    return jet;
  }

  const aircraft = buildAirplaneMesh();
  aircraft.visible = false;
  scene.add(aircraft);

  const contrailDots: THREE.Mesh[] = [];
  for (let i = 0; i < 14; i++) {
    const dot = new THREE.Mesh(
      new THREE.SphereGeometry(0.14 * (1 - i / 16), 8, 8),
      new THREE.MeshBasicMaterial({ color: 0xe0f2fe, transparent: true, opacity: Math.max(0.08, 0.62 - i * 0.042) })
    );
    dot.visible = false;
    scene.add(dot);
    contrailDots.push(dot);
  }
  const contrailHistory: THREE.Vector3[] = [];

  let pulseRings: THREE.Mesh[] = [];
  let crystals: THREE.Mesh[] = [];
  let routeLegs: Array<{
    curve: THREE.QuadraticBezierCurve3;
    color: string;
    from: RouteStop;
    to: RouteStop;
  }> = [];
  let showLabels = true;
  let autoRotate = false;
  let flightPlaying = false;
  let flightProgress = 0;
  let lastFlightEmitAt = 0;

  interface OverlayEntry {
    el: HTMLDivElement;
    worldPos: THREE.Vector3;
    kind: "stop" | "leg" | "province";
  }
  let overlays: OverlayEntry[] = [];

  function rebuildDynamic() {
    while (dynamicGroup.children.length > 0) dynamicGroup.remove(dynamicGroup.children[0]);
    pulseRings = [];
    crystals = [];
    routeLegs = [];
    labelLayer.innerHTML = "";
    overlays = [];

    const activeIds = new Set(routeStops.map((s) => s.spot_id));

    routeStops.forEach((st, idx) => {
      const pt = projection([st.lng, st.lat]);
      if (!pt) return;
      const [wx, wz] = toWorldXZ(pt);
      const wy = getSpotWorldY(st.lng, st.lat);
      const color = DAY_COLORS[st.day_idx % DAY_COLORS.length];

      const h = 3.2;
      const beacon = new THREE.Mesh(
        new THREE.CylinderGeometry(0.36, 0.52, h, isLite ? 10 : 14),
        isLite
          ? new THREE.MeshLambertMaterial({ color, emissive: color, emissiveIntensity: 0.65 })
          : new THREE.MeshStandardMaterial({ color, emissive: color, emissiveIntensity: 0.65, roughness: 0.2 })
      );
      beacon.position.set(wx, wy + h / 2, wz);
      const elev = sampleChinaElevationMeters(st.lng, st.lat);
      beacon.userData = {
        kind: "spot",
        id: st.spot_id,
        name: st.name,
        city: st.city,
        price: st.price,
        elev,
        climate: classifyChinaClimate(st.lng, st.lat, elev).label,
        wx,
        wz,
      };
      dynamicGroup.add(beacon);

      const crystal = new THREE.Mesh(
        new THREE.OctahedronGeometry(0.68, 0),
        isLite
          ? new THREE.MeshLambertMaterial({ color: 0xffffff, emissive: color, emissiveIntensity: 0.55 })
          : new THREE.MeshStandardMaterial({ color: 0xffffff, emissive: color, emissiveIntensity: 0.55 })
      );
      crystal.position.set(wx, wy + h + 0.36, wz);
      crystal.userData = beacon.userData;
      dynamicGroup.add(crystal);
      crystals.push(crystal);

      const ring = new THREE.Mesh(
        new THREE.RingGeometry(0.84, 1.24, 24),
        new THREE.MeshBasicMaterial({ color, side: THREE.DoubleSide, transparent: true, opacity: 0.88 })
      );
      ring.rotation.x = -Math.PI / 2;
      ring.position.set(wx, wy + 0.14, wz);
      dynamicGroup.add(ring);
      pulseRings.push(ring);

      const el = document.createElement("div");
      el.className = "lbl-stop";
      el.style.background = color;
      el.textContent = idx + 1 + ". " + st.name.split(" · ")[0];
      labelLayer.appendChild(el);
      overlays.push({ el, worldPos: new THREE.Vector3(wx, wy + 4.3, wz), kind: "stop" });

      if (idx > 0) {
        const prev = routeStops[idx - 1];
        const ppt = projection([prev.lng, prev.lat]);
        if (ppt) {
          const [px, pz] = toWorldXZ(ppt);
          const py = getSpotWorldY(prev.lng, prev.lat);
          const p0 = new THREE.Vector3(px, py + 0.55, pz);
          const p1 = new THREE.Vector3(wx, wy + 0.55, wz);
          const d = p0.distanceTo(p1);
          const midY = getSpotWorldY((prev.lng + st.lng) / 2, (prev.lat + st.lat) / 2);
          const peak = Math.max(p0.y, p1.y, midY) + Math.min(14, Math.max(3.6, d * 0.28));
          const curve = new THREE.QuadraticBezierCurve3(p0, new THREE.Vector3((px + wx) / 2, peak, (pz + wz) / 2), p1);
          routeLegs.push({ curve, color, from: prev, to: st });

          const tube = new THREE.Mesh(
            new THREE.TubeGeometry(curve, isLite ? 24 : 40, 0.11, isLite ? 6 : 8, false),
            isLite
              ? new THREE.MeshLambertMaterial({ color, emissive: color, emissiveIntensity: 0.45 })
              : new THREE.MeshStandardMaterial({ color, emissive: color, emissiveIntensity: 0.45, roughness: 0.3 })
          );
          dynamicGroup.add(tube);

          if (st.distance_from_prev_km > 0) {
            const legEl = document.createElement("div");
            legEl.className = "lbl-leg";
            legEl.style.borderColor = color;
            legEl.style.color = color;
            legEl.textContent = Math.round(st.distance_from_prev_km) + "km";
            labelLayer.appendChild(legEl);
            overlays.push({ el: legEl, worldPos: curve.getPoint(0.5).add(new THREE.Vector3(0, 1.0, 0)), kind: "leg" });
          }
        }
      }
    });

    const bgSpots: Array<{
      kind: "spot";
      id: string;
      name: string;
      city: string;
      price: number;
      elev: number;
      climate: string;
      wx: number;
      wz: number;
      wy: number;
    }> = [];

    spotsData.forEach((s) => {
      if (activeIds.has(s.id)) return;
      const pt = projection([s.lng, s.lat]);
      if (!pt) return;
      const [wx, wz] = toWorldXZ(pt);
      const wy = getSpotWorldY(s.lng, s.lat);
      const elev = sampleChinaElevationMeters(s.lng, s.lat);
      bgSpots.push({
        kind: "spot",
        id: s.id,
        name: s.name,
        city: s.city,
        price: s.price,
        elev,
        climate: classifyChinaClimate(s.lng, s.lat, elev).label,
        wx,
        wz,
        wy,
      });
    });

    if (bgSpots.length > 0) {
      const h = 0.68;
      const pillarGeo = new THREE.CylinderGeometry(0.065, 0.10, h, isLite ? 6 : 8);
      const pillarMat: THREE.Material = isLite
        ? new THREE.MeshLambertMaterial({ color: 0xfbbf24, emissive: 0xd97706, emissiveIntensity: 0.35 })
        : new THREE.MeshStandardMaterial({ color: 0xfbbf24, emissive: 0xd97706, emissiveIntensity: 0.35 });
      const capGeo = new THREE.SphereGeometry(0.18, isLite ? 6 : 8, isLite ? 6 : 8);
      const capMat: THREE.Material = isLite
        ? new THREE.MeshLambertMaterial({ color: 0xfef3c7, emissive: 0xf59e0b, emissiveIntensity: 0.4 })
        : new THREE.MeshStandardMaterial({ color: 0xfef3c7, emissive: 0xf59e0b, emissiveIntensity: 0.4 });

      const pillarInst = new THREE.InstancedMesh(pillarGeo, pillarMat, bgSpots.length);
      const capInst = new THREE.InstancedMesh(capGeo, capMat, bgSpots.length);
      const dummy = new THREE.Object3D();

      bgSpots.forEach((b, idx) => {
        dummy.position.set(b.wx, b.wy + h / 2, b.wz);
        dummy.updateMatrix();
        pillarInst.setMatrixAt(idx, dummy.matrix);

        dummy.position.set(b.wx, b.wy + h + 0.15, b.wz);
        dummy.updateMatrix();
        capInst.setMatrixAt(idx, dummy.matrix);
      });
      pillarInst.instanceMatrix.needsUpdate = true;
      capInst.instanceMatrix.needsUpdate = true;
      pillarInst.userData = { kind: "spot_instanced", items: bgSpots };
      capInst.userData = { kind: "spot_instanced", items: bgSpots };
      dynamicGroup.add(pillarInst);
      dynamicGroup.add(capInst);
    }

    if (showLabels) {
      for (const feat of chinaGeoJson.features) {
        const props = (feat.properties || {}) as unknown as Record<string, unknown>;
        const name = String(props.name || "");
        if (KEY_PROVS.indexOf(name) < 0) continue;
        const cp: [number, number] = Array.isArray(props.cp)
          ? [Number(props.cp[0]), Number(props.cp[1])]
          : [Number(props.longitude || 105), Number(props.latitude || 35)];
        const pt = projection(cp);
        if (!pt) continue;
        const [wx, wz] = toWorldXZ(pt);
        const wy = getSpotWorldY(cp[0], cp[1]);
        const el = document.createElement("div");
        el.className = "lbl-prov";
        el.textContent = name;
        labelLayer.appendChild(el);
        overlays.push({ el, worldPos: new THREE.Vector3(wx, wy + 0.35, wz), kind: "province" });
      }
    }
  }

  const raycaster = new THREE.Raycaster();
  const pointer = new THREE.Vector2();
  let downPos = { x: 0, y: 0 };

  renderer.domElement.addEventListener("pointerdown", (e) => {
    downPos = { x: e.clientX, y: e.clientY };
  });

  renderer.domElement.addEventListener("pointerup", (e) => {
    if (Math.hypot(e.clientX - downPos.x, e.clientY - downPos.y) > 10) return;
    const rect = renderer.domElement.getBoundingClientRect();
    pointer.x = ((e.clientX - rect.left) / rect.width) * 2 - 1;
    pointer.y = -((e.clientY - rect.top) / rect.height) * 2 + 1;
    raycaster.setFromCamera(pointer, camera);

    const hits = raycaster.intersectObjects(dynamicGroup.children, true);
    let d: Record<string, any> | null = null;
    for (const h of hits) {
      const ud = h.object.userData as any;
      if (ud && ud.kind === "spot") {
        d = ud;
        break;
      }
      if (ud && ud.kind === "spot_instanced" && typeof h.instanceId === "number" && Array.isArray(ud.items)) {
        d = ud.items[h.instanceId] || null;
        if (d) break;
      }
    }
    if (d) {
      flyTarget = {
        target: new THREE.Vector3(d.wx * 0.45, 2.2, d.wz * 0.45),
        camPos: new THREE.Vector3(d.wx * 0.55 + 2, 48, d.wz * 0.55 + 45),
      };
      callBridge("onSpotSelected", JSON.stringify(d));
      return;
    }

    const provHits = raycaster.intersectObjects(provItems.map((i) => i.mesh), false);
    if (provHits.length > 0) {
      callBridge("onProvinceHover", JSON.stringify(provHits[0].object.userData));
    }
  });

  function onResize() {
    const s = getViewportSize();
    camera.aspect = s.w / s.h;
    camera.updateProjectionMatrix();
    renderer.setSize(s.w, s.h);
  }
  window.addEventListener("resize", onResize);
  window.addEventListener("load", onResize);

  const clock = new THREE.Clock();
  const tmpVec = new THREE.Vector3();

  function updateFlightVisuals(deltaSec: number) {
    if (routeLegs.length === 0) {
      aircraft.visible = false;
      contrailDots.forEach((d) => {
        d.visible = false;
      });
      contrailHistory.length = 0;
      flightPlaying = false;
      return;
    }
    aircraft.visible = true;
    if (flightPlaying) {
      const stepPerSec = 1 / Math.max(5, routeLegs.length * 3.0);
      flightProgress += deltaSec * stepPerSec;
      if (flightProgress >= 1) {
        flightProgress = 0;
        contrailHistory.length = 0;
      }
    } else {
      const dur = routeLegs.length * 1.85;
      flightProgress = (clock.getElapsedTime() % dur) / dur;
    }

    const scaled = Math.min(routeLegs.length - 0.0001, Math.max(0, flightProgress * routeLegs.length));
    const idx = Math.floor(scaled);
    const localT = scaled - idx;
    const leg = routeLegs[idx];
    const curPos = leg.curve.getPoint(localT);
    const aheadT = Math.min(1, localT + 0.03);
    const aheadPos = leg.curve.getPoint(aheadT);

    aircraft.position.copy(curPos);
    if (aheadPos.distanceToSquared(curPos) > 1e-6) {
      aircraft.lookAt(aheadPos);
      const tangent = leg.curve.getTangent(localT);
      const bank = Math.max(-0.45, Math.min(0.45, -tangent.x * 0.35));
      aircraft.rotateZ(bank);
    }

    if (contrailHistory.length === 0 || contrailHistory[0].distanceTo(curPos) > 0.38) {
      contrailHistory.unshift(curPos.clone());
      if (contrailHistory.length > contrailDots.length) contrailHistory.pop();
    }
    for (let i = 0; i < contrailDots.length; i++) {
      if (i + 1 < contrailHistory.length) {
        contrailDots[i].visible = true;
        contrailDots[i].position.copy(contrailHistory[i + 1]);
      } else {
        contrailDots[i].visible = false;
      }
    }

    if (flightPlaying) {
      const desiredTarget = curPos.clone().multiplyScalar(0.65);
      desiredTarget.y = Math.max(2.2, curPos.y * 0.45);
      const desiredCam = new THREE.Vector3(curPos.x * 0.52 + 4, 38, curPos.z * 0.52 + 34);
      controls.target.lerp(desiredTarget, 0.06);
      camera.position.lerp(desiredCam, 0.05);

      const now = performance.now();
      if (now - lastFlightEmitAt > 240) {
        lastFlightEmitAt = now;
        const curLat = leg.from.lat + (leg.to.lat - leg.from.lat) * localT;
        const curLng = leg.from.lng + (leg.to.lng - leg.from.lng) * localT;
        const elev = Math.round(sampleChinaElevationMeters(curLng, curLat));
        const climate = classifyChinaClimate(curLng, curLat, elev).label;
        callBridge(
          "onFlightStep",
          JSON.stringify({
            legIdx: idx,
            totalLegs: routeLegs.length,
            fromName: leg.from.name,
            toName: leg.to.name,
            distKm: Math.round(leg.to.distance_from_prev_km || 0),
            elevMeters: elev,
            climate,
            progress: flightProgress,
          })
        );
      }
    }
  }

  function animate() {
    if (switchedToFallback) return;
    requestAnimationFrame(animate);
    const dt = clock.getDelta();
    const elapsed = clock.elapsedTime;

    if (!flightPlaying && flyTarget) {
      camera.position.lerp(flyTarget.camPos, 0.08);
      controls.target.lerp(flyTarget.target, 0.08);
      if (camera.position.distanceTo(flyTarget.camPos) < 0.3) flyTarget = null;
    }

    controls.autoRotate = autoRotate && !flightPlaying;
    controls.autoRotateSpeed = 0.85;
    controls.update();

    pulseRings.forEach((r, i) => {
      const s = 1 + 0.45 * Math.sin(elapsed * 3.2 + i * 0.8);
      r.scale.set(s, s, 1);
    });
    crystals.forEach((c, i) => {
      c.rotation.y = elapsed * 1.8 + i * 0.7;
    });

    updateFlightVisuals(dt);

    renderer.render(scene, camera);

    const sz = getViewportSize();
    const cw = sz.w;
    const ch = sz.h;
    const boxes: Array<[number, number, number, number]> = [];
    for (const ov of overlays) {
      tmpVec.copy(ov.worldPos).project(camera);
      if (tmpVec.z > 1 || tmpVec.z < -1) {
        ov.el.style.display = "none";
        continue;
      }
      const sx = (tmpVec.x * 0.5 + 0.5) * cw;
      const sy = (-tmpVec.y * 0.5 + 0.5) * ch;
      const bw = ov.kind === "stop" ? 76 : 44;
      const bh = ov.kind === "stop" ? 24 : 18;
      const x1 = sx - bw / 2;
      const y1 = sy - bh;
      const x2 = sx + bw / 2;
      const y2 = sy;

      if (ov.kind === "province") {
        if (boxes.some((b) => !(x2 < b[0] - 4 || x1 > b[2] + 4 || y2 < b[1] - 3 || y1 > b[3] + 3))) {
          ov.el.style.display = "none";
          continue;
        }
      }
      boxes.push([x1, y1, x2, y2]);
      ov.el.style.display = "block";
      ov.el.style.transform = "translate3d(" + sx + "px, " + sy + "px, 0) translate(-50%, -100%)";
    }
  }

  window.RoamMap = {
    setSpots(input) {
      try {
        spotsData = typeof input === "string" ? JSON.parse(input) : input;
        rebuildDynamic();
      } catch (_e) {}
    },
    setRoute(input) {
      try {
        routeStops = flattenRouteInput(input);
        flightProgress = 0;
        rebuildDynamic();
      } catch (_e) {}
    },
    setMode(mode: TerrainColorMode) {
      currentMode = mode;
      for (const item of provItems) {
        const attr = item.data.geometry.getAttribute("color") as THREE.BufferAttribute;
        const arr = mode === "climate" ? item.data.climateColors : mode === "holo" ? item.data.holoColors : item.data.elevationColors;
        (attr.array as Float32Array).set(arr);
        attr.needsUpdate = true;
      }
    },
    setShowLabels(show: boolean) {
      showLabels = show;
      rebuildDynamic();
    },
    setAutoRotate(enabled: boolean) {
      autoRotate = enabled;
    },
    setCamera(preset: "3d" | "top") {
      flightPlaying = false;
      flyTarget =
        preset === "3d"
          ? { camPos: new THREE.Vector3(1.5, 72, 70), target: new THREE.Vector3(0, 2.2, 1.5) }
          : { camPos: new THREE.Vector3(0, 108, 0.01), target: new THREE.Vector3(0, 2.2, 1.5) };
    },
    focusSpot(spotId: string) {
      flightPlaying = false;
      const s = spotsData.find((x) => x.id === spotId);
      if (!s) return;
      const pt = projection([s.lng, s.lat]);
      if (!pt) return;
      const [wx, wz] = toWorldXZ(pt);
      flyTarget = {
        target: new THREE.Vector3(wx * 0.45, 2.2, wz * 0.45),
        camPos: new THREE.Vector3(wx * 0.55 + 2, 46, wz * 0.55 + 42),
      };
    },
    zoom(factor: number) {
      flyTarget = null;
      const offset = camera.position.clone().sub(controls.target).multiplyScalar(factor);
      const len = offset.length();
      if (len < 24) offset.setLength(24);
      if (len > 145) offset.setLength(145);
      camera.position.copy(controls.target).add(offset);
      controls.update();
    },
    startFlightTour() {
      if (routeLegs.length === 0) return;
      flyTarget = null;
      flightPlaying = true;
    },
    pauseFlightTour() {
      flightPlaying = false;
    },
    setFlightProgress(t: number) {
      flightProgress = Math.max(0, Math.min(0.999, t));
    },
  };

  rebuildDynamic();
  animate();
  callBridge("onMapReady");
}

function boot() {
  const tier = detectWebGLTier();
  if (tier === "full" || tier === "lite") {
    try {
      startWebGL3D(tier);
      return;
    } catch (_e) {
      rootEl.innerHTML = "";
      labelLayer.innerHTML = "";
    }
  }
  startCanvas3DFallback([], [], "elevation");
}

boot();
