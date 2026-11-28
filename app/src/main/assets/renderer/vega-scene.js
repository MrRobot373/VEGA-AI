// VEGA vehicle renderer. Bundled locally; no network access.
// Bridge protocol (v1):
//   Android -> JS : window.vega.loadModel({url, bindings, label})
//                   window.vega.apply(stateSnapshot)
//                   window.vega.focus(targetId | null)
//   JS -> Android : VegaBridge.post(JSON.stringify({v:1, type, ...}))
// State values are owned by the Android simulator; this file only animates
// toward them. Nothing here decides whether an action succeeded.
import * as THREE from './lib/three.module.min.js';
import { GLTFLoader } from './lib/addons/loaders/GLTFLoader.js';
import { OrbitControls } from './lib/addons/controls/OrbitControls.js';
import { RoomEnvironment } from './lib/addons/environments/RoomEnvironment.js';
import { MeshoptDecoder } from './lib/addons/libs/meshopt_decoder.module.js';
import { hotspots, HOTSPOT_CSS } from './scene-common.js';

const PROTOCOL = 1;
const css = document.createElement('style'); css.textContent = HOTSPOT_CSS; document.head.appendChild(css);
const post = (msg) => {
  msg.v = PROTOCOL;
  try { window.VegaBridge && window.VegaBridge.post(JSON.stringify(msg)); } catch (e) { /* bridge absent in browser tests */ }
};

const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' });
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
renderer.setSize(window.innerWidth, window.innerHeight);
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.0;
renderer.setClearColor(0x000000, 0);
document.body.appendChild(renderer.domElement);

const scene = new THREE.Scene();
const pmrem = new THREE.PMREMGenerator(renderer);
scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;

const camera = new THREE.PerspectiveCamera(32, window.innerWidth / window.innerHeight, 0.1, 100);
const controls = new OrbitControls(camera, renderer.domElement);
controls.enableDamping = true;
controls.enablePan = false;
controls.minDistance = 4.0;
controls.maxDistance = 14;
controls.maxPolarAngle = Math.PI * 0.49;
controls.target.set(0, 0.7, 0);

const key = new THREE.DirectionalLight(0xffffff, 1.6);
key.position.set(-4, 8, -3);
scene.add(key);
scene.add(new THREE.HemisphereLight(0xdfe7ef, 0x202428, 0.6));

// Soft contact shadow (static texture; no real-time shadow maps on IVI GPUs).
function shadowTexture() {
  const c = document.createElement('canvas'); c.width = c.height = 256;
  const g = c.getContext('2d');
  const grd = g.createRadialGradient(128, 128, 10, 128, 128, 128);
  grd.addColorStop(0, 'rgba(0,0,0,0.55)'); grd.addColorStop(0.55, 'rgba(0,0,0,0.25)'); grd.addColorStop(1, 'rgba(0,0,0,0)');
  g.fillStyle = grd; g.fillRect(0, 0, 256, 256);
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; return t;
}
const shadow = new THREE.Mesh(new THREE.PlaneGeometry(1, 1),
  new THREE.MeshBasicMaterial({ map: shadowTexture(), transparent: true, depthWrite: false }));
shadow.rotation.x = -Math.PI / 2; shadow.position.y = 0.002;
scene.add(shadow);

// ---------------------------------------------------------------- camera rig
const VIEWS = {
  home:   { pos: [-4.9, 2.15, -5.15], target: [0, 0.62, 0.15] },
  'door.fl': { pos: [-6.8, 2.2, -1.6], target: [-0.4, 0.8, -0.6] },
  'door.rl': { pos: [-6.8, 2.2, 1.6], target: [-0.4, 0.8, 0.5] },
  'door.fr': { pos: [6.8, 2.2, -1.6], target: [0.4, 0.8, -0.6] },
  'door.rr': { pos: [6.8, 2.2, 1.6], target: [0.4, 0.8, 0.5] },
  hood:   { pos: [-2.6, 3.4, -7.2], target: [0, 0.8, -1.2] },
  trunk:  { pos: [2.6, 3.2, 7.4], target: [0, 0.9, 1.4] },
  lights: { pos: [-3.2, 1.6, -7.6], target: [0, 0.6, -1.5] },
  top:    { pos: [0.01, 11, 0], target: [0, 0, 0] },
  rear:   { pos: [3.5, 2.4, 7.5], target: [0, 0.7, 0] },
};
let camAnim = null;
function goView(id) {
  const v = VIEWS[id] || VIEWS.home;
  camAnim = {
    t0: performance.now(), dur: 900,
    fromPos: camera.position.clone(), toPos: new THREE.Vector3(...v.pos),
    fromTgt: controls.target.clone(), toTgt: new THREE.Vector3(...v.target),
  };
}
camera.position.set(...VIEWS.home.pos);
let userInteracting = false;
controls.addEventListener('start', () => { userInteracting = true; camAnim = null; });
controls.addEventListener('end', () => { userInteracting = false; });
renderer.domElement.addEventListener('dblclick', () => goView('home'));

