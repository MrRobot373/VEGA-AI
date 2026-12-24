// The 3D car: every control moves the real part of the model. Metres; the front looks to -z, the driver sits at +x.
import * as T from 'three'
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js'
import { MeshoptDecoder } from 'three/addons/libs/meshopt_decoder.module.js'
import { OrbitControls } from 'three/addons/controls/OrbitControls.js'
import { Reflector } from 'three/addons/objects/Reflector.js'

const V = (x, y, z) => new T.Vector3(x, y, z)
const ease = t => t * t * (3 - 2 * t)
// Where the camera goes to show something: position, what it looks at, lens angle.
const VIEWS = {
  car: [[4.7, 1.55, -4.6], [0, .62, -.05], 27], driver: [[4.3, 1.45, -2.3], [.2, .82, .1], 27], passenger: [[-4.3, 1.45, -2.3], [-.2, .82, .1], 27],
  doors: [[4.4, 3.4, -4.3], [0, .55, .1], 33], top: [[1.1, 6.9, -2.4], [0, .4, .1], 32], rear: [[3.7, 1.9, 5.1], [0, .8, .3], 29], front: [[2.9, 1.3, -6.2], [0, .5, -1.0], 27],
  wipers: [[1.5, 2.35, -4.2], [0, 1.0, -.75], 25], mirrors: [[3.0, 1.75, -4.6], [.1, .9, -.7], 25],
  cabin: [[-.16, 1.18, .42], [.2, .9, -.65], 62], seat: [[-.5, 1.3, -.62], [.36, .66, .12], 58], seat2: [[.5, 1.3, -.62], [-.36, .66, .12], 58],
}
const INSIDE = new Set(['cabin', 'seat', 'seat2'])

