// 3D seat view: the seat follows the simulator's seat state (slide, height, tilt, recline, lumbar, headrest)
// and shows heating (warm glow + rising shimmer) and ventilation (cool air drawn through the perforations).
import { createStage, buildSeat, contactShadow, post } from './scene-common.js';
import { OrbitControls } from './lib/addons/controls/OrbitControls.js';

const { THREE, scene, camera, renderer, onFrame, wake } = createStage({ fov: 28 });
const controls = new OrbitControls(camera, renderer.domElement);
controls.enablePan = false; controls.enableZoom = false; controls.enableDamping = true;
controls.minPolarAngle = 0.9; controls.maxPolarAngle = 1.45;
controls.minAzimuthAngle = -2.4; controls.maxAzimuthAngle = -0.6;
camera.position.set(-2.45, 1.2, -1.35);
controls.target.set(0, 0.52, 0.04);

scene.add(new THREE.HemisphereLight(0xffffff, 0x30343a, 0.7));
const key = new THREE.DirectionalLight(0xffffff, 1.6); key.position.set(-2, 3, -1.5); scene.add(key);
const rim = new THREE.DirectionalLight(0xbfd8ff, 0.8); rim.position.set(2, 1.5, 2); scene.add(rim);

const seat = buildSeat({ scale: 1 });
scene.add(seat.root);
scene.add(contactShadow(1.1, 1.3, 0.5));

// --- particles: heat shimmer (rises) and ventilation (drawn into the seat) ---------------------
const N = 220;
const pos = new Float32Array(N * 3), life = new Float32Array(N), kind = new Float32Array(N);
const geo = new THREE.BufferGeometry();
geo.setAttribute('position', new THREE.BufferAttribute(pos, 3));
geo.setAttribute('life', new THREE.BufferAttribute(life, 1));
geo.setAttribute('kind', new THREE.BufferAttribute(kind, 1));
const mat = new THREE.ShaderMaterial({
  transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
  uniforms: { heat: { value: new THREE.Color(0xff7a33) }, cool: { value: new THREE.Color(0x58b6ff) }, px: { value: renderer.getPixelRatio() } },
  vertexShader: `attribute float life; attribute float kind; varying float vL; varying float vK; uniform float px;
    void main(){ vL=life; vK=kind; vec4 mv=modelViewMatrix*vec4(position,1.0); gl_Position=projectionMatrix*mv; gl_PointSize=px*(10.0+8.0*life)*(1.6/-mv.z); }`,
  fragmentShader: `uniform vec3 heat; uniform vec3 cool; varying float vL; varying float vK;
    void main(){ vec2 c=gl_PointCoord-0.5; float d=length(c); if(d>0.5) discard; float a=smoothstep(0.5,0.0,d)*vL*0.55; gl_FragColor=vec4(mix(heat,cool,vK),a); }`,
});
const points = new THREE.Points(geo, mat); points.frustumCulled = false; scene.add(points);
const vel = new Float32Array(N * 3);
let spawnAcc = 0;

let target = { slide: 50, height: 40, recline: 30, tilt: 50, lumbar: 30, headrest: 50, heat: 0, vent: 0, massage: false };
let glow = 0, coolTint = 0;
const tmp = new THREE.Vector3();

function spawn(isVent) {
  for (let i = 0; i < N; i++) {
    if (life[i] > 0) continue;
    // a random point on the cushion or backrest surface (world space)
    const onBack = Math.random() < 0.55;
    const src = onBack ? seat.backPad : seat.cushion;
    tmp.set((Math.random() - 0.5) * 0.32, onBack ? (Math.random() - 0.3) * 0.5 : 0.05, onBack ? -0.06 : (Math.random() - 0.5) * 0.4);
    src.localToWorld(tmp);
    if (isVent) { // start a little away from the surface and get drawn in
      pos[i * 3] = tmp.x - 0.12; pos[i * 3 + 1] = tmp.y + 0.12; pos[i * 3 + 2] = tmp.z - 0.12;
      vel[i * 3] = 0.12; vel[i * 3 + 1] = -0.12; vel[i * 3 + 2] = 0.12;
    } else {
      pos[i * 3] = tmp.x; pos[i * 3 + 1] = tmp.y + 0.01; pos[i * 3 + 2] = tmp.z;
      vel[i * 3] = (Math.random() - 0.5) * 0.03; vel[i * 3 + 1] = 0.18 + Math.random() * 0.1; vel[i * 3 + 2] = (Math.random() - 0.5) * 0.03;
    }
    life[i] = 1; kind[i] = isVent ? 1 : 0;
    return;
  }
}

let t0 = 0;
onFrame((dt, now) => {
  const k = 1 - Math.pow(0.002, dt);   // smooth, frame-rate independent easing
  const massage = target.massage ? Math.sin(now / 260) * 12 : 0;
  seat.apply({ ...target, lumbar: target.lumbar + massage }, k);
  glow += ((target.heat / 3) - glow) * k;
  coolTint += ((target.vent / 3) - coolTint) * k;
  const e = new THREE.Color(0xff6a2a).multiplyScalar(glow * 0.16);
  e.add(new THREE.Color(0x3a8dff).multiplyScalar(coolTint * 0.09));
  seat.leather.emissive.copy(e);

  const rate = target.heat * 22 + target.vent * 26;
  spawnAcc += rate * dt;
  while (spawnAcc > 1) { spawnAcc -= 1; spawn(target.vent > 0 && (target.heat === 0 || Math.random() < 0.5)); }
  let alive = false;
  for (let i = 0; i < N; i++) {
    if (life[i] <= 0) continue;
    alive = true;
    life[i] -= dt * (kind[i] > 0.5 ? 1.1 : 0.8);
    pos[i * 3] += vel[i * 3] * dt; pos[i * 3 + 1] += vel[i * 3 + 1] * dt; pos[i * 3 + 2] += vel[i * 3 + 2] * dt;
    if (kind[i] < 0.5) pos[i * 3] += Math.sin(now / 300 + i) * 0.0006;
    if (life[i] < 0) life[i] = 0;
  }
  geo.attributes.position.needsUpdate = true; geo.attributes.life.needsUpdate = true; geo.attributes.kind.needsUpdate = true;
  const moved = controls.update();
  t0 += dt;
  return alive || moved || !!(target.massage || target.heat || target.vent);
});

window.vega = {
  apply(s) { if (s && s.seat) target = { ...target, ...s.seat }; wake(2500); }, // easing settles in ~2 s
  focus() {},
  loadModel() {},
};
post({ type: 'ready', scene: 'seat' });
if (!window.VegaBridge) window.vega.apply(window.__VEGA_TEST_STATE__ || {});
