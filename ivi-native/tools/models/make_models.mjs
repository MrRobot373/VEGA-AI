// Generates the app's original 3D models as GLB: car.glb (EV sedan with animated frunk, trunk and charge port),
// seat.glb (front seat with slide / recline / headrest pivots) and cabin.glb (open-top interior for the climate view).
// Everything here is generated geometry; no third-party model or texture is used.
// Usage: node make_models.mjs <outDir>
import * as THREE from 'three';
import { GLTFExporter } from 'three/examples/jsm/exporters/GLTFExporter.js';
import { RoundedBoxGeometry } from 'three/examples/jsm/geometries/RoundedBoxGeometry.js';
import { mergeVertices } from 'three/examples/jsm/utils/BufferGeometryUtils.js';
import fs from 'node:fs';
import path from 'node:path';

// GLTFExporter reads Blobs with FileReader, which Node lacks.
globalThis.FileReader ??= class {
  readAsArrayBuffer(b) { b.arrayBuffer().then((r) => { this.result = r; this.onload?.({ target: this }); this.onloadend?.({ target: this }); }); }
  readAsDataURL(b) { b.arrayBuffer().then((r) => { this.result = 'data:' + (b.type || 'application/octet-stream') + ';base64,' + Buffer.from(r).toString('base64'); this.onload?.({ target: this }); this.onloadend?.({ target: this }); }); }
};

const OUT = process.argv[2] || 'out';
fs.mkdirSync(OUT, { recursive: true });

// ------------------------------------------------------------------ helpers
const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
const smooth = (t) => t * t * (3 - 2 * t);
/** Monotone piecewise-cubic (Catmull-Rom on sorted control points) through [x, y] pairs. */
function curve(points) {
  const P = [...points].sort((a, b) => a[0] - b[0]);
  return (x) => {
    if (x <= P[0][0]) return P[0][1];
    if (x >= P[P.length - 1][0]) return P[P.length - 1][1];
    let i = 0; while (P[i + 1][0] < x) i++;
    const p0 = P[Math.max(0, i - 1)], p1 = P[i], p2 = P[i + 1], p3 = P[Math.min(P.length - 1, i + 2)];
    const t = (x - p1[0]) / (p2[0] - p1[0]);
    const m1 = (p2[1] - p0[1]) / (p2[0] - p0[0]) * (p2[0] - p1[0]);
    const m2 = (p3[1] - p1[1]) / (p3[0] - p1[0]) * (p2[0] - p1[0]);
    const t2 = t * t, t3 = t2 * t;
    return (2 * t3 - 3 * t2 + 1) * p1[1] + (t3 - 2 * t2 + t) * m1 + (-2 * t3 + 3 * t2) * p2[1] + (t3 - t2) * m2;
  };
}
const spow = (v, e) => Math.sign(v) * Math.pow(Math.abs(v), e);
function mesh(geo, mat, name) { const m = new THREE.Mesh(geo, mat); if (name) m.name = name; return m; }
function group(name, ...kids) { const g = new THREE.Group(); g.name = name; kids.forEach((k) => g.add(k)); return g; }
const rbox = (w, h, d, r, mat, name) => mesh(new RoundedBoxGeometry(w, h, d, 3, Math.min(r, w / 2, h / 2, d / 2) * 0.999), mat, name);

/** Grid surface → BufferGeometry, keeping only the quads accepted by keep(iStation, jRing). */
function gridGeometry(pts, nI, nJ, closedJ, keep = () => true, offset = 0) {
  const pos = [], idx = [];
  for (let i = 0; i < nI; i++) for (let j = 0; j < nJ; j++) { const p = pts[i][j]; pos.push(p.x, p.y, p.z); }
  const id = (i, j) => i * nJ + (j % nJ);
  const jMax = closedJ ? nJ : nJ - 1;
  for (let i = 0; i < nI - 1; i++) for (let j = 0; j < jMax; j++) {
    if (!keep(i, j)) continue;
    const a = id(i, j), b = id(i + 1, j), c = id(i + 1, j + 1), d = id(i, j + 1);
    idx.push(a, d, b, b, d, c); // outward-facing
  }
  let g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
  g.setIndex(idx);
  g = mergeVertices(g);
  g.computeVertexNormals();
  if (offset) { // push along the normal (lids sit just proud of the body)
    const p = g.attributes.position, n = g.attributes.normal;
    for (let k = 0; k < p.count; k++) p.setXYZ(k, p.getX(k) + n.getX(k) * offset, p.getY(k) + n.getY(k) * offset, p.getZ(k) + n.getZ(k) * offset);
  }
  return g;
}