// ---------------------------------------------------------------- model
const loader = new GLTFLoader();
loader.setMeshoptDecoder(MeshoptDecoder);
let car = null;        // normalized root
let bound = {};        // semanticId -> {node, axis, sign, openRad, current, target}
let lamps = {};        // group -> [materials]
let wheels = [];
let paintMats = [];
let state = {};
let anchors = null;
const lockSvg = (locked) => locked
  ? '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="5" y="11" width="14" height="9" rx="2"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/></svg>'
  : '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="5" y="11" width="14" height="9" rx="2"/><path d="M8 11V8a4 4 0 0 1 7.6-1.8"/></svg>';
const hs = hotspots(camera, (id) => post({ type: 'hotspot', id }));
function refreshHotspots() {
  if (!anchors) return;
  const L = state.labels || {};
  const list = [];
  if (L.front) list.push({ id: 'front', at: anchors.front, active: !!L.frontOpen, html: `${L.frontOpen ? 'Close' : 'Open'}<br>${L.front}` });
  if (L.rear) list.push({ id: 'rear', at: anchors.rear, active: !!L.rearOpen, html: `${L.rearOpen ? 'Close' : 'Open'}<br>${L.rear}` });
  if (L.port) list.push({ id: 'port', at: anchors.port, active: !!L.portOpen, html: L.port });
  list.push({ id: 'lock', at: anchors.lock, active: L.locked === false, html: lockSvg(L.locked !== false) });
  hs.set(list);
}
const badge = document.getElementById('badge');

function disposeCar() {
  if (!car) return;
  scene.remove(car);
  car.traverse((o) => {
    if (o.geometry) o.geometry.dispose();
    if (o.material) [].concat(o.material).forEach((m) => { for (const k in m) if (m[k] && m[k].isTexture) m[k].dispose(); m.dispose(); });
  });
  car = null; bound = {}; lamps = {}; wheels = []; paintMats = [];
}

function normalise(root) {
  const holder = new THREE.Group();
  holder.add(root);
  root.updateMatrixWorld(true);
  const box = new THREE.Box3().setFromObject(root);
  const size = box.getSize(new THREE.Vector3());
  const length = Math.max(size.x, size.z);
  const s = 4.6 / length;
  root.scale.multiplyScalar(s);
  root.updateMatrixWorld(true);
  const b2 = new THREE.Box3().setFromObject(root);
  const c = b2.getCenter(new THREE.Vector3());
  root.position.x -= c.x; root.position.z -= c.z; root.position.y -= b2.min.y;
  const fin = b2.getSize(new THREE.Vector3());
  shadow.scale.set(fin.x * 1.7, fin.z * 1.25, 1);
  const hz = fin.z / 2, hy = fin.y;
  anchors = {
    front: new THREE.Vector3(0, hy * 0.62, -hz + fin.z * 0.13),
    rear: new THREE.Vector3(0, hy * 0.78, hz + 0.05),
    port: new THREE.Vector3(-fin.x / 2 - 0.05, hy * 0.62, hz - fin.z * 0.2),
    lock: new THREE.Vector3(0, hy + 0.22, fin.z * 0.02),
  };
  refreshHotspots();
  return holder;
}