export async function makeCar(canvas, model, { panel = 0 } = {}) {
  const r = new T.WebGLRenderer({ canvas, antialias: true, powerPreference: 'high-performance' })
  r.setPixelRatio(Math.min(devicePixelRatio, 1.75)); r.toneMapping = T.ACESFilmicToneMapping; r.toneMappingExposure = 1.0
  r.shadowMap.enabled = true; r.shadowMap.type = T.PCFShadowMap; r.shadowMap.autoUpdate = false; r.localClippingEnabled = true
  const s = new T.Scene(); s.background = new T.Color('#0a0b0c'); s.fog = new T.Fog('#0a0b0c', 9, 24)
  s.environment = studio(r); s.environmentIntensity = 1
  const key = new T.DirectionalLight(0xffffff, 1.1); key.position.set(-3, 8, -2); key.castShadow = true; key.shadow.mapSize.set(2048, 2048); Object.assign(key.shadow.camera, { left: -3.4, right: 3.4, top: 3.4, bottom: -3.4, near: 1, far: 16 }); key.shadow.bias = -.0004; key.shadow.normalBias = .02; key.shadow.radius = 8; s.add(key)
  const cam = new T.PerspectiveCamera(27, 1, .04, 60); cam.position.set(...VIEWS.car[0])
  const orbit = new OrbitControls(cam, canvas); orbit.enableDamping = true; orbit.maxPolarAngle = 1.54; orbit.minDistance = .4; orbit.maxDistance = 14; orbit.enablePan = false

  const floor = new T.Mesh(new T.CircleGeometry(30, 72), new T.MeshStandardMaterial({ color: '#101214', roughness: .62, envMapIntensity: .25 })); floor.rotation.x = -Math.PI / 2; floor.receiveShadow = true; s.add(floor)
  const mirror = shine(); s.add(mirror)
  const road = lines(); s.add(road)
  s.add(contact())

  await MeshoptDecoder.ready
  const g = await new GLTFLoader().setMeshoptDecoder(MeshoptDecoder).parseAsync(model, '')
  // The car as built has its driver on the right (+x); for a screen with the driver on the left the whole car is mirrored.
  const world = new T.Group(); s.add(world)
  const c = build(g.scene, world)
  let left = false
  /** The model's part for a place in the car: mirrored, the rear doors change sides. */
  const place4 = w => left ? { RearLeft: 'RearRight', RearRight: 'RearLeft' }[w] ?? w : w
  function side(l) { if (l === left) return; left = l; world.scale.x = l ? -1 : 1; c.faces.forEach(t => { t.repeat.x = l ? 1 : -1; t.offset.x = l ? 0 : 1 }); trip = null; dim = 0; moved = false; place(spot(shown)); set({}, true) }

  // ------------------------------------------------------------------ values in, motion out
  const v = {}
  /** Moving parts: where they are, where they should be, and how long the whole way takes in seconds. */
  const parts = {}, move = (id, to, secs) => { const p = parts[id] ??= { at: to, to, secs }; p.to = to; p.secs = secs; return p.at }
  let wipes = 0, wipePhase = 0, dist = 0, time = 0, awake = 2, shadows = true, lockFlash = 0, dash = ''
  const num = (n, d = 0) => v[n] ?? d

  function set(values, instantly = false) {
    if (!instantly) {
      if ('Washes' in values) wipes = Math.max(wipes, 3)
      if ('Wipes' in values) wipes = Math.max(wipes, 1)
      if ('Locked' in values) lockFlash = values.Locked ? 1.1 : .55
    }
    Object.assign(v, values)
    for (const w of ['Driver', 'Passenger', 'RearLeft', 'RearRight']) { move('window' + w, num('Window' + place4(w)) / 100, 2.4); move('door' + w, num('Door' + place4(w)), 1.3) }
    move('boot', num('Boot'), 1.9); move('roof', num('Sunroof'), 2.6); move('mirrors', num('MirrorsFolded'), 1.6)
    for (const w of ['Driver', 'Passenger']) { move('slide' + w, num('Slide' + w, 50) / 100, 3); move('back' + w, (num('Backrest' + w) + 40) / 100, 5) }
    if (instantly) for (const p of Object.values(parts)) p.at = p.to
    awake = 2; shadows = true
  }

  function pose(dt) {
    let busy = false
    for (const p of Object.values(parts)) if (p.at !== p.to) { const d = dt / p.secs; p.at = Math.abs(p.to - p.at) <= d ? p.to : p.at + Math.sign(p.to - p.at) * d; busy = shadows = true }
    const at = id => parts[id]?.at ?? 0
    for (const w in c.door) {
      c.door[w].rotation.y = c.door[w].userData.out * ease(at('door' + w)) * 1.12
      for (const n of c.glass[w]) n.position.copy(n.userData.shut).addScaledVector(n.userData.down, at('window' + w) * .42)
    }
    c.boot.rotation.x = -ease(at('boot')) * 1.2
    const roof = ease(at('roof')); c.roof.position.set(0, .034 * Math.min(1, roof * 4), .56 * roof)
    for (const m of c.mirrors) m.rotation.y = m.userData.in * ease(at('mirrors')) * 1.1
    for (const w of ['Driver', 'Passenger']) { const q = c.seat[w]; q.position.z = (.5 - at('slide' + w)) * .24; q.userData.back.rotation.x = T.MathUtils.degToRad(at('back' + w) * 100 - 40) }

    // wipers: a wipe that has begun is always finished
    const mode = num('WiperMode'), period = [1.5, 1.5, 1.5, .85][mode], going = mode >= 2 || wipes > 0
    if (going || wipePhase > 0) { const was = wipePhase; wipePhase += dt / period; if (wipePhase >= 1) { if (wipes > 0) wipes--; wipePhase = mode >= 2 || wipes > 0 ? wipePhase % 1 : 0 } busy = true; if (was === 0 && wipePhase === 0) wipePhase = 1e-4 }
    const sweep = (1 - Math.cos(wipePhase * 2 * Math.PI)) / 2
    for (const w of c.wipers) w.quaternion.setFromAxisAngle(w.userData.axis, -w.userData.reach * sweep)

    // lamps
    const h = num('Headlights'), speed = num('Speed'), gear = num('Gear'), beams = h === 3 || h === 2 && speed > 0 || num('HighBeam') === 1, small = h > 0 || beams
    lockFlash = Math.max(0, lockFlash - dt)
    const blink = num('Hazard') === 1 ? time % .75 < .4 : lockFlash > 0 && lockFlash % .55 > .22
    c.lamps.low.forEach(l => l.intensity = beams ? 26 : 0); c.lamps.high.forEach(l => l.intensity = num('HighBeam') ? 90 : 0); c.lamps.fog.forEach(l => l.intensity = num('FogFront') ? 7 : 0)
    c.glow.low.forEach(x => x.visible = beams); c.glow.high.forEach(x => x.visible = num('HighBeam') === 1); c.glow.fog.forEach(x => x.visible = num('FogFront') === 1)
    c.glow.rearFog.visible = num('FogRear') === 1; c.glow.turn.forEach(x => x.visible = blink); c.glow.back.forEach(x => x.visible = gear === 1)
    c.day.forEach(m => m.emissiveIntensity = small ? beams ? 5 : 2.6 : 0); c.tail.forEach(m => m.emissiveIntensity = small ? 2.4 : .12); c.amber.forEach(m => m.emissiveIntensity = blink ? 5 : 0); c.rearFog.emissiveIntensity = num('FogRear') ? 6 : 0
    if (num('Hazard') || lockFlash) busy = true

    // inside: mood light, air, seats, steering wheel
    const mood = num('MoodOn') ? new T.Color(num('MoodRed') / 255, num('MoodGreen') / 255, num('MoodBlue') / 255).convertSRGBToLinear() : null
    c.mood.forEach(m => { m.emissive.copy(mood ?? BLACK); m.emissiveIntensity = mood ? 7 : 0 }); c.moodLamps.forEach(l => { l.intensity = mood ? .55 : 0; if (mood) l.color.copy(mood) })
    for (const w in c.pads) { const h = num('Heat' + w), k = num('Cool' + w); c.pads[w].forEach(m => m.color.copy(WHITE).lerp(h ? HOT : COLD, [0, .3, .55, .82][Math.max(h, k)])) }
    c.dome.intensity = num('DomeLight') ? 1.5 : 0
    c.wheel.forEach(m => m.emissiveIntensity = num('HeatWheel') ? .5 : 0)
    c.wires.visible = num('DefrostRear') === 1
    const inside = INSIDE.has(shown), air = inside && num('ClimateOn', 1) === 1 && num('Fan') > 0, pace = .25 + .22 * num('Fan')
    for (const f of c.flows) {
      const seat = f.kind === 'heat' || f.kind === 'cool'
      const on = inside && (seat || shown === 'cabin') && (seat ? num((f.kind === 'heat' ? 'Heat' : 'Cool') + f.side) : f.kind === 'ice' ? num('DefrostFront') || air && num('AirWindscreen') : air && num(f.kind === 'face' ? 'AirFace' : 'AirFeet'))
      f.mesh.visible = !!on && !(seat && f.n % 3 >= on)
      if (!on) continue
      busy = true
      if (!seat) f.mesh.material.color.set(f.kind === 'ice' ? '#ffb27a' : warmth(num('Temp' + f.side, 22)))
      const a = (time * (seat ? .45 : pace) + f.at) % 1, l = .5, n = f.count, from = Math.max(0, a * (1 + l) - l), to = Math.min(1, a * (1 + l))
      f.mesh.geometry.setDrawRange(Math.floor(n * from / 36) * 36, Math.max(0, Math.floor(n * (to - from) / 36) * 36))
    }

    // driving
    if (speed > 0) { const d = speed / 3.6 * dt * (gear === 1 ? -1 : 1); dist += d; c.wheels.forEach(w => w.rotation.x = -dist / .327); busy = true }
    road.userData.go(dist, speed, dt) && (busy = true)
    const say = [speed, gear, num('TempDriver', 22), num('TempPassenger', 22), num('Fan'), Math.round(num('Fuel', 78)), num('Outside', 30), num('ClimateOn', 1), left].join()
    if (say !== dash) { dash = say; c.screens(v, left); busy = true }
    return busy
  }

  // ------------------------------------------------------------------ camera
  let shown = 'car', trip = null, dim = 0
  const spot = name => { let [p, t, f] = VIEWS[name]; const free = (canvas.clientWidth - (canvas.clientWidth > 900 ? panel : 0)) / canvas.clientHeight, k = INSIDE.has(name) ? 1 : Math.min(2, Math.max(.95, 1.66 / free)); if (left) { p = [-p[0], p[1], p[2]]; t = [-t[0], t[1], t[2]] } return { p: V(...t).add(V(...p).sub(V(...t)).multiplyScalar(k)), t: V(...t), f } }
  function view(name, instantly = false) {
    if (name === shown && !trip && !moved) return
    const to = spot(name), cut = INSIDE.has(name) !== INSIDE.has(shown)
    moved = false; shown = name; awake = 2
    orbit.minDistance = INSIDE.has(name) ? .1 : 2; orbit.maxDistance = INSIDE.has(name) ? 1.4 : 14
    if (instantly) { place(to); trip = null } else trip = { a: 0, cut, to, from: { p: cam.position.clone(), t: orbit.target.clone(), f: cam.fov } }
  }
  const place = q => { cam.position.copy(q.p); orbit.target.copy(q.t); cam.fov = q.f; cam.updateProjectionMatrix(); cam.lookAt(q.t) }
  function travel(dt) {
    if (!trip) return false
    trip.a = Math.min(1, trip.a + dt / (trip.cut ? .7 : 1.15)); const { a, from, to, cut } = trip, k = ease(a)
    if (cut) { dim = 1 - Math.abs(a * 2 - 1); if (a >= .5 && !trip.there) { trip.there = true; place(to) } }
    else {
      // around the car, not through it
      const u = from.p.clone().sub(from.t), w = to.p.clone().sub(to.t), su = new T.Spherical().setFromVector3(u), sw = new T.Spherical().setFromVector3(w)
      let turn = sw.theta - su.theta; if (turn > Math.PI) turn -= 2 * Math.PI; if (turn < -Math.PI) turn += 2 * Math.PI
      const t = from.t.clone().lerp(to.t, k); place({ p: V(0, 0, 0).setFromSpherical(new T.Spherical(T.MathUtils.lerp(su.radius, sw.radius, k), T.MathUtils.lerp(su.phi, sw.phi, k), su.theta + turn * k)).add(t), t, f: T.MathUtils.lerp(from.f, to.f, k) })
    }
    if (a >= 1) { trip = null; dim = 0 }
    return true
  }
  let moved = false; orbit.addEventListener('start', () => { moved = true; trip = null; dim = 0; awake = 2; api.onTouch?.() }); orbit.addEventListener('change', () => { awake = Math.max(awake, 1) })

  // ------------------------------------------------------------------ a click on a part
  const ray = new T.Raycaster(); ray.layers.set(1)
  // Only the outside and the parts that react are looked at: the seats and dashboard would take most of the time.
  c.root.traverse(o => { if (!o.isMesh) return; let part = false; o.traverseAncestors(p => part ||= !!p.userData.part); if (part || !/^Int/.test(o.parent.name)) o.layers.enable(1) })
  function pick(x, y) {
    const q = canvas.getBoundingClientRect(); ray.setFromCamera(new T.Vector2((x - q.left) / q.width * 2 - 1, 1 - (y - q.top) / q.height * 2), cam)
    for (const hit of ray.intersectObject(c.root, true)) {
      let o = hit.object; if (o.material.clippingPlanes?.length && hit.point.y < BELT) continue
      for (; o; o = o.parent) if (o.userData.part) { const p = { ...o.userData.part }; for (const k of ['door', 'window']) if (p[k]) p[k] = place4(p[k]); return p }
      return null
    }
    return null
  }

  function size() {
    const w = canvas.clientWidth, h = canvas.clientHeight; if (!w || !h) return
    r.setSize(w, h, false); cam.aspect = w / h
    // The car stands in the middle of what the side panel leaves free.
    const off = w > 900 ? panel / 2 : 0; if (off) cam.setViewOffset(w, h, off, 0, w, h); else cam.clearViewOffset()
    if (!moved && !trip) place(spot(shown)); cam.updateProjectionMatrix(); awake = 2
  }

  // A weak laptop gets a simpler picture instead of a slow one: first fewer pixels, then no reflection.
  let level = 0, drawn = 0, sum = 0, n = 0
  function spare(t) {
    const d = t - drawn; drawn = t
    if (level > 2 || d > 1500 && n === 0) return
    sum += Math.min(d, 400); if (++n < 24 && sum < 1200) return
    if (sum / n > 45) { level = Math.min(3, level + (sum / n > 150 ? 2 : 1)); r.setPixelRatio(level === 1 ? Math.min(devicePixelRatio, 1) : level === 2 ? Math.min(devicePixelRatio, 1) * .8 : .6); size() }
    sum = n = 0
  }

  /** Draws the next moment. Nothing is drawn while nothing moves, so the laptop stays cool. */
  function step(dt) {
    dt = Math.max(0, dt)
    time += dt
    const busy = [travel(dt), pose(dt)].some(Boolean)
    if (!trip) orbit.update(dt)
    if (busy) awake = 2
    if (awake <= 0) return false
    awake--
    if (shadows) { r.shadowMap.needsUpdate = true; shadows = false }
    mirror.visible = level < 2 && !INSIDE.has(shown); r.render(s, cam)
    spare(performance.now())
    return true
  }
  size()
  const api = { set, side, view, step, size, pick, get dim() { return dim }, get shown() { return shown }, get moved() { return moved }, get left() { return left }, wake: () => awake = 2, renderer: r, scene: s, camera: cam }
  return api
}

