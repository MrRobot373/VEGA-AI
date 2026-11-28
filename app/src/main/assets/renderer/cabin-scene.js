// Climate view: an open-top cabin with live airflow from the vents. Particle colour follows the
// difference between set point and cabin temperature, density follows fan speed, paths follow the
// airflow mode. Seat heat/vent glow per seat; tap a seat to cycle its heater; drag to aim the air.
import { createStage, buildSeat, contactShadow, hotspots, HOTSPOT_CSS, post } from './scene-common.js';
import { RoundedBoxGeometry } from './lib/addons/geometries/RoundedBoxGeometry.js';

const style = document.createElement('style'); style.textContent = HOTSPOT_CSS + `
.hotspot{padding:6px 8px}.seatbtn svg{width:30px;height:30px;display:block;margin:0 auto}
.seatbtn .lv{display:flex;gap:3px;justify-content:center;margin-top:2px}.seatbtn .lv i{width:5px;height:5px;border-radius:3px;background:currentColor;opacity:.25}
.seatbtn .lv i.on{opacity:1}`;
document.head.appendChild(style);

const { THREE, scene, camera, renderer, onFrame, wake } = createStage({ fov: 30 });
function frameCamera() {
  const a = window.innerWidth / Math.max(1, window.innerHeight);
  const h = a >= 1.2 ? 5.3 : 5.3 * (1.2 / a);
  camera.position.set(0, h, 1.55 * h / 5.3); camera.lookAt(0, 0, -0.08);
}
frameCamera(); window.addEventListener('resize', frameCamera);

scene.add(new THREE.HemisphereLight(0xffffff, 0x2a2e34, 0.75));
const key = new THREE.DirectionalLight(0xffffff, 1.4); key.position.set(-1.5, 4, 1); scene.add(key);

// --- cabin shell --------------------------------------------------------------------------------
const shellMat = new THREE.MeshStandardMaterial({ color: 0x1e2126, roughness: 0.7, metalness: 0.1 });
const floorMat = new THREE.MeshStandardMaterial({ color: 0x15171a, roughness: 0.95 });
const trimMat = new THREE.MeshStandardMaterial({ color: 0x2b2f35, roughness: 0.5, metalness: 0.2 });
const glassMat = new THREE.MeshPhysicalMaterial({ color: 0x9fc4e8, roughness: 0.05, transmission: 0.0, transparent: true, opacity: 0.12, side: THREE.DoubleSide, depthWrite: false });

function outline(w, front, rear, r) {
  const s = new THREE.Shape();
  s.moveTo(-w + r, front); s.lineTo(w - r, front); s.quadraticCurveTo(w, front, w, front + r);
  s.lineTo(w, rear - r); s.quadraticCurveTo(w, rear, w - r, rear); s.lineTo(-w + r, rear);
  s.quadraticCurveTo(-w, rear, -w, rear - r); s.lineTo(-w, front + r); s.quadraticCurveTo(-w, front, -w + r, front);
  return s;
}
const outer = outline(0.86, -1.55, 1.35, 0.32);
const innerHole = outline(0.78, -1.47, 1.27, 0.26);
const wallShape = outer.clone(); wallShape.holes.push(new THREE.Path(innerHole.getPoints()));
const walls = new THREE.Mesh(new THREE.ExtrudeGeometry(wallShape, { depth: 0.62, bevelEnabled: true, bevelSize: 0.012, bevelThickness: 0.012, bevelSegments: 2 }), shellMat);
walls.rotation.x = -Math.PI / 2; scene.add(walls);
const floor = new THREE.Mesh(new THREE.ShapeGeometry(innerHole), floorMat);
floor.rotation.x = -Math.PI / 2; floor.position.y = 0.01; scene.add(floor);
const rimLine = new THREE.LineLoop(new THREE.BufferGeometry().setFromPoints(outer.getPoints(64).map((p) => new THREE.Vector3(p.x, 0.635, -p.y))),
  new THREE.LineBasicMaterial({ color: 0x3a4048 }));
scene.add(rimLine);
scene.add(contactShadow(2.4, 3.6, 0.45));

