import { geoMercator } from "d3-geo";
import * as THREE from "three";
import { OrbitControls } from "three/examples/jsm/controls/OrbitControls.js";
import chinaGeoJson from "china-map-geojson/lib/china.js";
import {
  buildExtrudedChinaProvinces,
  classifyChinaClimate,
  getSpotWorldY,
  PROJ_H,
  PROJ_W,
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

const rootEl = document.getElementById("map-root")!;
const labelLayer = document.getElementById("label-layer")!;

const projection = geoMercator().fitExtent(
  [
    [24, 24],
    [PROJ_W - 24, PROJ_H - 24],
  ],
  chinaGeoJson
);

const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, powerPreference: "high-performance" });
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
renderer.setSize(window.innerWidth, window.innerHeight);
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.15;
rootEl.appendChild(renderer.domElement);

const scene = new THREE.Scene();
scene.fog = new THREE.FogExp2(0x090d16, 0.0032);

const camera = new THREE.PerspectiveCamera(40, window.innerWidth / window.innerHeight, 0.5, 500);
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

scene.add(new THREE.HemisphereLight(0xfef9ee, 0x0b2938, 1.05));
const sunLight = new THREE.DirectionalLight(0xfff6e5, 2.35);
sunLight.position.set(48, 72, 34);
sunLight.castShadow = true;
sunLight.shadow.mapSize.set(1024, 1024);
scene.add(sunLight);

const rimLight = new THREE.DirectionalLight(0xbae6fd, 0.85);
rimLight.position.set(-54, 38, -42);
scene.add(rimLight);