/** Drops vertices/triangles nobody uses and re-centres positions on a pivot (for animated parts). */
function recentre(g, pivot) {
  g = g.clone(); g.translate(-pivot.x, -pivot.y, -pivot.z); return g;
}

// ------------------------------------------------------------------ materials
const M = {
  paint: new THREE.MeshPhysicalMaterial({ name: 'paint', color: 0xe8eaed, metalness: 0.15, roughness: 0.32, clearcoat: 1, clearcoatRoughness: 0.06 }),
  glass: new THREE.MeshPhysicalMaterial({ name: 'glass', color: 0x0a0d11, metalness: 0.3, roughness: 0.04, clearcoat: 1, clearcoatRoughness: 0.02 }),
  trim: new THREE.MeshStandardMaterial({ name: 'trim', color: 0x111214, metalness: 0.1, roughness: 0.45 }),
  cavity: new THREE.MeshStandardMaterial({ name: 'cavity', color: 0x16181b, metalness: 0, roughness: 0.9, side: THREE.DoubleSide }),
  tire: new THREE.MeshStandardMaterial({ name: 'tire', color: 0x161616, metalness: 0, roughness: 0.92 }),
  rim: new THREE.MeshStandardMaterial({ name: 'rim', color: 0x9da2a8, metalness: 0.9, roughness: 0.28 }),
  rimDark: new THREE.MeshStandardMaterial({ name: 'rimDark', color: 0x24272b, metalness: 0.6, roughness: 0.4 }),
  brake: new THREE.MeshStandardMaterial({ name: 'brake', color: 0x6e7176, metalness: 0.85, roughness: 0.5 }),
  caliper: new THREE.MeshStandardMaterial({ name: 'caliper', color: 0x2b2e33, metalness: 0.3, roughness: 0.45 }),
  headlamp: new THREE.MeshStandardMaterial({ name: 'headlamp', color: 0xffffff, emissive: 0xf2f6ff, emissiveIntensity: 2.2, roughness: 0.2 }),
  taillamp: new THREE.MeshStandardMaterial({ name: 'taillamp', color: 0x6a0408, emissive: 0xff1a22, emissiveIntensity: 1.6, roughness: 0.25 }),
  portLed: new THREE.MeshStandardMaterial({ name: 'portLed', color: 0x0d3d22, emissive: 0x2bd46a, emissiveIntensity: 2.0, roughness: 0.3 }),
  shadow: new THREE.MeshBasicMaterial({ name: 'shadow', color: 0x000000, transparent: true, vertexColors: true, depthWrite: false }),
};