const BLACK = new T.Color(0), WHITE = new T.Color('#fff'), HOT = new T.Color('#ff5a26'), COLD = new T.Color('#3d9bff'), BELT = .965
const warmth = t => t < 21 ? '#7cc4ff' : t > 24.5 ? '#ff9a5c' : '#dfeaf2'

/** The light of a photo studio: long soft boxes over a dark room. They give the paint its lines. */
function studio(r) {
  const s = new T.Scene(); s.background = new T.Color('#050506')
  const box = (w, h, x, y, z, k, col = '#ffffff') => { const m = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshBasicMaterial({ color: new T.Color(col).multiplyScalar(k), side: T.DoubleSide })); m.position.set(x, y, z); m.lookAt(0, .5, 0); s.add(m) }
  box(1.6, 11, 3.6, 5.2, 0, 7); box(1.0, 11, -3.8, 5.0, 0, 5); box(7, 1.2, 0, 4.6, -6, 5); box(6, 1.6, 0, 4.2, 7, 4); box(12, 3.2, 9, 1.9, -5, 2.5); box(12, 3.2, -9, 1.9, 3, 2.0); box(3, 3, 0, 8, 0, 1.6)
  const wall = new T.Mesh(new T.SphereGeometry(14, 32, 16), new T.MeshBasicMaterial({ color: '#15171a', side: T.BackSide })); s.add(wall)
  const p = new T.PMREMGenerator(r), t = p.fromScene(s, .015).texture; p.dispose(); return t
}