function applyBindings(root, bindings) {
  const byName = {};
  root.traverse((o) => { if (o.name) byName[o.name] = o; });
  const missing = [];
  for (const [id, b] of Object.entries(bindings.motions || {})) {
    const node = byName[b.node];
    if (!node) { missing.push(id); continue; }
    bound[id] = {
      node, axis: new THREE.Vector3(...b.axis).normalize(), openRad: THREE.MathUtils.degToRad(b.openDeg),
      base: node.quaternion.clone(), current: 0, target: 0, durationMs: b.durationMs || 900,
    };
  }
  for (const [group, names] of Object.entries(bindings.lamps || {})) {
    lamps[group] = [];
    for (const n of names) {
      const node = byName[n];
      if (!node) { missing.push(`lamp.${group}:${n}`); continue; }
      node.traverse((o) => {
        if (!o.isMesh) return;
        o.material = [].concat(o.material).map((m) => m.clone());
        if (o.material.length === 1) o.material = o.material[0];
        [].concat(o.material).forEach((m) => { m.emissive = m.emissive || new THREE.Color(0); lamps[group].push(m); });
      });
    }
  }
  for (const n of bindings.wheels || []) { if (byName[n]) wheels.push(byName[n]); else missing.push(`wheel:${n}`); }
  root.traverse((o) => {
    if (!o.isMesh) return;
    [].concat(o.material).forEach((m) => { if (m && (bindings.paintMaterials || []).includes(m.name)) paintMats.push(m); });
  });
  return missing;
}

function placeholderCar() {
  // Original neutral clay model so the cockpit works before a licensed GLB is imported.
  const root = new THREE.Group(); root.name = 'placeholder';
  const body = new THREE.MeshPhysicalMaterial({ color: 0x8d949c, metalness: 0.4, roughness: 0.35, clearcoat: 1, name: 'paint' });
  const glass = new THREE.MeshPhysicalMaterial({ color: 0x111418, metalness: 0, roughness: 0.05, transmission: 0.2, transparent: true, opacity: 0.85 });
  const dark = new THREE.MeshStandardMaterial({ color: 0x15181b, roughness: 0.8 });
  const lampMat = () => new THREE.MeshStandardMaterial({ color: 0x2a2e33, emissive: 0x000000, roughness: 0.3 });
  const side = new THREE.Shape();
  side.moveTo(-2.3, 0.35); side.lineTo(2.25, 0.35); side.quadraticCurveTo(2.4, 0.4, 2.38, 0.7);
  side.lineTo(2.2, 0.9); side.lineTo(1.0, 1.0); side.quadraticCurveTo(0.4, 1.55, -0.6, 1.55);
  side.quadraticCurveTo(-1.8, 1.5, -2.25, 1.05); side.lineTo(-2.35, 0.6); side.closePath();
  const g = new THREE.ExtrudeGeometry(side, { depth: 1.8, bevelEnabled: true, bevelSize: 0.08, bevelThickness: 0.08, bevelSegments: 3 });
  g.translate(0, 0, -0.9); g.rotateY(Math.PI / 2);
  const shell = new THREE.Mesh(g, body); root.add(shell);
  const cabin = new THREE.Mesh(new THREE.BoxGeometry(1.62, 0.42, 2.0), glass); cabin.position.set(0, 1.18, 0.25); root.add(cabin);
  const wheelGeo = new THREE.CylinderGeometry(0.36, 0.36, 0.26, 32); wheelGeo.rotateZ(Math.PI / 2);
  for (const [n, z] of [['axle_front', -1.45], ['axle_rear', 1.45]]) {
    const axle = new THREE.Group(); axle.name = n; axle.position.set(0, 0.36, z);
    for (const x of [-0.86, 0.86]) { const w = new THREE.Mesh(wheelGeo, dark); w.position.x = x; axle.add(w); }
    root.add(axle);
  }
  const door = (name, x, z0, z1) => {
    const pivot = new THREE.Group(); pivot.name = name; pivot.position.set(x, 0.75, z0);
    const p = new THREE.Mesh(new THREE.BoxGeometry(0.05, 0.62, z1 - z0), body); p.position.set(0, 0, (z1 - z0) / 2);
    pivot.add(p); root.add(pivot);
  };
  door('door_fl', -0.97, -0.75, 0.35); door('door_fr', 0.97, -0.75, 0.35);
  door('door_rl', -0.97, 0.35, 1.3); door('door_rr', 0.97, 0.35, 1.3);
  const hood = new THREE.Group(); hood.name = 'hood'; hood.position.set(0, 0.98, -1.0);
  const hp = new THREE.Mesh(new THREE.BoxGeometry(1.7, 0.04, 1.2), body); hp.position.z = -0.6; hood.add(hp); root.add(hood);
  const boot = new THREE.Group(); boot.name = 'boot'; boot.position.set(0, 1.45, 1.75);
  const bp = new THREE.Mesh(new THREE.BoxGeometry(1.6, 0.6, 0.05), glass); bp.position.set(0, -0.3, 0.25); bp.rotation.x = 0.5; boot.add(bp); root.add(boot);
  const lamp = (name, x, y, z, w) => { const m = new THREE.Mesh(new THREE.BoxGeometry(w, 0.06, 0.04), lampMat()); m.name = name; m.position.set(x, y, z); root.add(m); };
  lamp('head_l', -0.62, 0.82, -2.36, 0.4); lamp('head_r', 0.62, 0.82, -2.36, 0.4);
  lamp('sig_l', -0.9, 0.78, -2.3, 0.1); lamp('sig_r', 0.9, 0.78, -2.3, 0.1);
  lamp('tail', 0, 0.95, 2.36, 1.6);
  return {
    root, label: 'Placeholder model · import a vehicle GLB in Master Studio',
    bindings: {
      motions: {
        'door.fl': { node: 'door_fl', axis: [0, 1, 0], openDeg: -65 }, 'door.fr': { node: 'door_fr', axis: [0, 1, 0], openDeg: 65 },
        'door.rl': { node: 'door_rl', axis: [0, 1, 0], openDeg: -65 }, 'door.rr': { node: 'door_rr', axis: [0, 1, 0], openDeg: 65 },
        hood: { node: 'hood', axis: [1, 0, 0], openDeg: 50 }, trunk: { node: 'boot', axis: [1, 0, 0], openDeg: -70 },
      },
      lamps: { head: ['head_l', 'head_r'], left: ['sig_l'], right: ['sig_r'], tail: ['tail'] },
      wheels: ['axle_front', 'axle_rear'], paintMaterials: ['paint'],
    },
  };
}

