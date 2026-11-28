// Shared pieces for VEGA's bundled 3D scenes (vehicle, seat, cabin climate). Local only, no network.
import * as THREE from './lib/three.module.min.js';
import { RoundedBoxGeometry } from './lib/addons/geometries/RoundedBoxGeometry.js';
import { RoomEnvironment } from './lib/addons/environments/RoomEnvironment.js';

export const PROTOCOL = 1;
export function post(msg) {
  msg.v = PROTOCOL;
  try { window.VegaBridge && window.VegaBridge.post(JSON.stringify(msg)); } catch (e) { /* no bridge in browser tests */ }
}

export function createStage({ fov = 32, exposure = 1.0 } = {}) {
  const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
  renderer.setSize(window.innerWidth, window.innerHeight);
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = exposure;
  renderer.setClearColor(0x000000, 0);
  document.body.appendChild(renderer.domElement);
  const scene = new THREE.Scene();
  const pmrem = new THREE.PMREMGenerator(renderer);
  scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
  const camera = new THREE.PerspectiveCamera(fov, window.innerWidth / window.innerHeight, 0.05, 100);
  window.addEventListener('resize', () => {
    camera.aspect = window.innerWidth / window.innerHeight; camera.updateProjectionMatrix();
    renderer.setSize(window.innerWidth, window.innerHeight);
  });
  // Render on demand. A WebView whose canvas redraws every vsync makes the host app redraw the whole cockpit 60×/s
  // (battery, heat, jank on head units), so a scene draws only while something moves: a frame callback returning
  // true (live particles, easing), or a wake() after new state, input or resize.
  const frames = [];
  const clock = new THREE.Clock();
  let visible = !document.hidden, scheduled = false, activeUntil = 0;
  function wake(ms = 400) {
    activeUntil = Math.max(activeUntil, performance.now() + ms);
    if (!scheduled && visible) { scheduled = true; clock.getDelta(); requestAnimationFrame(loop); }
  }
  function loop(now) {
    scheduled = false;
    if (!visible) return;
    const dt = Math.min(clock.getDelta(), 0.05);
    let busy = false;
    for (const f of frames) busy = f(dt, now) === true || busy;
    renderer.render(scene, camera);
    if (busy || now < activeUntil) { scheduled = true; requestAnimationFrame(loop); }
  }
  document.addEventListener('visibilitychange', () => { visible = !document.hidden; if (visible) wake(); });
  for (const ev of ['pointerdown', 'pointermove', 'wheel']) window.addEventListener(ev, () => wake(1200), { passive: true });
  window.addEventListener('resize', () => wake());
  wake(1500);
  return { THREE, renderer, scene, camera, wake, onFrame: (f) => { frames.push(f); wake(); } };
}

/** Soft contact shadow as a static texture (no shadow maps: cheap on IVI GPUs). */
export function contactShadow(w, d, strength = 0.55) {
  const c = document.createElement('canvas'); c.width = c.height = 256;
  const g = c.getContext('2d');
  const grd = g.createRadialGradient(128, 128, 8, 128, 128, 128);
  grd.addColorStop(0, `rgba(0,0,0,${strength})`); grd.addColorStop(0.6, `rgba(0,0,0,${strength * 0.4})`); grd.addColorStop(1, 'rgba(0,0,0,0)');
  g.fillStyle = grd; g.fillRect(0, 0, 256, 256);
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace;
  const m = new THREE.Mesh(new THREE.PlaneGeometry(w, d), new THREE.MeshBasicMaterial({ map: t, transparent: true, depthWrite: false }));
  m.rotation.x = -Math.PI / 2; m.position.y = 0.001;
  return m;
}