/** The floor's soft mirror image, fading away from the car. */
function shine() {
  const m = new Reflector(new T.CircleGeometry(7, 48), { textureWidth: 1024, textureHeight: 1024, clipBias: .002, shader: {
    name: 'Shine', uniforms: { color: { value: null }, tDiffuse: { value: null }, textureMatrix: { value: null } },
    vertexShader: 'uniform mat4 textureMatrix; varying vec4 vUv; varying vec2 vAt; void main(){ vUv=textureMatrix*vec4(position,1.); vAt=position.xy; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.); }',
    fragmentShader: `uniform sampler2D tDiffuse; varying vec4 vUv; varying vec2 vAt;
      void main(){ vec2 u=vUv.xy/vUv.w; vec3 c=vec3(0.); float n=0.; for(int i=-3;i<=3;i++)for(int j=-3;j<=3;j++){ float w=exp(-float(i*i+j*j)*.16); c+=min(texture2D(tDiffuse,u+vec2(float(i)*.003,float(j)*.0062)).rgb,vec3(3.))*w; n+=w; }
        float d=length(vAt*vec2(1.,.72)); gl_FragColor=vec4(c/n*.11*(1.-smoothstep(1.,4.2,d)),1.);
#include <tonemapping_fragment>
#include <colorspace_fragment>
}` } })
  m.material.transparent = true; m.material.blending = T.AdditiveBlending; m.material.depthWrite = false; m.rotation.x = -Math.PI / 2; m.position.y = .002; m.renderOrder = 1
  return m
}

/** The dark patch where the car keeps the light off the floor. */
function contact() {
  const k = document.createElement('canvas'); k.width = 256; k.height = 512; const q = k.getContext('2d'); q.filter = 'blur(18px)'; q.fillStyle = 'rgba(0,0,0,.85)'; q.beginPath(); q.roundRect(58, 44, 140, 424, 46); q.fill()
  q.filter = 'blur(7px)'; q.fillStyle = 'rgba(0,0,0,.9)'; for (const [x, y] of [[62, 104], [172, 104], [62, 372], [172, 372]]) q.fillRect(x, y, 22, 50)
  const m = new T.Mesh(new T.PlaneGeometry(2.9, 5.8), new T.MeshBasicMaterial({ map: new T.CanvasTexture(k), transparent: true, depthWrite: false })); m.rotation.x = -Math.PI / 2; m.position.y = .004; m.renderOrder = 2; return m
}

/** Lane lines that run by while the car drives. */
function lines() {
  const k = document.createElement('canvas'); k.width = 8; k.height = 256; const q = k.getContext('2d'); q.fillStyle = '#fff'; q.fillRect(0, 0, 8, 110)
  const g = new T.Group(), tex = new T.CanvasTexture(k); tex.wrapT = T.RepeatWrapping; tex.repeat.y = 7; tex.anisotropy = 8
  const f = document.createElement('canvas'); f.width = 4; f.height = 256; const w = f.getContext('2d'), l = w.createLinearGradient(0, 0, 0, 256); l.addColorStop(0, '#000'); l.addColorStop(.35, '#fff'); l.addColorStop(.65, '#fff'); l.addColorStop(1, '#000'); w.fillStyle = l; w.fillRect(0, 0, 4, 256)
  const mat = new T.MeshBasicMaterial({ map: tex, alphaMap: new T.CanvasTexture(f), transparent: true, opacity: 0, depthWrite: false, color: '#aab2b8' })
  for (const x of [-1.75, 1.75]) { const m = new T.Mesh(new T.PlaneGeometry(.11, 28), mat); m.rotation.x = -Math.PI / 2; m.position.set(x, .006, 0); m.renderOrder = 2; g.add(m) }
  g.userData.go = (dist, speed, dt) => { const to = speed > 0 ? .8 : 0, was = mat.opacity; mat.opacity += Math.max(-dt, Math.min(dt, to - mat.opacity)); g.visible = mat.opacity > 0; tex.offset.y = dist / 4 % 1; return was !== mat.opacity }
  return g
}

// ====================================================================== the model's parts