function install(root, bindings, label) {
  disposeCar();
  car = normalise(root);
  const missing = applyBindings(root, bindings);
  wake(800); // a model that loads asynchronously must draw once it arrives
  scene.add(car);
  badge.textContent = '';
  applyState(state, true);
  post({ type: 'modelLoaded', bound: Object.keys(bound), lamps: Object.keys(lamps), missing });
}

function loadModel(spec) {
  if (!spec || !spec.url) {
    const p = placeholderCar();
    install(p.root, p.bindings, p.label);
    return;
  }
  loader.load(spec.url,
    (gltf) => install(gltf.scene, spec.bindings || {}, spec.label || ''),
    undefined,
    (err) => {
      post({ type: 'modelError', message: String(err && err.message || err) });
      const p = placeholderCar(); install(p.root, p.bindings, 'Model failed to load · showing placeholder');
    });
}

// ---------------------------------------------------------------- state
const LAMP_COLORS = { head: 0xf4f7ff, left: 0xffa31a, right: 0xffa31a, tail: 0xff2a2a, reverse: 0xffffff, drl: 0xf4f7ff };
let blinkOn = false;
function setLamp(group, on, intensity = 2.2) {
  for (const m of lamps[group] || []) { m.emissive.setHex(on ? LAMP_COLORS[group] || 0xffffff : 0x000000); m.emissiveIntensity = on ? intensity : 0; }
}
function applyState(s, instant = false) {
  state = s || {};
  const d = state.doors || {};
  const targets = { 'door.fl': d.fl, 'door.fr': d.fr, 'door.rl': d.rl, 'door.rr': d.rr, hood: state.hood, trunk: state.trunk };
  for (const [id, v] of Object.entries(targets)) {
    const b = bound[id]; if (!b || v === undefined) continue;
    b.target = Math.min(1, Math.max(0, v));
    if (instant) b.current = b.target;
  }
  if (state.paint) for (const m of paintMats) m.color.set(state.paint);
  if (state.accent) document.body.style.setProperty('--accent', state.accent);
  document.body.style.setProperty('--fg', state.theme === 'light' ? '#16181b' : '#eceded');
  document.body.style.setProperty('--shadow', state.theme === 'light' ? '0 0 8px rgba(255,255,255,.9)' : '0 1px 6px rgba(0,0,0,.5)');
  refreshHotspots();
}
function updateLamps() {
  const L = state.lights || {};
  const head = L.head === 'low' || L.head === 'high' || L.head === 'auto';
  setLamp('head', head || L.drl, L.head === 'high' ? 3.5 : 2.2);
  setLamp('drl', !!L.drl);
  setLamp('tail', head || !!L.brake, L.brake ? 3.2 : 1.6);
  setLamp('reverse', !!L.reverse);
  const blinkL = L.hazard || L.left, blinkR = L.hazard || L.right;
  setLamp('left', blinkL && blinkOn); setLamp('right', blinkR && blinkOn);
}