// dashboard, screen, console
const dash = new THREE.Mesh(new RoundedBoxGeometry(1.56, 0.32, 0.36, 4, 0.06), trimMat); dash.position.set(0, 0.6, -1.25); scene.add(dash);
const screenMat = new THREE.MeshBasicMaterial({ color: 0x5aa9e6 });
const screen = new THREE.Mesh(new RoundedBoxGeometry(0.34, 0.2, 0.02, 2, 0.01), screenMat);
screen.position.set(0, 0.86, -1.1); screen.rotation.x = -0.45; scene.add(screen);
const consoleBox = new THREE.Mesh(new RoundedBoxGeometry(0.2, 0.34, 0.95, 4, 0.05), trimMat); consoleBox.position.set(0, 0.17, -0.55); scene.add(consoleBox);
const wheel = new THREE.Group();
wheel.add(new THREE.Mesh(new THREE.TorusGeometry(0.17, 0.022, 12, 40), new THREE.MeshStandardMaterial({ color: 0x0e1012, roughness: 0.6 })));
wheel.add(new THREE.Mesh(new THREE.CylinderGeometry(0.05, 0.05, 0.03, 20).rotateX(Math.PI / 2), trimMat));
wheel.rotation.x = -0.9; scene.add(wheel);
// windscreen and rear glass
const ws = new THREE.Mesh(new THREE.PlaneGeometry(1.5, 0.75), glassMat); ws.position.set(0, 0.98, -1.32); ws.rotation.x = -1.05; scene.add(ws);
const rg = new THREE.Mesh(new THREE.PlaneGeometry(1.4, 0.45), glassMat.clone()); rg.position.set(0, 0.85, 1.2); rg.rotation.x = 1.1; scene.add(rg);
const defrostLines = new THREE.Group();
for (let i = 0; i < 7; i++) {
  const l = new THREE.Mesh(new THREE.PlaneGeometry(1.2, 0.006), new THREE.MeshBasicMaterial({ color: 0xff7a33, transparent: true, opacity: 0 }));
  l.position.set(0, -0.15 + i * 0.05, 0.001); rg.add(l); defrostLines.add(l);
}

// seats
const seats = {};
function placeSeat(id, x, z, s) { const st = buildSeat({ scale: s, rails: false, perforated: false }); st.root.position.set(x, 0.02, z); scene.add(st.root); seats[id] = st; }
placeSeat('fl', -0.37, -0.42, 0.82); placeSeat('fr', 0.37, -0.42, 0.82);
placeSeat('rl', -0.37, 0.62, 0.8); placeSeat('rr', 0.37, 0.62, 0.8);


// --- airflow particles --------------------------------------------------------------------------
const N = 1400;
const pos = new Float32Array(N * 3), vel = new Float32Array(N * 3), life = new Float32Array(N), maxLife = new Float32Array(N);
const geo = new THREE.BufferGeometry();
geo.setAttribute('position', new THREE.BufferAttribute(pos, 3));
geo.setAttribute('life', new THREE.BufferAttribute(life, 1));
const airMat = new THREE.ShaderMaterial({
  transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
  uniforms: { col: { value: new THREE.Color(0x9fb4c8) }, px: { value: renderer.getPixelRatio() } },
  vertexShader: `attribute float life; varying float vL; uniform float px;
    void main(){ vL=life; vec4 mv=modelViewMatrix*vec4(position,1.0); gl_Position=projectionMatrix*mv; gl_PointSize=px*(4.0+7.0*(1.0-life))*(5.5/-mv.z); }`,
  fragmentShader: `uniform vec3 col; varying float vL;
    void main(){ vec2 c=gl_PointCoord-0.5; float d=length(c); if(d>0.5) discard; float a=smoothstep(0.5,0.0,d)*sin(3.1416*vL)*0.5; gl_FragColor=vec4(col,a); }`,
});
const air = new THREE.Points(geo, airMat); air.frustumCulled = false; scene.add(air);

const vents = {
  face: [[-0.62, -1.06], [-0.14, -1.06], [0.14, -1.06], [0.62, -1.06]].map(([x, z]) => new THREE.Vector3(x, 0.66, z)),
  feet: [[-0.37, -0.98], [0.37, -0.98]].map(([x, z]) => new THREE.Vector3(x, 0.2, z)),
  glass: [-0.5, -0.25, 0, 0.25, 0.5].map((x) => new THREE.Vector3(x, 0.78, -1.17)),
  rear: [[-0.08, -0.08], [0.08, -0.08]].map(([x, z]) => new THREE.Vector3(x, 0.42, z)),
};
const aim = { left: new THREE.Vector3(-0.37, 0.78, -0.25), right: new THREE.Vector3(0.37, 0.78, -0.25) };
let st = { hvac: { power: true, ac: true, fan: 3, airflow: 'FACE', tempDriver: 22, tempPassenger: 22, cabinTemp: 26, defrostFront: false, defrostRear: false, rearOn: false },
  seats: {}, steering: 'RHD', theme: 'dark' };