/** Quilted upholstery: vertical channels plus perforations, used as colour and bump map. */
function upholsteryTexture(perforated) {
  const c = document.createElement('canvas'); c.width = 256; c.height = 256;
  const g = c.getContext('2d');
  g.fillStyle = '#808080'; g.fillRect(0, 0, 256, 256);
  const channels = 5;
  for (let i = 0; i < channels; i++) {
    const x0 = (i / channels) * 256, w = 256 / channels;
    const grd = g.createLinearGradient(x0, 0, x0 + w, 0);
    grd.addColorStop(0, '#5a5a5a'); grd.addColorStop(0.18, '#9a9a9a'); grd.addColorStop(0.5, '#a8a8a8'); grd.addColorStop(0.82, '#9a9a9a'); grd.addColorStop(1, '#5a5a5a');
    g.fillStyle = grd; g.fillRect(x0, 0, w, 256);
  }
  if (perforated) {
    g.fillStyle = 'rgba(40,40,40,0.9)';
    for (let y = 6; y < 256; y += 10) for (let x = 6; x < 256; x += 10) { if ((x % 51) > 8 && (x % 51) < 43) { g.beginPath(); g.arc(x + ((y / 10) % 2) * 5, y, 1.4, 0, Math.PI * 2); g.fill(); } }
  }
  const t = new THREE.CanvasTexture(c);
  t.wrapS = t.wrapT = THREE.RepeatWrapping;
  return t;
}

/**
 * Original parametric seat: cushion, bolsters, backrest with lumbar pad, headrest on posts, rails.
 * Returned handles let scenes drive slide / height / tilt / recline / lumbar / headrest smoothly.
 */
export function buildSeat({ color = 0x2a2c30, accent = 0x3a3d42, scale = 1, perforated = true, rails = true } = {}) {
  const bump = upholsteryTexture(perforated);
  const leather = new THREE.MeshPhysicalMaterial({ color, roughness: 0.62, metalness: 0, sheen: 0.6, sheenRoughness: 0.5, sheenColor: new THREE.Color(0x6b6f76),
    bumpMap: bump, bumpScale: 1.6, clearcoat: 0.15, clearcoatRoughness: 0.6 });
  const bolsterMat = new THREE.MeshPhysicalMaterial({ color: accent, roughness: 0.55, sheen: 0.4, clearcoat: 0.2, clearcoatRoughness: 0.5 });
  const metal = new THREE.MeshStandardMaterial({ color: 0x8a8f96, metalness: 0.9, roughness: 0.35 });
  const dark = new THREE.MeshStandardMaterial({ color: 0x15171a, roughness: 0.8 });
  const rb = (w, h, d, r, m) => new THREE.Mesh(new RoundedBoxGeometry(w, h, d, 4, r), m);

  const root = new THREE.Group(); root.scale.setScalar(scale);
  if (rails) {
    for (const x of [-0.17, 0.17]) { const r = new THREE.Mesh(new THREE.BoxGeometry(0.03, 0.025, 0.62), metal); r.position.set(x, 0.0125, 0); root.add(r); }
  }
  const slide = new THREE.Group(); root.add(slide);
  const lift = new THREE.Group(); slide.add(lift);
  const base = rb(0.42, 0.12, 0.44, 0.03, dark); base.position.set(0, 0.1, 0); lift.add(base);
  // cushion (tilts around its rear edge)
  const tilt = new THREE.Group(); tilt.position.set(0, 0.2, 0.2); lift.add(tilt);
  const cushion = rb(0.42, 0.09, 0.5, 0.035, leather); cushion.position.set(0, 0.0, -0.24); tilt.add(cushion);
  for (const s of [-1, 1]) { const b = rb(0.075, 0.13, 0.5, 0.035, bolsterMat); b.position.set(s * 0.235, 0.02, -0.24); b.rotation.z = -s * 0.08; tilt.add(b); }
  // backrest pivots at the rear of the cushion
  const back = new THREE.Group(); back.position.set(0, 0.24, 0.2); lift.add(back);
  const backPad = rb(0.42, 0.66, 0.1, 0.04, leather); backPad.position.set(0, 0.33, 0.02); back.add(backPad);
  const shell = rb(0.5, 0.7, 0.07, 0.035, dark); shell.position.set(0, 0.34, 0.09); back.add(shell);
  for (const s of [-1, 1]) { const b = rb(0.085, 0.6, 0.16, 0.04, bolsterMat); b.position.set(s * 0.245, 0.31, 0.0); b.rotation.y = s * 0.18; back.add(b); }
  const lumbar = rb(0.3, 0.14, 0.05, 0.025, leather); lumbar.position.set(0, 0.14, -0.03); back.add(lumbar);
  // headrest
  const head = new THREE.Group(); head.position.set(0, 0.68, 0.04); back.add(head);
  for (const x of [-0.07, 0.07]) { const p = new THREE.Mesh(new THREE.CylinderGeometry(0.008, 0.008, 0.14, 12), metal); p.position.set(x, 0.04, 0); head.add(p); }
  const headPad = rb(0.27, 0.15, 0.1, 0.045, leather); headPad.position.set(0, 0.13, -0.01); head.add(headPad);

  const surfaces = [cushion, backPad, lumbar];
  const cur = { slide: 50, height: 40, recline: 30, tilt: 50, lumbar: 30, headrest: 50 };
  function apply(t, k = 1) {
    for (const key of Object.keys(cur)) if (t[key] !== undefined) cur[key] += (t[key] - cur[key]) * k;
    slide.position.z = 0.13 - (cur.slide / 100) * 0.26;            // forward = -z
    lift.position.y = (cur.height / 100) * 0.07;
    tilt.rotation.x = ((cur.tilt - 50) / 50) * 0.08;
    back.rotation.x = 0.1 + (cur.recline / 100) * 0.55;            // ~6° .. 37° from vertical
    lumbar.position.z = -0.03 - (cur.lumbar / 100) * 0.035;
    head.position.y = 0.68 + (cur.headrest / 100) * 0.09;
  }
  apply(cur, 1);
  return { root, apply, surfaces, leather, cushion, backPad, cur };
}