// ------------------------------------------------------------------ car
function buildCar() {
  const L = 4.70, HALF = L / 2, W = 1.86;
  // plan view: rounded nose and tail
  const halfWidth = (x) => {
    const a = 1.45, b = -1.65;
    let f = 1;
    if (x > a) f = Math.pow(1 - Math.pow((x - a) / (HALF - a), 2.3), 1 / 2.3);
    if (x < b) f = Math.pow(1 - Math.pow((b - x) / (HALF + b), 2.6), 1 / 2.6);
    return (W / 2) * Math.max(f, 0.04);
  };
  const bottom = curve([[-HALF, 0.42], [-2.15, 0.26], [-1.9, 0.19], [1.85, 0.19], [2.15, 0.27], [HALF, 0.44]]);
  // top of the lower body: nose -> hood -> belt line -> rear deck
  const top = curve([[-HALF, 0.86], [-2.28, 0.97], [-2.05, 1.005], [-1.92, 1.0], [-1.2, 0.975], [0.0, 0.955], [0.9, 0.925],
    [1.3, 0.86], [1.75, 0.79], [2.1, 0.71], [2.28, 0.6], [HALF, 0.5]]);
  // greenhouse (glass): windshield base 0.92 -> roof -> fastback -> deck at -1.92
  const roof = curve([[0.92, 0.0], [0.62, 0.2], [0.3, 0.37], [0.0, 0.445], [-0.5, 0.46], [-0.95, 0.43], [-1.4, 0.3], [-1.72, 0.15], [-1.92, 0.0]]);

  const NI = 181, NJ = 120;
  const xs = Array.from({ length: NI }, (_, i) => { const t = i / (NI - 1); return HALF - L * (0.5 - 0.5 * Math.cos(Math.PI * t)); });
  const N_EXP = 2 / 3.4, Y_EXP = 2 / 3.0;
  const point = (x, th) => {
    const yb = bottom(x), yt = top(x), yc = (yb + yt) / 2, hh = (yt - yb) / 2, hw = halfWidth(x);
    const s = Math.sin(th), c = Math.cos(th);
    const yrel = spow(s, Y_EXP);
    const z = hw * spow(c, N_EXP) * (1 - 0.07 * Math.max(0, yrel)); // slight tumblehome on the upper body
    return new THREE.Vector3(x, yc + hh * yrel, z);
  };
  const thetas = Array.from({ length: NJ }, (_, j) => (j / NJ) * Math.PI * 2);
  const grid = xs.map((x) => thetas.map((th) => point(x, th)));

  // regions: lids on the top surface, wheel arches on the sides
  const WHEELS = [[1.43, 0.80, 'fl'], [1.43, -0.80, 'fr'], [-1.45, 0.80, 'rl'], [-1.45, -0.80, 'rr']]; // [x, z, id]; +z = left
  const R_TIRE = 0.345, ARCH = 0.405;
  const FRUNK = [0.93, 2.14], TRUNK = [-2.27, -1.93], LID_TOP = 0.86; // x ranges; |z| < LID_TOP * halfWidth
  const quadCentre = (i, j) => {
    const a = grid[i][j], b = grid[i + 1][(j + 1) % NJ];
    return new THREE.Vector3((a.x + b.x) / 2, (a.y + b.y) / 2, (a.z + b.z) / 2);
  };
  const onTop = (i, j) => { const th = thetas[j] + Math.PI / NJ; return Math.sin(th) > 0.82; }; // upper surface only
  const inLid = (i, j, [x0, x1]) => {
    const c = quadCentre(i, j);
    return c.x > x0 && c.x < x1 && onTop(i, j) && Math.abs(c.z) < LID_TOP * halfWidth(c.x);
  };
  const insideArch = (p) => WHEELS.some(([wx, wz]) => Math.sign(p.z) === Math.sign(wz) && Math.abs(p.z) > 0.5 && Math.hypot(p.x - wx, p.y - R_TIRE) < ARCH);
  // drop a quad only when all four corners are inside the arch; the others get their inside corners moved onto the circle
  const inArch = (i, j) => [grid[i][j], grid[i + 1][j], grid[i + 1][(j + 1) % NJ], grid[i][(j + 1) % NJ]].every(insideArch);
  const car = new THREE.Group(); car.name = 'car';

  // Clean wheel arches: quads inside an arch are dropped below; here the vertices left inside are moved onto the
  // arch circle (radially above the axle, sideways below it) so the opening has a smooth edge, not grid steps.
  const bodyGrid = grid.map((row) => row.map((p) => {
    for (const [wx, wz] of WHEELS) {
      if (Math.sign(p.z) !== Math.sign(wz) || Math.abs(p.z) < 0.5) continue;
      const dx = p.x - wx, dy = p.y - R_TIRE, d = Math.hypot(dx, dy);
      if (d >= ARCH) continue;
      if (dy > 0) return new THREE.Vector3(wx + dx / d * ARCH, R_TIRE + dy / d * ARCH, p.z);
      return new THREE.Vector3(wx + Math.sign(dx || 1) * Math.sqrt(ARCH * ARCH - dy * dy), p.y, p.z);
    }
    return p;
  }));

  const body = gridGeometry(bodyGrid, NI, NJ, true, (i, j) => !inLid(i, j, FRUNK) && !inLid(i, j, TRUNK) && !inArch(i, j));
  car.add(mesh(body, M.paint, 'body'));

  // lids: same surface patch, slightly proud; cavities beneath
  const lid = (range, name, pivotX, sign) => {
    const g = gridGeometry(grid, NI, NJ, true, (i, j) => inLid(i, j, range), 0.004);
    const pivot = new THREE.Vector3(pivotX, top(pivotX), 0);
    const cav = gridGeometry(grid, NI, NJ, true, (i, j) => inLid(i, j, range), -0.06);
    car.add(mesh(cav, M.cavity, name + '_cavity'));
    const p = group(name + '_pivot', mesh(recentre(g, pivot), M.paint, name));
    p.position.copy(pivot);
    p.userData.sign = sign;
    car.add(p);
  };
  lid(FRUNK, 'frunk', FRUNK[0], +1);
  lid(TRUNK, 'trunk', TRUNK[1], -1);

  // wheel wells (dark tubs) and arch trims
  for (const [wx, wz] of WHEELS) {
    const s = Math.sign(wz);
    // wheel well: half-cylinder over the top of the wheel, open below, seen from outside through the arch
    const tub = new THREE.CylinderGeometry(ARCH, ARCH, 0.36, 48, 1, true, -Math.PI / 2, Math.PI);
    tub.rotateX(Math.PI / 2);
    const tubMesh = mesh(tub, M.cavity, 'well');
    tubMesh.position.set(wx, R_TIRE, wz - s * 0.04);
    car.add(tubMesh);
    const low = Math.asin((0.2 - R_TIRE) / ARCH); // the opening runs down to the bottom of the body
    const trim = new THREE.RingGeometry(ARCH - 0.012, ARCH + 0.03, 64, 1, low, Math.PI - 2 * low);
    const zs = halfWidth(wx) * 0.985;
    const trimMesh = mesh(trim, M.trim, 'arch_trim');
    trimMesh.position.set(wx, R_TIRE, s * zs);
    if (s < 0) trimMesh.rotation.y = Math.PI;
    car.add(trimMesh);
  }

  // greenhouse (one tinted canopy: windshield, side glass, glass roof, rear glass)
  const GI = 140, GJ = 80;
  const gxs = Array.from({ length: GI }, (_, i) => 0.92 - (0.92 + 1.92) * i / (GI - 1));
  const ggrid = gxs.map((x) => {
    const base = top(x) + 0.001, h = roof(x), taper = 1 - 0.1 * Math.pow(Math.abs((x + 0.5) / 1.42), 2.5), hw = halfWidth(x) * 0.93 * taper;
    return Array.from({ length: GJ }, (_, j) => {
      const th = (j / (GJ - 1)) * Math.PI; // right belt -> roof -> left belt
      const s = Math.sin(th), c = Math.cos(th);
      const yrel = spow(s, 2 / 4.2);
      const narrow = 1 - 0.26 * yrel;      // the canopy leans in towards the roof
      return new THREE.Vector3(x, base + h * yrel, hw * spow(c, 2 / 4.2) * narrow);
    });
  });
  car.add(mesh(gridGeometry(ggrid, GI, GJ, false), M.glass, 'glass'));
  // black belt trim along the bottom of the glass
  for (const s of [1, -1]) {
    const pts = gxs.filter((_, i) => i % 4 === 0).map((x) => new THREE.Vector3(x, top(x) + 0.012, s * halfWidth(x) * 0.94));
    car.add(mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts), 120, 0.012, 6, false), M.trim, 'belt_trim'));
  }

  // lights: front strips hugging the nose, full-width rear bar
  const surf = (x, y, s, out = 0.006) => { // point on the body side at (x, y) for side s, nudged outward
    const hw = halfWidth(x), yb = bottom(x), yt = top(x), yc = (yb + yt) / 2, hh = (yt - yb) / 2;
    const yrel = clamp((y - yc) / hh, -0.999, 0.999);
    const sinT = spow(yrel, 1 / Y_EXP), cosT = Math.sqrt(Math.max(0, 1 - sinT * sinT));
    const z = hw * spow(cosT, N_EXP) * (1 - 0.07 * Math.max(0, yrel));
    return new THREE.Vector3(x, y, s * (z + out));
  };
  for (const s of [1, -1]) {
    const pts = []; for (let k = 0; k <= 16; k++) { const t = k / 16, x = 1.98 + 0.27 * t; pts.push(surf(x, top(x) - 0.05 - 0.02 * t, s)); }
    car.add(mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts), 48, 0.016, 8, false), M.headlamp, 'headlamp'));
  }
  {
    const pts = []; for (let k = 0; k <= 40; k++) { const t = k / 40, s = 1 - 2 * t; const x = -2.235 - 0.07 * (1 - Math.abs(s) ** 2);
      pts.push(surf(x, 0.915, Math.sign(s) || 1, 0.008).setZ(s * halfWidth(x) * 0.97)); }
    car.add(mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts), 120, 0.014, 8, false), M.taillamp, 'taillamp'));
  }

  // mirrors, door handles, door seams
  for (const s of [1, -1]) {
    const hw = halfWidth(0.72);
    const arm = rbox(0.06, 0.03, 0.1, 0.012, M.trim); arm.position.set(0.72, 1.0, s * (hw + 0.03)); car.add(arm);
    const cap = rbox(0.17, 0.09, 0.16, 0.04, M.paint, 'mirror'); cap.position.set(0.70, 1.03, s * (hw + 0.12)); car.add(cap);
    for (const x of [0.28, -0.82]) { const h = rbox(0.17, 0.022, 0.012, 0.006, M.trim, 'handle'); h.position.copy(surf(x, 0.82, s, 0.004)); car.add(h); }
    for (const x of [0.86, -0.32, -1.36]) {
      const pts = [0.36, 0.5, 0.64, 0.78, 0.9].map((y) => surf(x, y, s, 0.002));
      car.add(mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts), 16, 0.0035, 4, false), M.trim, 'seam'));
    }
  }

  // charge port flap (rear left quarter), hinged at its front edge, LED ring behind it
  {
    const x0 = -1.72, x1 = -1.84, y0 = 0.77, y1 = 0.85, s = 1;
    const a = surf(x0, y0, s, 0.005), b = surf(x1, y1, s, 0.005);
    const w = Math.abs(x1 - x0), h = y1 - y0;
    const flap = rbox(w, h, 0.008, 0.012, M.paint, 'chargeport');
    const pivot = new THREE.Vector3(x0, (y0 + y1) / 2, (a.z + b.z) / 2);
    flap.position.set(-w / 2, 0, 0);
    const p = group('chargeport_pivot', flap); p.position.copy(pivot); p.userData.sign = 1;
    car.add(p);
    const sock = rbox(w * 0.9, h * 0.9, 0.02, 0.01, M.cavity, 'port_socket'); sock.position.set(x0 - w / 2, (y0 + y1) / 2, pivot.z - 0.012); car.add(sock);
    const led = new THREE.Mesh(new THREE.TorusGeometry(0.022, 0.004, 8, 32), M.portLed); led.name = 'port_led';
    led.position.set(x0 - w / 2, (y0 + y1) / 2, pivot.z - 0.001); car.add(led);
  }

  // wheels
  const tireProfile = [];
  { const r0 = 0.245, r1 = R_TIRE, w = 0.235, rr = 0.045, n = 10;
    tireProfile.push(new THREE.Vector2(r0, -w / 2 + 0.01));
    for (let k = 0; k <= n; k++) { const a = -Math.PI / 2 + (k / n) * Math.PI / 2; tireProfile.push(new THREE.Vector2(r1 - rr + rr * Math.cos(a), -w / 2 + rr + rr * Math.sin(a))); }
    for (let k = 0; k <= n; k++) { const a = (k / n) * Math.PI / 2; tireProfile.push(new THREE.Vector2(r1 - rr + rr * Math.cos(a), w / 2 - rr + rr * Math.sin(a))); }
    tireProfile.push(new THREE.Vector2(r0, w / 2 - 0.01)); }
  const tireGeo = new THREE.LatheGeometry(tireProfile, 64); tireGeo.rotateX(Math.PI / 2);
  for (const [wx, wz, id] of WHEELS) {
    const s = Math.sign(wz);
    const w = group('wheel_' + id);
    w.position.set(wx, R_TIRE, wz);
    w.add(mesh(tireGeo, M.tire, 'tire'));
    const face = s * 0.105;
    const dish = new THREE.CylinderGeometry(0.245, 0.245, 0.02, 64); dish.rotateX(Math.PI / 2);
    const d = mesh(dish, M.rimDark, 'rim_dish'); d.position.z = face - s * 0.02; w.add(d);
    const lip = new THREE.TorusGeometry(0.238, 0.012, 8, 64); const lm = mesh(lip, M.rim, 'rim_lip'); lm.position.z = face; w.add(lm);
    for (let k = 0; k < 5; k++) {
      const sp = rbox(0.205, 0.05, 0.022, 0.01, M.rim, 'spoke');
      const a = (k / 5) * Math.PI * 2;
      sp.position.set(Math.cos(a) * 0.12, Math.sin(a) * 0.12, face); sp.rotation.z = a; w.add(sp);
    }
    const hub = new THREE.CylinderGeometry(0.055, 0.06, 0.03, 32); hub.rotateX(Math.PI / 2);
    const hm = mesh(hub, M.rim, 'hub'); hm.position.z = face + s * 0.006; w.add(hm);
    const disc = new THREE.CylinderGeometry(0.17, 0.17, 0.025, 48); disc.rotateX(Math.PI / 2);
    const dm = mesh(disc, M.brake, 'brake'); dm.position.z = face - s * 0.06; w.add(dm);
    const cal = rbox(0.09, 0.14, 0.05, 0.02, M.caliper, 'caliper'); cal.position.set(wx - 0.13 * Math.sign(wx), R_TIRE + 0.06, wz + face - s * 0.045); car.add(cal); // stays put while the wheel spins
    car.add(w);
  }

  // underbody and contact shadow
  const under = new THREE.PlaneGeometry(4.2, 1.6); under.rotateX(Math.PI / 2);
  const um = mesh(under, M.trim, 'underbody'); um.position.y = 0.2; car.add(um);
  car.add(contactShadow(5.6, 2.9, 'shadow'));
  // anchors the app projects to place its Open/Close buttons next to the parts (empty nodes)
  for (const [n, x, y, z] of [['a_frunk', 2.75, 0.85, 0], ['a_trunk', -2.55, 1.45, 0], ['a_port', -1.78, 0.81, 0.92]]) {
    const a = new THREE.Object3D(); a.name = n; a.position.set(x, y, z); car.add(a);
  }
  return car;
}