let spawnAcc = 0;
const curCol = new THREE.Color(0x9fb4c8);

function emit(from, to, spread, speed) {
  for (let i = 0; i < N; i++) {
    if (life[i] > 0) continue;
    pos[i * 3] = from.x + (Math.random() - 0.5) * 0.04; pos[i * 3 + 1] = from.y + (Math.random() - 0.5) * 0.03; pos[i * 3 + 2] = from.z;
    const d = to.clone().sub(from); const len = d.length(); d.normalize();
    d.x += (Math.random() - 0.5) * spread; d.y += (Math.random() - 0.5) * spread * 0.6; d.z += (Math.random() - 0.5) * spread; d.normalize();
    const v = speed * (0.85 + Math.random() * 0.3);
    vel[i * 3] = d.x * v; vel[i * 3 + 1] = d.y * v; vel[i * 3 + 2] = d.z * v;
    maxLife[i] = Math.max(0.5, (len / v) * (1.05 + Math.random() * 0.35));
    life[i] = 1;
    return;
  }
}

function sideAim(x) { return x < 0 ? aim.left : aim.right; }

onFrame((dt, now) => {
  const h = st.hvac || {};
  const on = !!h.power && (h.fan || 0) > 0;
  // colour: cooling blue / heating amber / neutral grey from set point vs cabin temperature
  const setT = ((h.tempDriver ?? 22) + (h.tempPassenger ?? 22)) / 2, diff = setT - (h.cabinTemp ?? setT);
  const target = new THREE.Color(0xb9c4cf);
  if (diff < -0.4 && h.ac) target.set(0x4fa8ff).lerp(new THREE.Color(0xb9c4cf), Math.max(0, 1 - Math.abs(diff) / 5) * 0.4);
  else if (diff > 0.4) target.set(0xff8a3d).lerp(new THREE.Color(0xb9c4cf), Math.max(0, 1 - Math.abs(diff) / 5) * 0.4);
  curCol.lerp(target, 1 - Math.pow(0.05, dt)); airMat.uniforms.col.value.copy(curCol);

  if (on) {
    const fan = h.fan || 1, speed = 0.55 + fan * 0.16, mode = h.airflow || 'FACE';
    const streams = [];
    if (mode === 'FACE' || mode === 'FACE_FEET') vents.face.forEach((v) => streams.push([v, sideAim(v.x), 0.22]));
    if (mode === 'FEET' || mode === 'FACE_FEET') vents.feet.forEach((v) => streams.push([v, new THREE.Vector3(v.x, 0.12, -0.5), 0.35]));
    if (mode === 'WINDSHIELD' || h.defrostFront) vents.glass.forEach((v) => streams.push([v, new THREE.Vector3(v.x * 1.1, 1.22, -1.0), 0.18]));
    if (h.rearOn) vents.rear.forEach((v) => streams.push([v, new THREE.Vector3(v.x * 4.5, 0.7, 0.45), 0.3]));
    spawnAcc += dt * fan * 22 * streams.length;
    while (spawnAcc > 1 && streams.length) { spawnAcc -= 1; const s = streams[(Math.random() * streams.length) | 0]; emit(s[0], s[1], s[2], speed); }
  }
  let alive = false;
  for (let i = 0; i < N; i++) {
    if (life[i] <= 0) continue;
    alive = true;
    life[i] -= dt / maxLife[i];
    vel[i * 3] *= 0.995; vel[i * 3 + 2] *= 0.995; vel[i * 3 + 1] -= 0.04 * dt;
    pos[i * 3] += vel[i * 3] * dt; pos[i * 3 + 1] += vel[i * 3 + 1] * dt; pos[i * 3 + 2] += vel[i * 3 + 2] * dt;
    if (life[i] < 0) life[i] = 0;
  }
  geo.attributes.position.needsUpdate = true; geo.attributes.life.needsUpdate = true;

  // seat heating / ventilation glow, rear defrost element glow
  const map = { fl: st.steering === 'RHD' ? 'passenger' : 'driver', fr: st.steering === 'RHD' ? 'driver' : 'passenger', rl: 'rear_left', rr: 'rear_right' };
  for (const [k, sObj] of Object.entries(seats)) {
    const s = (st.seats || {})[map[k]] || {};
    const target = new THREE.Color(0xff5a1f).multiplyScalar((s.heat || 0) * 0.11).add(new THREE.Color(0x3a8dff).multiplyScalar((s.vent || 0) * 0.07));
    sObj.leather.emissive.lerp(target, 1 - Math.pow(0.02, dt));
  }
  for (const l of defrostLines.children) l.material.opacity += ((h.defrostRear ? 0.85 : 0) - l.material.opacity) * (1 - Math.pow(0.02, dt));
  glassMat.opacity += (((h.defrostFront || h.airflow === 'WINDSHIELD') && h.power ? 0.22 : 0.12) - glassMat.opacity) * 0.05;
  hs.update();
  return on || alive;
});