/** HTML hotspot labels that follow 3D anchor points. */
export function hotspots(camera, onClick) {
  const layer = document.createElement('div');
  layer.style.cssText = 'position:absolute;inset:0;pointer-events:none;';
  document.body.appendChild(layer);
  const items = new Map();
  const v = new THREE.Vector3();
  function set(list) {
    const seen = new Set();
    for (const h of list) {
      seen.add(h.id);
      let el = items.get(h.id);
      if (!el) {
        el = document.createElement('button');
        el.className = 'hotspot';
        el.addEventListener('click', (e) => { e.stopPropagation(); onClick(h.id); });
        layer.appendChild(el); items.set(h.id, el);
      }
      el.innerHTML = h.html;
      el.dataset.active = h.active ? '1' : '0';
      el._anchor = h.at;
    }
    for (const [id, el] of items) if (!seen.has(id)) { el.remove(); items.delete(id); }
  }
  function update() {
    const w = window.innerWidth, hgt = window.innerHeight;
    for (const el of items.values()) {
      if (!el._anchor) continue;
      v.copy(el._anchor).project(camera);
      const behind = v.z > 1;
      el.style.display = behind ? 'none' : 'block';
      el.style.transform = `translate(${(v.x * 0.5 + 0.5) * w}px, ${(-v.y * 0.5 + 0.5) * hgt}px) translate(-50%, -50%)`;
    }
  }
  return { set, update };
}

export const HOTSPOT_CSS = `
.hotspot{position:absolute;left:0;top:0;pointer-events:auto;border:0;background:transparent;color:var(--fg,#e9eaec);
  font:500 13px/1.25 Inter,system-ui,sans-serif;text-align:center;padding:8px 10px;border-radius:12px;cursor:pointer;
  text-shadow:var(--shadow,0 1px 6px rgba(0,0,0,.5));transition:color .2s, background .2s;-webkit-tap-highlight-color:transparent}
.hotspot:active{background:rgba(127,127,127,.18)}
.hotspot[data-active="1"]{color:var(--accent,#5aa9e6)}
.hotspot small{display:block;font-weight:400;opacity:.75;font-size:11px}
`;