// Deep oceanic pedestal disc replacing synthetic neon grid
const baseDisc = new THREE.Mesh(
  new THREE.CylinderGeometry(58, 60, 0.45, 72),
  new THREE.MeshStandardMaterial({ color: 0x0b2538, roughness: 0.65, metalness: 0.12, transparent: true, opacity: 0.94 })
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
    { y: 1.25, c: new THREE.Color("#2f6f4e") }, // Coastal & eastern plains jade green
    { y: 2.05, c: new THREE.Color("#5c985e") }, // Fertile river valleys
    { y: 2.95, c: new THREE.Color("#93af64") }, // Foothills olive meadow
    { y: 4.15, c: new THREE.Color("#c8a86b") }, // Loess & Gobi golden sandstone
    { y: 5.55, c: new THREE.Color("#96745b") }, // Alpine mountain granite
    { y: 7.10, c: new THREE.Color("#cfdbe3") }, // High scree & frost
    { y: 8.60, c: new THREE.Color("#f8fafc") }, // Permanent Himalayan snow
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

  const mat = new THREE.MeshPhysicalMaterial({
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

// Detailed Articulated 3D Passenger Jet (+Z forward) + Fading Contrail Wake
function buildAirplaneMesh(): THREE.Group {
  const jet = new THREE.Group();
  const bodyMat = new THREE.MeshStandardMaterial({ color: 0xf8fafc, roughness: 0.25, metalness: 0.35 });
  const wingMat = new THREE.MeshStandardMaterial({ color: 0xe2e8f0, roughness: 0.35, metalness: 0.4 });
  const liveryMat = new THREE.MeshStandardMaterial({ color: 0x0f766e, emissive: 0x0d9488, emissiveIntensity: 0.25, roughness: 0.3 });
  const goldMat = new THREE.MeshStandardMaterial({ color: 0xf59e0b, emissive: 0xd97706, emissiveIntensity: 0.35 });
  const glassMat = new THREE.MeshStandardMaterial({ color: 0x0f172a, roughness: 0.1, metalness: 0.9 });

  // Fuselage tube along Z
  const fuselage = new THREE.Mesh(new THREE.CylinderGeometry(0.20, 0.16, 1.9, 14), bodyMat);
  fuselage.rotation.x = Math.PI / 2;
  jet.add(fuselage);

  // Nose & tail cones
  const nose = new THREE.Mesh(new THREE.ConeGeometry(0.20, 0.56, 14), bodyMat);
  nose.rotation.x = Math.PI / 2;
  nose.position.z = 1.23;
  jet.add(nose);

  const tailCone = new THREE.Mesh(new THREE.ConeGeometry(0.16, 0.48, 12), liveryMat);
  tailCone.rotation.x = -Math.PI / 2;
  tailCone.position.z = -1.19;
  jet.add(tailCone);

  // Cockpit windshield
  const cockpit = new THREE.Mesh(new THREE.BoxGeometry(0.22, 0.10, 0.28), glassMat);
  cockpit.position.set(0, 0.13, 0.95);
  cockpit.rotation.x = 0.28;
  jet.add(cockpit);

  // Swept Left & Right Main Wings
  const wingShape = new THREE.Shape();
  wingShape.moveTo(0, 0.35);
  wingShape.lineTo(1.55, -0.58);
  wingShape.lineTo(1.55, -0.82);
  wingShape.lineTo(0, -0.32);
  wingShape.closePath();
  const wingGeo = new THREE.ExtrudeGeometry(wingShape, { depth: 0.05, bevelEnabled: true, bevelThickness: 0.015, bevelSize: 0.015, bevelSegments: 1 });
  wingGeo.rotateX(Math.PI / 2);

  const rightWing = new THREE.Mesh(wingGeo, wingMat);
  rightWing.position.set(0.12, -0.02, 0.20);
  jet.add(rightWing);

  const leftWing = rightWing.clone();
  leftWing.scale.x = -1;
  leftWing.position.set(-0.12, -0.02, 0.20);
  jet.add(leftWing);

  // Jade wingtip winglets
  const wingletGeo = new THREE.BoxGeometry(0.05, 0.22, 0.22);
  const wR = new THREE.Mesh(wingletGeo, liveryMat);
  wR.position.set(1.65, 0.08, -0.48);
  wR.rotation.z = -0.25;
  jet.add(wR);
  const wL = wR.clone();
  wL.position.x = -1.65;
  wL.rotation.z = 0.25;
  jet.add(wL);

  // Twin underwing turbofan engines
  for (const sx of [-0.62, 0.62]) {
    const pod = new THREE.Mesh(new THREE.CylinderGeometry(0.10, 0.09, 0.44, 12), wingMat);
    pod.rotation.x = Math.PI / 2;
    pod.position.set(sx, -0.15, 0.14);
    jet.add(pod);
    const glow = new THREE.Mesh(new THREE.SphereGeometry(0.075, 8, 8), goldMat);
    glow.position.set(sx, -0.15, -0.10);
    jet.add(glow);
  }

  // Vertical Tail Fin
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

  // Horizontal Tail Stabilizers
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

let spotsData: SpotItem[] = [];
let routeStops: RouteStop[] = [];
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
      new THREE.CylinderGeometry(0.36, 0.52, h, 14),
      new THREE.MeshStandardMaterial({ color, emissive: color, emissiveIntensity: 0.65, roughness: 0.2 })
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
      new THREE.MeshStandardMaterial({ color: 0xffffff, emissive: color, emissiveIntensity: 0.55 })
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
    el.textContent = `${idx + 1}. ${st.name.split(" · ")[0]}`;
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
        const dist = p0.distanceTo(p1);
        const midY = getSpotWorldY((prev.lng + st.lng) / 2, (prev.lat + st.lat) / 2);
        const peak = Math.max(p0.y, p1.y, midY) + Math.min(14, Math.max(3.6, dist * 0.28));
        const curve = new THREE.QuadraticBezierCurve3(p0, new THREE.Vector3((px + wx) / 2, peak, (pz + wz) / 2), p1);
        routeLegs.push({ curve, color, from: prev, to: st });

        const tube = new THREE.Mesh(
          new THREE.TubeGeometry(curve, 40, 0.11, 8, false),
          new THREE.MeshStandardMaterial({ color, emissive: color, emissiveIntensity: 0.45, roughness: 0.3 })
        );
        dynamicGroup.add(tube);

        if (st.distance_from_prev_km > 0) {
          const legEl = document.createElement("div");
          legEl.className = "lbl-leg";
          legEl.style.borderColor = color;
          legEl.style.color = color;
          legEl.textContent = `${Math.round(st.distance_from_prev_km)}km`;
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
    const pillarGeo = new THREE.CylinderGeometry(0.065, 0.10, h, 8);
    const pillarMat = new THREE.MeshStandardMaterial({ color: 0xfbbf24, emissive: 0xd97706, emissiveIntensity: 0.35 });
    const capGeo = new THREE.SphereGeometry(0.18, 8, 8);
    const capMat = new THREE.MeshStandardMaterial({ color: 0xfef3c7, emissive: 0xf59e0b, emissiveIntensity: 0.4 });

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
      if (!KEY_PROVS.includes(name)) continue;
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
    if (ud?.kind === "spot") {
      d = ud;
      break;
    }
    if (ud?.kind === "spot_instanced" && typeof h.instanceId === "number" && Array.isArray(ud.items)) {
      d = ud.items[h.instanceId] || null;
      if (d) break;
    }
  }
  if (d) {
    flyTarget = {
      target: new THREE.Vector3(d.wx * 0.45, 2.2, d.wz * 0.45),
      camPos: new THREE.Vector3(d.wx * 0.55 + 2, 48, d.wz * 0.55 + 45),
    };
    window.AndroidBridge?.onSpotSelected?.(JSON.stringify(d));
    return;
  }

  const provHits = raycaster.intersectObjects(provItems.map((i) => i.mesh), false);
  if (provHits.length > 0) {
    const p = provHits[0].object.userData;
    window.AndroidBridge?.onProvinceHover?.(JSON.stringify(p));
  }
});

window.addEventListener("resize", () => {
  camera.aspect = window.innerWidth / window.innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(window.innerWidth, window.innerHeight);
});

const clock = new THREE.Clock();
const tmpVec = new THREE.Vector3();

function updateFlightVisuals(deltaSec: number) {
  if (routeLegs.length === 0) {
    aircraft.visible = false;
    contrailDots.forEach((d) => (d.visible = false));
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
    flightProgress = ((clock.getElapsedTime() % dur) / dur);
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

  // Record trailing wingtip/engine contrail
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
      window.AndroidBridge?.onFlightStep?.(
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

  const cw = window.innerWidth;
  const ch = window.innerHeight;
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
    ov.el.style.transform = `translate3d(${sx}px, ${sy}px, 0) translate(-50%, -100%)`;
  }
}

window.RoamMap = {
  setSpots(input) {
    try {
      spotsData = typeof input === "string" ? JSON.parse(input) : input;
      rebuildDynamic();
    } catch {}
  },
  setRoute(input) {
    try {
      const parsed = typeof input === "string" ? JSON.parse(input) : input;
      if (Array.isArray(parsed)) {
        routeStops = parsed;
      } else if (parsed && Array.isArray(parsed.days)) {
        const flat: RouteStop[] = [];
        parsed.days.forEach((d: { day?: string; stops?: RouteStop[] }, dIdx: number) => {
          (d.stops || []).forEach((st: RouteStop) => {
            flat.push({ ...st, day: d.day || `D${dIdx + 1}`, day_idx: dIdx });
          });
        });
        routeStops = flat;
      }
      flightProgress = 0;
      rebuildDynamic();
    } catch {}
  },
  setMode(mode: TerrainColorMode) {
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
window.AndroidBridge?.onMapReady?.();