// Render on demand (see scene-common.js): draw only while a part moves, the camera animates, the car drives or a
// blinker flashes, plus a short tail after any new state or touch.
const clock = new THREE.Clock();
let scheduled = false, activeUntil = 0, visible = !document.hidden;
function wake(ms = 400) {
  activeUntil = Math.max(activeUntil, performance.now() + ms);
  if (!scheduled && visible) { scheduled = true; clock.getDelta(); requestAnimationFrame(frame); }
}
document.addEventListener('visibilitychange', () => { visible = !document.hidden; if (visible) wake(); });
for (const ev of ['pointerdown', 'pointermove', 'wheel']) window.addEventListener(ev, () => wake(1200), { passive: true });
controls.addEventListener('change', () => wake());
let lastBlink = 0;
const tmpQ = new THREE.Quaternion();
function frame(now) {
  scheduled = false;
  if (!visible) return;
  let busy = userInteracting || !!camAnim;
  const dt = Math.min(clock.getDelta(), 0.05);
  if (now - lastBlink > 380) { blinkOn = !blinkOn; lastBlink = now; }
  for (const [id, b] of Object.entries(bound)) {
    if (b.current !== b.target) {
      busy = true;
      const step = dt * 1000 / b.durationMs;
      b.current = b.current < b.target ? Math.min(b.target, b.current + step) : Math.max(b.target, b.current - step);
      if (b.current === b.target) post({ type: 'reached', target: id, value: b.target });
    }
    const e = 0.5 - 0.5 * Math.cos(Math.PI * b.current);
    tmpQ.setFromAxisAngle(b.axis, b.openRad * e);
    b.node.quaternion.copy(b.base).multiply(tmpQ);
  }
  const speed = (state.speedKmh || 0) / 3.6;
  const L = state.lights || {};
  if (speed > 0.01 || L.hazard || L.left || L.right) busy = true;
  for (const w of wheels) w.rotateX(-speed * dt / 0.36);
  updateLamps();
  if (camAnim) {
    const t = Math.min(1, (now - camAnim.t0) / camAnim.dur), e = t * t * (3 - 2 * t);
    camera.position.lerpVectors(camAnim.fromPos, camAnim.toPos, e);
    controls.target.lerpVectors(camAnim.fromTgt, camAnim.toTgt, e);
    if (t >= 1) camAnim = null;
  }
  if (controls.update()) busy = true; // damping still settling
  hs.update();
  renderer.render(scene, camera);
  if (busy || now < activeUntil) { scheduled = true; requestAnimationFrame(frame); }
}
wake(1500);

window.addEventListener('resize', () => {
  camera.aspect = window.innerWidth / window.innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(window.innerWidth, window.innerHeight);
  wake();
});

window.vega = {
  loadModel: (spec) => { loadModel(spec); wake(); },
  apply: (s) => { applyState(s, false); wake(); },
  focus: (id) => { if (!userInteracting) goView(id || 'home'); wake(); },
  _debug: () => ({ bound: Object.fromEntries(Object.entries(bound).map(([k, b]) => [k, b.current])), lamps: Object.keys(lamps) }),
};
post({ type: 'ready' });
if (!window.VegaBridge) loadModel(window.__VEGA_TEST_MODEL__ || null);