function build(m, s) {
  const root = new T.Group(); s.add(root); root.add(m); m.updateMatrixWorld(true)
  let b = new T.Box3().setFromObject(m); const z = b.getSize(V(0, 0, 0)); m.scale.multiplyScalar(4.76 / Math.max(z.x, z.y, z.z)); m.updateMatrixWorld(true)
  b = new T.Box3().setFromObject(m); const mid = b.getCenter(V(0, 0, 0)); m.position.sub(V(mid.x, b.min.y, mid.z)); m.updateMatrixWorld(true)
  const nodes = re => { const a = []; m.traverse(o => { if (!o.isMesh && re.test(o.name)) a.push(o) }); return a }
  const meshes = re => { const a = []; root.traverse(o => { if (o.isMesh && re.test(o.parent.name)) a.push(o) }); return a }
  const own = (re, edit) => meshes(re).map(o => { o.material = o.material.clone(); edit(o.material); return o.material })
  const hinge = (x, y, z, objs, parent = root) => { const p = new T.Group(); root.add(p); p.position.set(x, y, z); p.updateMatrixWorld(true); if (parent !== root) parent.attach(p); objs.forEach(o => p.attach(o)); return p }
  nodes(/^INT_AIRBAGS|^Int_Airbag/).forEach(o => o.visible = false)

  /** Takes loose pieces out of the meshes under [re]: [which] gets a piece's bounds and names the group it belongs to. */
  const lift = (re, which) => {
    const out = {}
    for (const o of meshes(re)) {
      const g = o.geometry, p = g.attributes.position, ix = g.index, n = p.count, par = new Int32Array(n), W = new Float32Array(n * 3), q = V(0, 0, 0), same = new Map()
      const top = a => { while (par[a] !== a) a = par[a] = par[par[a]]; return a }
      for (let i = 0; i < n; i++) { q.fromBufferAttribute(p, i).applyMatrix4(o.matrixWorld).toArray(W, i * 3); const k = `${Math.round(q.x * 1e3)},${Math.round(q.y * 1e3)},${Math.round(q.z * 1e3)}`; const e = same.get(k); par[i] = e ?? i; if (e === undefined) same.set(k, i) }
      for (let i = 0; i < ix.count; i += 3) { const a = top(ix.getX(i)); par[top(ix.getX(i + 1))] = a; par[top(ix.getX(i + 2))] = top(a) }
      const bits = new Map()
      for (let i = 0; i < ix.count; i += 3) { const k = top(ix.getX(i)); let e = bits.get(k); if (!e) bits.set(k, e = { box: new T.Box3(), tri: [] }); for (let j = 0; j < 3; j++) { const a = ix.getX(i + j); e.tri.push(a); e.box.expandByPoint(q.fromArray(W, a * 3)) } }
      const stay = [], go = {}
      for (const e of bits.values()) { const k = which(e.box.min, e.box.max, o); (k ? go[k] ??= [] : stay).push(e.tri) }
      for (const [k, tris] of Object.entries(go)) { const h = new T.BufferGeometry(); for (const a in g.attributes) h.setAttribute(a, g.attributes[a]); h.setIndex(tris.flat()); const x = new T.Mesh(h, o.material); x.name = k; o.parent.add(x); x.position.copy(o.position); x.quaternion.copy(o.quaternion); x.scale.copy(o.scale); x.updateMatrixWorld(true); (out[k] ??= []).push(x) }
      if (Object.keys(go).length) { const h = g.clone(); h.setIndex(stay.flat()); o.geometry = h }
    }
    return out
  }

  // Doors with their glass. In the model FL is the left one; mirrored below, that is the driver's side.
  const door = {}, glass = {}, mirrors = []
  for (const [k, w, x, z] of [['FL', 'Driver', -.83, -1.0], ['FR', 'Passenger', .83, -1.0], ['RL', 'RearRight', -.83, .13], ['RR', 'RearLeft', .83, .13]]) {
    const d = door[w] = hinge(x, .5, z, nodes(new RegExp(`^(EXT_DOOR_${k}|INT_DOOR_${k})(_\\d+)?$`))); d.userData = { out: k[1] === 'L' ? -1 : 1, part: { door: w } }
    glass[w] = []; d.traverse(o => { if (!o.isMesh && /#Windows/.test(o.name)) glass[w].push(o) })
    if (k[0] === 'F') { const o = lift(new RegExp(`^Ext_Door_${k}#(Material_Atlas|Glass_Clear)`), (lo, hi) => lo.y > .93 && Math.max(-lo.x, hi.x) > .95 ? 'mirror' : null); const f = hinge(x * 1.02, 1, -.86, o.mirror ?? [], d); f.userData = { in: k[1] === 'L' ? 1 : -1, part: { mirrors: 1 } }; mirrors.push(f) }
  }
  const boot = hinge(0, 1.12, 1.47, nodes(/^(EXT_TRUNK_LID|INT_TRUNK_LID)(_\d+)?$/)); boot.userData.part = { boot: 1 }
  const roof = hinge(0, 0, 0, nodes(/^Ext_Sun_Roof#/)); roof.userData.part = { roof: 1 }
  const wheels = ['FL', 'FR', 'RL', 'RR'].map(k => { const o = nodes(new RegExp(`^GMS_18_${k}_`)); const q = new T.Box3(); o.forEach(x => q.expandByObject(x)); const e = q.getCenter(V(0, 0, 0)); return hinge(e.x, e.y, e.z, o) })

  // The front seats: cushion and backrest apart, so they slide and lean.
  const loose = lift(/^Int_Seats_SCB#/, (lo, hi) => { const x = (lo.x + hi.x) / 2; return hi.z < .45 && Math.abs(x) > .1 ? (x < 0 ? 'Driver' : 'Passenger') + ((lo.y + hi.y) / 2 > .6 ? 'Back' : 'Base') : null })
  // Posts of the headrests and the plastic at the seats' sides belong to them too.
  for (const [k, l] of Object.entries(lift(/^Int#Material_Atlas/, (lo, hi) => { const x = (lo.x + hi.x) / 2, a = Math.abs(x); return a > .12 && a < .62 && lo.z > -.58 && hi.z < .36 && hi.x - lo.x < .5 && lo.y > .3 && hi.y < 1.12 && (lo.y > .9 || hi.y < .62 && Math.max(-lo.x, hi.x) < .64) ? (x < 0 ? 'Driver' : 'Passenger') + (lo.y > .9 ? 'Back' : 'Base') : null }))) (loose[k] ??= []).push(...l)
  const seat = {}
  for (const w of ['Driver', 'Passenger']) { const q = seat[w] = hinge(0, 0, 0, loose[w + 'Base']), k = hinge(0, .47, .06, loose[w + 'Back'], q); q.userData = { back: k, part: { seat: w } } }

  // The two wipers lie at the foot of the windscreen and turn over its slope.
  const near = (lo, hi, l) => l.some(a => [lo.x, lo.y, lo.z, hi.x, hi.y, hi.z].every((n, i) => Math.abs(n - a[i]) < .022))
  const A = [[-.15, .94, -1.28, .41, 1, -1.17], [.39, .99, -1.18, .5, 1.01, -1.12], [.23, .97, -1.21, .71, 1, -1.05], [.23, .97, -1.2, .7, .99, -1.05], [-.14, .92, -1.27, -.13, .95, -1.25]], B = [[-.65, .93, -1.2, -.17, 1.01, -1.16], [-.19, .99, -1.21, -.08, 1.02, -1.18], [-.42, .97, -1.21, .21, 1.01, -1.14], [-.41, .97, -1.2, .2, .99, -1.15], [-.64, .91, -1.19, -.62, .94, -1.17]]
  const arms = lift(/^Ext_Body#Material_Atlas/, (lo, hi) => near(lo, hi, A) ? 'a' : near(lo, hi, B) ? 'b' : null)
  const wipers = [hinge(-.135, .94, -1.26, arms.a ?? []), hinge(-.63, .935, -1.18, arms.b ?? [])]; wipers.forEach((w, i) => w.userData = { axis: V(0, .892, -.452).normalize(), reach: i ? 1.55 : 1.45, part: { wipers: 1 } })

  // Right-hand drive: the whole car is mirrored.
  root.scale.x = -1; root.updateMatrixWorld(true)

  // ------------------------------------------------------------------ surfaces
  const done = new Set()
  root.traverse(o => { if (!o.isMesh) return; const n = o.material.name; o.castShadow = !/glass|window/i.test(n); o.receiveShadow = true
    if (done.has(o.material)) return; done.add(o.material)
    if (/Gris_Franela|car_?paint/i.test(n)) { const p = o.material; p.map = null; p.color.set('#b4b8bc'); p.metalness = .7; p.roughness = .34; p.clearcoat = 1; p.clearcoatRoughness = .04; p.envMapIntensity = 1.15; p.needsUpdate = true } })
  // Silver trim instead of the model's red, as in the infotainment's pictures.
  const grey = new Map()
  for (const o of done) if (/^Stitching_Red/.test(o.name)) o.color.set('#7b8187'); else if (/^Material_Atlas/.test(o.name) && !/Taillight/.test(o.name) && o.map?.image) {
    if (!grey.has(o.map.source)) { const i = o.map.image, k = document.createElement('canvas'); k.width = i.width; k.height = i.height; const g = k.getContext('2d'); g.filter = 'grayscale(1)'; g.drawImage(i, 0, 0); grey.set(o.map.source, k) }
    const t = o.map.clone(); t.source = new T.TextureSource(grey.get(o.map.source)); t.needsUpdate = true; o.map = t
  }
  const belt = new T.Plane(V(0, 1, 0), -BELT)
  for (const w in glass) for (const n of glass[w]) {
    n.userData.shut = n.position.clone(); n.userData.part = { window: w }
    const at = n.parent.worldToLocal(n.getWorldPosition(V(0, 0, 0))), under = n.parent.worldToLocal(n.getWorldPosition(V(0, 0, 0)).add(V(0, -1, 0))); n.userData.down = under.sub(at)
    n.traverse(q => { if (q.isMesh) { q.castShadow = false; q.material = pane(/^Ext/.test(n.name) ? .5 : 0); q.material.clippingPlanes = [belt] } })
  }
  for (const o of meshes(/^Ext_Window_|^Ext_Sun_Roof#Windows/)) o.material = pane(/Tinted|Sun_Roof|Roof/.test(o.parent.name) ? .72 : .34)
  meshes(/^Ext_Headlight#/).forEach(o => o.parent.userData.part = { lights: 1 })

  // Makers' marks off; a plain cap on the steering wheel and a blank plate over the console print.
  const cut = (re, lo, hi) => { for (const o of meshes(re)) { const g = o.geometry = o.geometry.clone(), i = g.index, p = g.attributes.position, keep = [], q = V(0, 0, 0), k = new T.Box3(V(...lo), V(...hi)); for (let a = 0; a < i.count; a += 3) { const t = [0, 1, 2].map(j => i.getX(a + j)); if (!t.every(n => k.containsPoint(q.fromBufferAttribute(p, n).applyMatrix4(o.matrixWorld)))) keep.push(...t) } g.setIndex(keep) } }
  cut(/^Ext_Door_F[LR]#Material_Atlas/, [.84, .728, -.995], [.92, .78, -.87]); cut(/^Ext_Door_F[LR]#Material_Atlas/, [-.92, .728, -.995], [-.84, .78, -.87]); cut(/^Int_SW#Material_Atlas/, [.312, .888, -.5], [.388, .95, -.455])
  const plate = new T.Mesh(new T.PlaneGeometry(.05, .032), new T.MeshStandardMaterial({ color: '#17181a', roughness: .6 })); plate.position.set(.352, .8125, -.4335); plate.lookAt(.352, 1.4825, .3065); s.add(plate)
  const cap = new T.Mesh(new T.CylinderGeometry(.034, .034, .004, 48), new T.MeshStandardMaterial({ color: '#202225', roughness: .55 })); cap.position.set(.3505, .921, -.4665); cap.quaternion.setFromUnitVectors(V(0, 1, 0), V(0, .49, .872)); s.add(cap)

  // ------------------------------------------------------------------ lamps
  const lamp = (x, y, z, tx, tz, angle, reach, color = '#fff1d8') => { const l = new T.SpotLight(color, 0, reach, angle, .9, 1.4); l.position.set(x, y, z); l.target.position.set(tx, 0, tz); s.add(l, l.target); return l }
  const soft = halo(), glowAt = (x, y, z, size, color) => { const p = new T.Sprite(new T.SpriteMaterial({ map: soft, color, blending: T.AdditiveBlending, depthWrite: false, transparent: true })); p.scale.setScalar(size); p.position.set(x, y, z); p.visible = false; s.add(p); return p }, both = (f, ...a) => [-1, 1].map(q => f(q * a[0], ...a.slice(1)))
  // A lamp's glow sits on the body: the spot is found by looking at the car from outside.
  const look = new T.Raycaster(), onto = (x, y, dir, size, color) => { look.set(V(x, y, dir * 6), V(0, 0, -dir)); const h = look.intersectObject(root, true).find(q => q.object.visible)?.point; return glowAt(x, y, (h?.z ?? dir * 2.2) + dir * .035, size, color) }
  const glow = { low: both(onto, .62, .685, -1, .5, '#fff4dc'), high: both(onto, .50, .675, -1, .72, '#ffffff'), fog: both(onto, .70, .37, -1, .34, '#fff0cf'), turn: [...both(onto, .74, .705, -1, .36, '#ff8a1c'), ...both(onto, .72, .86, 1, .42, '#ff8a1c'), ...both(glowAt, .99, 1.03, -.93, .16, '#ff8a1c')], back: both(onto, .52, .87, 1, .36, '#f3f7ff'), rearFog: onto(.60, .83, 1, .6, '#ff2a1a') }
  const lamps = { low: [-1, 1].map(q => lamp(q * .68, .68, -2.2, q * .85, -5.2, .52, 13)), high: [-1, 1].map(q => lamp(q * .5, .7, -2.25, q * .45, -9, .4, 22, '#ffffff')), fog: [-1, 1].map(q => lamp(q * .74, .36, -2.2, q * 1.5, -3.6, .75, 5)) }
  const day = own(/^Ext_Headlight#Glow_DRL/, x => { x.emissive.set('#fff6e6'); x.emissiveMap = null }), tail = own(/^Ext_(Taillight|Trunk_Lid_Light)#Glow_Red/, x => { x.emissive.set('#ff1b10'); x.emissiveMap = null }), amber = own(/^Ext_Headlight#Reflector_Orange/, x => { x.emissive.set('#ff7a10'); x.emissiveMap = null })
  const rearFog = new T.MeshStandardMaterial({ emissive: '#ff1b10' })

  // ------------------------------------------------------------------ inside
  const pads = {}; for (const w of ['Driver', 'Passenger']) { pads[w] = []; seat[w].traverse(o => { if (o.isMesh && /Perforated/.test(o.material.name)) { o.material = o.material.clone(); pads[w].push(o.material) } }) }
  const mood = own(/#Ambilight/, x => { x.emissiveMap = null; x.color.set('#1a1c1e') })
  const moodLamps = [[.62, .72, -.5], [-.62, .72, -.5], [0, .62, -.42], [0, .5, .5]].map(p => { const l = new T.PointLight(0xffffff, 0, 1.6, 1.6); l.position.set(...p); s.add(l); return l })
  const dome = new T.PointLight('#ffe9c8', 0, 3, 1.5); dome.position.set(0, 1.22, -.2); s.add(dome)
  const wheel = own(/^Int_SW#Leather/, x => { x.emissive.set('#ff6a1c'); x.emissiveMap = null; x.emissiveIntensity = 0 })
  const flows = [], stream = (kind, side, pts, color, at, size = .0028, on) => { const geo = new T.TubeGeometry(new T.CatmullRomCurve3(pts.map(p => p.isVector3 ? p : V(...p))), 48, size, 6); const o = new T.Mesh(geo, new T.MeshBasicMaterial({ color, transparent: true, opacity: kind === 'heat' || kind === 'cool' ? .85 : .34, blending: T.AdditiveBlending, toneMapped: false, depthWrite: false })); o.visible = false; (on ?? s).attach(o); flows.push({ kind, side, mesh: o, at: (at * 7.31) % 1, count: geo.index.count, n: flows.length }) }
  for (const [x, y, z] of [[.075, .853, -.58], [.665, .915, -.6], [-.07, .848, -.56], [-.665, .915, -.6]]) for (let i = 0; i < 7; i++) {
    const u = (i - 3) / 3, side = x > 0 ? 'Driver' : 'Passenger', q = Math.sign(x), aim = q * .36
    stream('face', side, [[x + u * .05, y, z], [x + (aim - x) * .25 + u * .07, y + .05 + .012 * (i % 3), z + .16], [x + (aim - x) * .55 + u * .1, y + .1 + .02 * (i % 3), z + .33], [x + (aim - x) * .8 + u * .13, y + .11 + .03 * (i % 2), z + .5]], '#9fd8ff', i * .37 + x)
  }
  for (const q of [-1, 1]) for (let i = 0; i < 8; i++) { const u = (i - 3.5) / 3.5; stream('feet', q > 0 ? 'Driver' : 'Passenger', [[q * .37 + u * .13, .56, -.62], [q * .37 + u * .16, .42, -.66], [q * .37 + u * .18, .28, -.62], [q * .37 + u * .2, .22, -.45]], '#9fd8ff', i * .29) }
  for (let i = 0; i < 15; i++) { const u = (i - 7) / 7; stream('ice', 'Driver', [[u * .5, .945, -.98], [u * .56, 1.03, -.9], [u * .55, 1.15, -.71], [u * .52, 1.27, -.5]], '#ffb27a', i * .41) }
  const ray = new T.Raycaster(), up = V(0, 1, 0)
  for (const w of ['Driver', 'Passenger']) { const q = w === 'Driver' ? 1 : -1; let n = 0
    const spots = []; for (let a = 0; a < 5; a++) for (let b = 0; b < 4; b++) spots.push([V(q * .36 + (a - 2) * .075, 1.0, -.42 + b * .1), V(0, -1, 0)]); for (let a = 0; a < 5; a++) for (let b = 0; b < 5; b++) spots.push([V(q * .36 + (a - 2) * .075, .6 + b * .085, -.5), V(0, 0, 1)])
    for (const [from, dir] of spots) { ray.set(from, dir); const hit = ray.intersectObject(seat[w], true)[0]; if (!hit) continue; const p = hit.point, d = dir.y ? V(0, 1, 0) : V(0, .45, -1).normalize(); n++; for (const [kind, col] of [['heat', '#ff7a3c'], ['cool', '#4aaaff']]) stream(kind, w, [p, p.clone().addScaledVector(d, .045).add(V(.006 * (n % 3 - 1), 0, 0)), p.clone().addScaledVector(d, .09).addScaledVector(up, .01)], col, n * .31, .0034, dir.y ? seat[w] : seat[w].userData.back) } }
  flows.filter(f => f.kind === 'heat' || f.kind === 'cool').forEach((f, i) => f.n = Math.floor(i / 2) % 3)
  // The rear window's heating wires
  const wires = new T.Group(); s.add(wires)
  for (let i = 0; i < 8; i++) { const p = []; for (let j = 0; j <= 14; j++) { ray.set(V((j / 7 - 1) * (.42 + i * .012), 1.29 - i * .034, 3), V(0, 0, -1)); const h = ray.intersectObjects(meshes(/^Ext_Window_Rear_Windshield/), true)[0]; if (h) p.push(h.point.add(V(0, .004, .006))) } if (p.length > 3) wires.add(new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3(p), 30, .0022, 5), new T.MeshBasicMaterial({ color: '#ff8a4a', toneMapped: false }))) }
  wires.visible = false

  // ------------------------------------------------------------------ the car's own displays
  const faces = []
  const screen = (re, w, h) => { const k = document.createElement('canvas'); k.width = w; k.height = h; const t = new T.CanvasTexture(k); t.colorSpace = T.SRGBColorSpace; t.flipY = false; t.wrapS = T.RepeatWrapping; t.repeat.x = -1; t.offset.x = 1; t.anisotropy = 8; faces.push(t); for (const o of meshes(re)) o.material = new T.MeshBasicMaterial({ map: t, toneMapped: false }); return draw => { const g = k.getContext('2d'); g.fillStyle = '#0b0d0e'; g.fillRect(0, 0, w, h); draw(g, w, h); t.needsUpdate = true } }
  const speedo = screen(/^Int#IP_Screen_Welcome/, 1024, 384), middle = screen(/^Int#IP_Screen_\d/, 1280, 640)
  const put = (g, t, x, y, f, c = '#f3f5f6', a = 'center') => { g.font = f; g.fillStyle = c; g.textAlign = a; g.fillText(t, x, y) }
  const screens = (v, left) => {
    const n = (k, d) => v[k] ?? d
    speedo((g, w, h) => { put(g, String(n('Speed', 0)), w / 2, h / 2 + 46, '500 170px Geist, sans-serif'); put(g, 'km/h', w / 2, h / 2 + 104, '34px Geist, sans-serif', '#a2a9b0'); 'PRND'.split('').forEach((x, i) => put(g, x, w / 2 - 330 + i * 46, h / 2 + 14, '500 40px Geist, sans-serif', i === n('Gear', 0) ? '#fff' : '#4a5157')); put(g, `${Math.round(n('Fuel', 78))}%`, w / 2 + 300, h / 2 + 14, '500 40px Geist, sans-serif') })
    middle((g, w, h) => { const on = n('ClimateOn', 1); put(g, `${n('TempPassenger', 22)}°`, left ? w - 250 : 250, 360, '300 150px Geist, sans-serif', on ? '#f3f5f6' : '#4a5157'); put(g, `${n('TempDriver', 22)}°`, left ? 250 : w - 250, 360, '300 150px Geist, sans-serif', on ? '#f3f5f6' : '#4a5157'); put(g, on ? `Fan ${n('Fan', 0)}` : 'Air off', w / 2, 340, '46px Geist, sans-serif', '#a2a9b0'); put(g, `${n('Outside', 30)}° outside`, w / 2, 590, '38px Geist, sans-serif', '#a2a9b0') })
  }
  return { root, door, glass, boot, roof, mirrors, wheels, seat, wipers, lamps, glow, day, tail, amber, rearFog, mood, moodLamps, dome, faces, wheel, pads, flows, wires, screens }
}
const pane = opacity => new T.MeshPhysicalMaterial({ color: '#0d1417', transparent: true, opacity, roughness: .03, metalness: 0, envMapIntensity: 1.5, side: T.DoubleSide, depthWrite: false })
function halo() { const c = document.createElement('canvas'); c.width = c.height = 128; const g = c.getContext('2d'), q = g.createRadialGradient(64, 64, 2, 64, 64, 64); q.addColorStop(0, 'rgba(255,255,255,1)'); q.addColorStop(.16, 'rgba(255,255,255,.7)'); q.addColorStop(.45, 'rgba(255,255,255,.14)'); q.addColorStop(1, 'rgba(255,255,255,0)'); g.fillStyle = q; g.fillRect(0, 0, 128, 128); return new T.CanvasTexture(c) }