// --- seat heater hotspots ---------------------------------------------------------------------
const heatSvg = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M8 4c-1.5 2 1.5 3 0 5s1.5 3 0 5"/><path d="M12 4c-1.5 2 1.5 3 0 5s1.5 3 0 5"/><path d="M16 4c-1.5 2 1.5 3 0 5s1.5 3 0 5"/><path d="M5 18h14"/></svg>`;
const hs = hotspots(camera, (id) => post({ type: 'seatHeat', seat: id }));
function refreshHotspots() {
  const rhd = st.steering === 'RHD';
  const ids = { driver: rhd ? seats.fr : seats.fl, passenger: rhd ? seats.fl : seats.fr, rear_left: seats.rl, rear_right: seats.rr };
  hs.set(Object.entries(ids).map(([id, s]) => {
    const lvl = ((st.seats || {})[id] || {}).heat || 0;
    return { id, active: lvl > 0, at: new THREE.Vector3(s.root.position.x, 0.62, s.root.position.z + 0.08),
      html: `<span class="seatbtn">${heatSvg}<span class="lv">${[1, 2, 3].map((n) => `<i class="${n <= lvl ? 'on' : ''}"></i>`).join('')}</span></span>` };
  }));
  wheel.position.set(rhd ? 0.37 : -0.37, 0.74, -0.92);
}

// drag on the cabin to aim the face vents for that side
const ray = new THREE.Raycaster(), ndc = new THREE.Vector2(), plane = new THREE.Plane(new THREE.Vector3(0, 1, 0), -0.78), hit = new THREE.Vector3();
let dragging = false;
function aimAt(e) {
  ndc.set((e.clientX / window.innerWidth) * 2 - 1, -(e.clientY / window.innerHeight) * 2 + 1);
  ray.setFromCamera(ndc, camera);
  if (ray.ray.intersectPlane(plane, hit) && Math.abs(hit.x) < 0.8 && hit.z > -0.95 && hit.z < 1.2) {
    (hit.x < 0 ? aim.left : aim.right).set(hit.x, 0.78, hit.z);
  }
}
renderer.domElement.addEventListener('pointerdown', (e) => { dragging = true; aimAt(e); });
window.addEventListener('pointermove', (e) => { if (dragging) aimAt(e); });
window.addEventListener('pointerup', () => { dragging = false; });

function applyTheme(t) {
  const light = t === 'light';
  shellMat.color.set(light ? 0xd9dde2 : 0x1e2126); floorMat.color.set(light ? 0xc9ced4 : 0x15171a);
  trimMat.color.set(light ? 0xbfc5cc : 0x2b2f35); rimLine.material.color.set(light ? 0xaeb5bd : 0x3a4048);
  document.body.style.setProperty('--fg', light ? '#1d2126' : '#e9eaec');
}

window.vega = {
  apply(s) {
    if (!s) return;
    st = { ...st, ...s };
    wake(3000); // colour and glow transitions settle in ~3 s
    if (s.accent) { document.body.style.setProperty('--accent', s.accent); screenMat.color.set(s.accent); }
    applyTheme(st.theme);
    refreshHotspots();
  },
  focus() {}, loadModel() {},
};
refreshHotspots();
post({ type: 'ready', scene: 'cabin' });
if (!window.VegaBridge) window.vega.apply(window.__VEGA_TEST_STATE__ || {});