function contactShadow(w, d, name) {
  const g = new THREE.PlaneGeometry(w, d, 48, 24); g.rotateX(-Math.PI / 2);
  const p = g.attributes.position, col = [];
  for (let k = 0; k < p.count; k++) {
    const u = p.getX(k) / (w / 2), v = p.getZ(k) / (d / 2);
    const r = Math.sqrt(u * u * 0.85 + v * v);
    const a = 0.62 * Math.pow(1 - smooth(clamp((r - 0.35) / 0.65, 0, 1)), 1.6);
    col.push(0, 0, 0, a);
  }
  g.setAttribute('color', new THREE.Float32BufferAttribute(col, 4));
  const m = mesh(g, M.shadow, name); m.position.y = 0.003; return m;
}

// ------------------------------------------------------------------ seat
const leather = new THREE.MeshPhysicalMaterial({ name: 'leather', color: 0x2c2e33, roughness: 0.6, sheen: 0.5, sheenRoughness: 0.5, sheenColor: new THREE.Color(0x60646b), clearcoat: 0.12, clearcoatRoughness: 0.6 });
const bolster = new THREE.MeshPhysicalMaterial({ name: 'bolster', color: 0x3a3d43, roughness: 0.55, sheen: 0.4, clearcoat: 0.2, clearcoatRoughness: 0.5 });
const metal = new THREE.MeshStandardMaterial({ name: 'metal', color: 0x8a8f96, metalness: 0.9, roughness: 0.35 });
const plastic = new THREE.MeshStandardMaterial({ name: 'plastic', color: 0x15171a, roughness: 0.8 });

/** Front seat. Forward is -z. Pivots: seat_slide (z), seat_back (rotation x), seat_head (y). */
function buildSeat(prefix = 'seat') {
  const root = group(prefix);
  for (const x of [-0.17, 0.17]) { const r = new THREE.Mesh(new THREE.BoxGeometry(0.03, 0.025, 0.62), metal); r.position.set(x, 0.0125, 0); root.add(r); }
  const slide = group(prefix + '_slide'); root.add(slide);
  const heatMat = leather.clone(); heatMat.name = prefix + '_heat'; // own material so the app can make only these channels glow
  const base = rbox(0.42, 0.12, 0.44, 0.03, plastic); base.position.set(0, 0.1, 0); slide.add(base);
  const cushion = group(prefix + '_cushion'); cushion.position.set(0, 0.2, 0.2); slide.add(cushion);
  for (let k = 0; k < 4; k++) { // quilted channels
    const ch = rbox(0.085, 0.085, 0.48, 0.035, heatMat, prefix + '_heat'); ch.position.set(-0.135 + k * 0.09, 0.0, -0.24); cushion.add(ch);
  }
  for (const s of [-1, 1]) { const b = rbox(0.075, 0.13, 0.5, 0.035, bolster); b.position.set(s * 0.235, 0.02, -0.24); b.rotation.z = -s * 0.08; cushion.add(b); }
  const back = group(prefix + '_back'); back.position.set(0, 0.24, 0.2); back.rotation.x = 0.28; slide.add(back);
  for (let k = 0; k < 4; k++) {
    const ch = rbox(0.085, 0.6, 0.09, 0.035, heatMat, prefix + '_heat'); ch.position.set(-0.135 + k * 0.09, 0.33, 0.02); back.add(ch);
  }
  const shell = rbox(0.5, 0.7, 0.07, 0.035, plastic); shell.position.set(0, 0.34, 0.09); back.add(shell);
  for (const s of [-1, 1]) { const b = rbox(0.085, 0.6, 0.16, 0.04, bolster); b.position.set(s * 0.245, 0.31, 0.0); b.rotation.y = s * 0.18; back.add(b); }
  const head = group(prefix + '_head'); head.position.set(0, 0.68, 0.04); back.add(head);
  for (const x of [-0.07, 0.07]) { const p = new THREE.Mesh(new THREE.CylinderGeometry(0.008, 0.008, 0.14, 12), metal); p.position.set(x, 0.04, 0); head.add(p); }
  const hp = rbox(0.27, 0.15, 0.1, 0.045, leather); hp.position.set(0, 0.13, -0.01); head.add(hp);
  return root;
}

// ------------------------------------------------------------------ cabin (climate view)
function buildCabin() {
  const cab = group('cabin');
  const floorMat = new THREE.MeshStandardMaterial({ name: 'floor', color: 0x1a1c20, roughness: 0.95 });
  const trimMat = new THREE.MeshStandardMaterial({ name: 'cabinTrim', color: 0x24272c, roughness: 0.7 });
  const screenMat = new THREE.MeshStandardMaterial({ name: 'screen', color: 0x0a0c10, emissive: 0x16304f, emissiveIntensity: 0.8, roughness: 0.3 });
  const floor = rbox(1.6, 0.06, 2.6, 0.08, floorMat, 'floor'); floor.position.set(0, -0.03, 0.15); cab.add(floor);
  for (const s of [-1, 1]) { const w = rbox(0.06, 0.42, 2.5, 0.03, trimMat, 'door_card'); w.position.set(s * 0.8, 0.2, 0.15); cab.add(w); }
  const dash = rbox(1.6, 0.28, 0.34, 0.08, trimMat, 'dash'); dash.position.set(0, 0.58, -1.08); cab.add(dash);
  const ventStrip = rbox(1.44, 0.022, 0.02, 0.008, plastic, 'vent_strip'); ventStrip.position.set(0, 0.68, -0.905); cab.add(ventStrip);
  const screen = rbox(0.42, 0.26, 0.02, 0.02, screenMat, 'screen'); screen.position.set(0, 0.86, -0.92); screen.rotation.x = -0.12; cab.add(screen);
  const console_ = rbox(0.24, 0.2, 1.0, 0.05, trimMat, 'console'); console_.position.set(0, 0.12, -0.35); cab.add(console_);
  const wheel = new THREE.Mesh(new THREE.TorusGeometry(0.17, 0.018, 12, 48), plastic); wheel.name = 'steering';
  const wheelPivot = group('steering_pivot', wheel); wheelPivot.position.set(0.37, 0.72, -0.78); wheelPivot.rotation.x = -0.35; cab.add(wheelPivot); // right-hand drive (India)
  const seats = [['seat_fl', -0.37, -0.35], ['seat_fr', 0.37, -0.35]];
  for (const [n, x, z] of seats) { const s = buildSeat(n); s.position.set(x, 0, z); s.scale.setScalar(0.92); cab.add(s); }
  const bench = rbox(1.3, 0.14, 0.5, 0.05, leather, 'rear_bench'); bench.position.set(0, 0.2, 0.75); cab.add(bench);
  const benchBack = rbox(1.3, 0.55, 0.12, 0.05, leather, 'rear_back'); benchBack.position.set(0, 0.5, 1.02); benchBack.rotation.x = 0.2; cab.add(benchBack);
  // anchors for the airflow overlay (empty nodes the app reads)
  for (const [n, x, y, z] of [['vent_l', -0.55, 0.68, -0.9], ['vent_cl', -0.12, 0.68, -0.9], ['vent_cr', 0.12, 0.68, -0.9], ['vent_r', 0.55, 0.68, -0.9],
    ['face_fl', -0.37, 0.95, -0.15], ['face_fr', 0.37, 0.95, -0.15], ['feet_fl', -0.37, 0.15, -0.75], ['feet_fr', 0.37, 0.15, -0.75], ['windshield', 0, 1.05, -1.1]]) {
    const a = new THREE.Object3D(); a.name = n; a.position.set(x, y, z); cab.add(a);
  }
  cab.add(contactShadow(2.4, 3.2, 'cabin_shadow'));
  return cab;
}

// ------------------------------------------------------------------ export
async function save(obj, file) {
  const scene = new THREE.Scene(); scene.add(obj);
  // no textures are used, so texture coordinates are dead weight
  obj.traverse((o) => { if (o.geometry && o.geometry.attributes.uv) { o.geometry = o.geometry.clone(); o.geometry.deleteAttribute('uv'); } });
  const glb = await new GLTFExporter().parseAsync(scene, { binary: true });
  fs.writeFileSync(path.join(OUT, file), Buffer.from(glb));
  console.log(file, (glb.byteLength / 1024).toFixed(0) + ' KB');
}
await save(buildCar(), 'car.glb');
await save(buildSeat('seat'), 'seat.glb');
await save(buildCabin(), 'cabin.glb');
