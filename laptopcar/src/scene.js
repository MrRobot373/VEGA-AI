// The 3D car: every control moves the real part of the model. Metres; the front looks to -z, the driver sits at +x.
import * as T from 'three'
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js'
import { MeshoptDecoder } from 'three/addons/libs/meshopt_decoder.module.js'
import { OrbitControls } from 'three/addons/controls/OrbitControls.js'
import { Reflector } from 'three/addons/objects/Reflector.js'
import { V, BELT_GAP, lifter, pane, display, fittings, halo } from './rig.js'
import { buildAny, known } from './any.js'
import { openings, people, mist, shower } from './panels.js'

const ease = t => t * t * (3 - 2 * t)
// Where the camera goes to show something: position, what it looks at, lens angle.
const VIEWS = {
  car: [[4.7, 1.55, -4.6], [0, .62, -.05], 27], driver: [[4.3, 1.45, -2.3], [.2, .82, .1], 27], passenger: [[-4.3, 1.45, -2.3], [-.2, .82, .1], 27],
  doors: [[4.4, 3.4, -4.3], [0, .55, .1], 33], top: [[1.1, 6.9, -2.4], [0, .4, .1], 32], rear: [[3.7, 1.9, 5.1], [0, .8, .3], 29], front: [[2.9, 1.3, -6.2], [0, .5, -1.0], 27],
  bonnet: [[2.05, 2.95, -4.75], [-.02, .93, -1.58], 25], fuel: [[-3.7, 1.62, 3.7], [-.8, .86, 1.12], 19], glove: [[-.33, 1.02, .22], [-.435, .665, -.68], 54], people: [[0, 5.3, 2.3], [0, .5, .12], 25],
  wipers: [[1.5, 2.35, -4.2], [0, 1.0, -.75], 25], mirrors: [[3.0, 1.75, -4.6], [.1, .9, -.7], 25],
  cabin: [[-.16, 1.18, .42], [.2, .9, -.65], 62], seat: [[-.5, 1.3, -.62], [.36, .66, .12], 58], seat2: [[.5, 1.3, -.62], [-.36, .66, .12], 58],
}
export const ELECTRIC = 'gms-se-ev-b'
const INSIDE = new Set(['cabin', 'seat', 'seat2', 'glove'])
/** The car without its roof, from above: who sits where. */
const OPEN = [new T.Plane(V(0, -1, 0), 100)]

/** model(id): the bytes of a car; lengths: how long each really is, in millimetres. */
/** A red glow for each wheel whose tyre is low: front left, front right, rear left, rear right. */
function flats(world) { const soft = halo(); return [[-1, -1.36], [1, -1.36], [-1, 1.36], [1, 1.36]].map(([q, z]) => { const p = new T.Sprite(new T.SpriteMaterial({ map: soft, color: '#ff3b2e', blending: T.AdditiveBlending, depthWrite: false, transparent: true })); p.scale.setScalar(.95); p.position.set(q * 1.02, .33, z); p.visible = false; world.add(p); return p }) }

export async function makeCar(canvas, { model, lengths, first, panel = 0 }) {
  const r = new T.WebGLRenderer({ canvas, antialias: true, powerPreference: 'high-performance' })
  r.setPixelRatio(Math.min(devicePixelRatio, 1.75)); r.toneMapping = T.ACESFilmicToneMapping; r.toneMappingExposure = 1.0
  r.clippingPlanes = OPEN // always there, or every material would be made anew when the roof comes off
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
  const rain = shower(); s.add(rain)

  await MeshoptDecoder.ready
  // Every car is built 4.76 m long with its driver on the right (+x); [world] gives it its real size and, for a screen
  // with the driver on the left, mirrors it.
  let world = null, c = null, K = 1, shownCar = null, wanted = null
  async function load(id) {
    if (id === wanted) return
    wanted = id
    const read = n => new GLTFLoader().setMeshoptDecoder(MeshoptDecoder).parseAsync(model(n), '')
    // The electric GMS SE of Gem IVI has the body of the petrol one, with parts of its own.
    const [g, engine] = await Promise.all([read(id === ELECTRIC ? 'gms-se-pet' : id), known(id) ? null : read(id === ELECTRIC ? 'electric' : 'engine')])
    if (id !== wanted) return // another one was chosen meanwhile
    const old = world; world = new T.Group(); s.add(world)
    c = known(id) ? buildAny(id, g, world) : build(g.scene, world, engine?.scene)
    Object.assign(c, fittings(world, c.root, c))
    c.crew = people(world); c.flat = flats(world)
    const all = []; c.root.traverse(o => { if (o.isMesh && o.visible) all.push(o) }); const screen = all.find(o => /^Ext_Window_(Front_)?Windshield|Windscreen/i.test(o.parent.name) && !/Rear/i.test(o.parent.name)), rear = all.find(o => c.rear(o))
    c.mistFront = screen ? mist(screen) : () => {}; c.mistRear = rear ? mist(rear, true) : () => {}
    if (old) { s.remove(old); old.traverse(o => { o.geometry?.dispose(); for (const m of [o.material].flat()) if (m) { for (const t of Object.values(m)) if (t?.isTexture) t.dispose(); m.dispose() } }) }
    // Looked at when clicked: the outside and the parts that react, not the seats and the dashboard.
    c.root.traverse(o => { if (!o.isMesh) return; let part = !!o.userData.part; o.traverseAncestors(p => part ||= !!p.userData.part); if (part || !/^Int|Seat|Leather/.test(o.parent.name)) o.layers.enable(1) })
    for (const p of world.children) if (p.userData.part) p.traverse(o => o.isMesh && o.layers.enable(1))
    K = lengths[id] / 4760; shownCar = id; dash = ''; side(left, true); if (Object.keys(v).length) set({}, true); awake = 2; shadows = true
  }
  let left = false
  /** The model's part for a place in the car: mirrored, the rear doors change sides. */
  const place4 = w => left ? { RearLeft: 'RearRight', RearRight: 'RearLeft' }[w] ?? w : w
  function side(l, again) { if (l === left && !again) return; left = l; world.scale.set(l ? -K : K, K, K); c.belts.forEach(([plane, y]) => plane.constant = -y * K); c.faces.forEach(t => { t.repeat.x = l ? 1 : -1; t.offset.x = l ? 0 : 1 }); (c.letters ?? []).forEach(o => { o.userData.x ??= o.scale.x; o.scale.x = l ? -o.userData.x : o.userData.x }); trip = null; dim = 0; moved = false; place(spot(shown)); set({}, true) }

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
    move('boot', num('Boot'), 1.9); move('hood', num('Frunk'), 1.7); move('flap', num('ChargePort'), .9); move('roof', num('Sunroof'), 2.6); move('mirrors', num('MirrorsFolded'), 1.6)
    move('bonnet', num('Bonnet'), 1.9); move('fuel', num('FuelFlap'), .9); move('glove', num('Glovebox'), 1.1); move('mistF', num('MistFront') / 100, 2); move('mistR', num('MistRear') / 100, 2)
    move('plug', num('PluggedIn') ? 1 : 0, 2.2)
    c.crew.set(v, left)
    for (const w of ['Driver', 'Passenger']) { move('slide' + w, num('Slide' + w, 50) / 100, 3); move('back' + w, (num('Backrest' + w) + 40) / 100, 5); move('height' + w, num('Height' + w, 30) / 100, 2.5) }
    if (instantly) for (const p of Object.values(parts)) p.at = p.to
    awake = 2; shadows = true
  }

  function pose(dt) {
    let busy = false
    for (const p of Object.values(parts)) if (p.at !== p.to) { const d = dt / p.secs; p.at = Math.abs(p.to - p.at) <= d ? p.to : p.at + Math.sign(p.to - p.at) * d; busy = shadows = true }
    const at = id => parts[id]?.at ?? 0
    for (const w of ['Driver', 'Passenger', 'RearLeft', 'RearRight']) { c.swing(w, ease(at('door' + w))); c.glass(w, at('window' + w)) }
    c.boot(ease(at('boot'))); c.hood(ease(at('hood'))); c.flap(ease(at('flap'))); c.roof(ease(at('roof'))); c.fold(ease(at('mirrors')))
    c.bonnet?.(ease(at('bonnet'))); c.fuel?.(ease(at('fuel'))); c.glovebox?.(ease(at('glove'))); c.mistFront(at('mistF')); c.mistRear(at('mistR'))
    // The charge port's ring: white when open, blue with a cable that waits, green and breathing while it charges.
    c.plug?.(ease(at('plug'))); if (c.port) { const full = num('PluggedIn') && num('Fuel') >= num('ChargeLimit', 90) - .1; c.port(num('Charging') || full ? '#35e27c' : num('PluggedIn') ? '#3f8dff' : '#ffffff', num('Charging') ? .85 + .3 * Math.sin(time * 2.4) : .95); if (num('Charging')) busy = true }
    if (rain.userData.fall(dt, INSIDE.has(shown) ? 0 : num('Rain'))) busy = true
    for (const w of ['Driver', 'Passenger']) c.place(w, (.5 - at('slide' + w)) * .24, T.MathUtils.degToRad(at('back' + w) * 100 - 40), (at('height' + w) - .3) * .07)

    // wipers: a wipe that has begun is always finished
    const wet = num('Rain'), mode = num('WiperMode') === 1 && wet > 1 ? wet : num('WiperMode'), period = [1.5, 1.5, 1.5, .85][mode], going = mode >= 2 || wipes > 0
    if (going || wipePhase > 0) { const was = wipePhase; wipePhase += dt / period; if (wipePhase >= 1) { if (wipes > 0) wipes--; wipePhase = mode >= 2 || wipes > 0 ? wipePhase % 1 : 0 } busy = true; if (was === 0 && wipePhase === 0) wipePhase = 1e-4 }
    const sweep = (1 - Math.cos(wipePhase * 2 * Math.PI)) / 2
    c.wipe(sweep, going || wipePhase > 0); c.settle()

    // lamps
    const h = num('Headlights'), speed = num('Speed'), gear = num('Gear'), beams = h === 3 || h === 2 && speed > 0 || num('HighBeam') === 1, small = h > 0 || beams
    lockFlash = Math.max(0, lockFlash - dt)
    const both = num('Hazard') === 1, turn = num('TurnSignal'), lit = time % .75 < .4, blink = both ? lit : lockFlash > 0 && lockFlash % .55 > .22
    // The turn signals of one side: the car's left is at -x, or at +x once it is mirrored for a driver on the left.
    const mine = i => turn > 0 && lit && (i % 2 === 1) === (turn === 2) !== left
    c.lamps.low.forEach(l => l.intensity = beams ? 26 : 0); c.lamps.high.forEach(l => l.intensity = num('HighBeam') ? 90 : 0); c.lamps.fog.forEach(l => l.intensity = num('FogFront') ? 7 : 0)
    c.glow.low.forEach(x => x.visible = beams); c.glow.high.forEach(x => x.visible = num('HighBeam') === 1); c.glow.fog.forEach(x => x.visible = num('FogFront') === 1)
    c.glow.rearFog.visible = num('FogRear') === 1; c.glow.turn.forEach((x, i) => x.visible = (blink || mine(i)) && (i < 4 || at('mirrors') < .3)); c.glow.back.forEach(x => x.visible = gear === 1)
    c.day.forEach(m => m.emissiveIntensity = small ? beams ? 5 : 2.6 : 0); c.tail.forEach(m => m.emissiveIntensity = small ? 2.4 : .12); c.amber.forEach(m => m.emissiveIntensity = blink ? 5 : 0); 
    if (both || turn || lockFlash) busy = true
    ;[['TyreFrontLeft', 'TyreFrontRight'], ['TyreRearLeft', 'TyreRearRight']].forEach((p, i) => p.forEach((n, j) => { const g = c.flat[i * 2 + (left ? 1 - j : j)], low = num(n, 3) < 2.4; g.visible = low; if (low) { g.material.opacity = .55 + .35 * Math.sin(time * 5); busy = true } }))

    // inside: mood light, air, seats, steering wheel
    const mood = num('MoodOn') ? new T.Color(num('MoodRed') / 255, num('MoodGreen') / 255, num('MoodBlue') / 255).convertSRGBToLinear() : null
    // The doors may have a colour of their own, and the colours may wander: [i] tells the light strips apart.
    const doors = mood && num('MoodTwo') ? new T.Color(num('MoodDoorsRed') / 255, num('MoodDoorsGreen') / 255, num('MoodDoorsBlue') / 255).convertSRGBToLinear() : mood, flow = !!mood && num('MoodFlow') === 1
    const tint = (i, door) => flow ? new T.Color().setHSL((time * .04 + i * .13) % 1, .85, .55) : door ? doors : mood
    c.mood.forEach((m, i) => { m.emissive.copy(tint(i, m.userData.door) ?? BLACK); m.emissiveIntensity = mood ? 7 : 0 }); c.moodLamps.forEach((l, i) => { l.intensity = mood ? .55 : 0; if (mood) l.color.copy(tint(i, i < 2)) }); if (flow) busy = true
    for (const w in c.pads) { const h = num('Heat' + w), k = num('Cool' + w); const q = [0, .3, .55, .82][Math.max(h, k)]; c.pads[w].forEach(m => { m.color.copy(m.userData.own).lerp(h ? HOT : COLD, q); if (c.dark) { m.emissive.copy(h ? HOT : COLD); m.emissiveIntensity = q * .045; m.emissiveMap = null } }) }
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
    if (speed > 0) { const d = speed / 3.6 * dt * (gear === 1 ? -1 : 1); dist += d; c.spin(-dist / (c.radius * K)); busy = true }
    road.userData.go(dist, speed, dt) && (busy = true)
    const say = [speed, gear, num('TempDriver', 22), num('TempPassenger', 22), num('Fan'), Math.round(num('Fuel', 78)), num('Outside', 30), num('ClimateOn', 1), left].join()
    if (say !== dash) { dash = say; c.screens(v, left); busy = true }
    return busy
  }

  // ------------------------------------------------------------------ camera
  let shown = 'car', trip = null, dim = 0
  const spot = name => { let [p, t, f] = VIEWS[name]; const free = (canvas.clientWidth - (canvas.clientWidth > 900 ? panel : 0)) / canvas.clientHeight, k = INSIDE.has(name) ? 1 : Math.min(2, Math.max(.95, 1.66 / free)); if (INSIDE.has(name)) { p = p.map((x, i) => x + c.gap[i] * (i ? 1 : .5) + (name === 'cabin' ? c.view[i] : 0)); t = t.map((x, i) => x + c.gap[i] * (i ? 1 : .5)) } p = p.map(x => x * K); t = t.map(x => x * K); if (left) { p[0] = -p[0]; t[0] = -t[0] } return { p: V(...t).add(V(...p).sub(V(...t)).multiplyScalar(k)), t: V(...t), f } }
  function view(name, instantly = false) {
    if (name === shown && !trip && !moved) return
    const to = spot(name), cut = INSIDE.has(name) !== INSIDE.has(shown)
    moved = false; shown = name; awake = 2; shadows = true
    orbit.minDistance = INSIDE.has(name) ? .1 : 2; orbit.maxDistance = INSIDE.has(name) ? 1.4 : 14
    if (instantly) { place(to); trip = null; dim = 0 } else trip = { a: 0, cut, to, from: { p: cam.position.clone(), t: orbit.target.clone(), f: cam.fov } }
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
  function pick(x, y) {
    const q = canvas.getBoundingClientRect(); ray.setFromCamera(new T.Vector2((x - q.left) / q.width * 2 - 1, 1 - (y - q.top) / q.height * 2), cam)
    for (const hit of ray.intersectObject(world, true)) {
      let o = hit.object; if (!o.visible || o.material.clippingPlanes?.some(p => p.distanceToPoint(hit.point) < 0)) continue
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
    mirror.visible = level < 2 && !INSIDE.has(shown); OPEN[0].constant = shown === 'people' && !trip ? 1.30 : 100; r.render(s, cam)
    spare(performance.now())
    return true
  }
  await load(first)
  size()
  const api = { set, side, load, view, step, size, pick, get dim() { return dim }, get shown() { return shown }, get moved() { return moved }, get left() { return left }, get car() { return shownCar }, get found() { return { ...c.found, wires: c.wireCount } }, wake: () => awake = 2, renderer: r, scene: s, camera: cam }
  return api
}

const BLACK = new T.Color(0), HOT = new T.Color('#ff5a26'), COLD = new T.Color('#3d9bff')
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

function build(m, s, engine) {
  const root = new T.Group(); s.add(root); root.add(m); m.updateMatrixWorld(true)
  let b = new T.Box3().setFromObject(m); const z = b.getSize(V(0, 0, 0)); m.scale.multiplyScalar(4.76 / Math.max(z.x, z.y, z.z)); m.updateMatrixWorld(true)
  b = new T.Box3().setFromObject(m); const mid = b.getCenter(V(0, 0, 0)); m.position.sub(V(mid.x, b.min.y, mid.z)); m.updateMatrixWorld(true)
  const nodes = re => { const a = []; m.traverse(o => { if (!o.isMesh && re.test(o.name)) a.push(o) }); return a }
  const meshes = re => { const a = []; root.traverse(o => { if (o.isMesh && re.test(o.parent.name)) a.push(o) }); return a }
  const own = (re, edit) => meshes(re).map(o => { o.material = o.material.clone(); edit(o.material, o); return o.material })
  const hinge = (x, y, z, objs, parent = root) => { const p = new T.Group(); root.add(p); p.position.set(x, y, z); p.updateMatrixWorld(true); if (parent !== root) parent.attach(p); objs.forEach(o => p.attach(o)); return p }
  nodes(/^INT_AIRBAGS|^Int_Airbag/).forEach(o => o.visible = false)

  const take = lifter(), lift = (re, which) => take(meshes(re), which)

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
  const BELT = .965, belt = new T.Plane(V(0, 1, 0), -BELT)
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

  // Bonnet, fuel flap and glovebox, in the frame of the finished car.
  root.updateMatrixWorld(true)
  const open = openings(s, re => meshes(re), (at, objs) => { const p = new T.Group(); s.add(p); p.position.copy(at); p.updateMatrixWorld(true); objs.forEach(o => p.attach(o)); return p }, engine)

  const day = own(/^Ext_Headlight#Glow_DRL/, x => { x.emissive.set('#fff6e6'); x.emissiveMap = null }), tail = own(/^Ext_(Taillight|Trunk_Lid_Light)#Glow_Red/, x => { x.emissive.set('#ff1b10'); x.emissiveMap = null }), amber = own(/^Ext_Headlight#Reflector_Orange/, x => { x.emissive.set('#ff7a10'); x.emissiveMap = null })

  // ------------------------------------------------------------------ inside
  const pads = {}; for (const w of ['Driver', 'Passenger']) { pads[w] = []; seat[w].traverse(o => { if (o.isMesh && /Perforated/.test(o.material.name)) { o.material = o.material.clone(); o.material.userData.own = o.material.color.clone(); pads[w].push(o.material) } }) }
  const mood = own(/#Ambilight/, (x, o) => { x.emissiveMap = null; x.color.set('#1a1c1e'); x.userData.door = /Door/i.test(o.parent.name) })
  const wheel = own(/^Int_SW#Leather/, x => { x.emissive.set('#ff6a1c'); x.emissiveMap = null; x.emissiveIntensity = 0 })
  // ------------------------------------------------------------------ the car's own displays
  const faces = [], screens = [[/^Int#IP_Screen_Welcome/, 'cluster', 1024 / 384], [/^Int#IP_Screen_\d/, 'middle', 2]].map(([re, kind, ratio]) => { const d = display(kind, ratio, true); for (const o of meshes(re)) o.material = d.material; faces.push(d.texture); return d })
  const still = () => {}
  return {
    root, faces, day, tail, amber, mood, wheel, pads, seat, belts: [[belt, BELT]], radius: .327, gap: [0, 0, 0], view: [0, 0, 0], mirror: [.99, 1.03, -.93],
    where: { low: [.62, .685], high: [.50, .675], fog: [.70, .37], turn: [.74, .705], tail: [.72, .86], back: [.52, .87] },
    rear: o => /^Ext_Window_Rear_Windshield/.test(o.parent.name), seatHit: w => [seat[w]],
    swing(w, p) { door[w].rotation.y = door[w].userData.out * p * 1.12 }, glass(w, p) { for (const n of glass[w]) n.position.copy(n.userData.shut).addScaledVector(n.userData.down, p * .42) },
    boot(p) { boot.rotation.x = -p * 1.2 }, hood: still, flap: still, ...open, roof(p) { roof.position.set(0, .034 * Math.min(1, p * 4), .56 * p) },
    letters: open.letters, fold(p) { for (const m of mirrors) m.rotation.y = m.userData.in * p * 1.1 }, place(w, slide, lean, up = 0) { seat[w].position.z = slide; seat[w].position.y = up; seat[w].userData.back.rotation.x = lean },
    wipe(p) { for (const w of wipers) w.quaternion.setFromAxisAngle(w.userData.axis, -w.userData.reach * p) }, spin(a) { wheels.forEach(w => w.rotation.x = a) }, settle: still,
    screens(v, left) { screens.forEach(d => d.draw({ ...v, cluster: 1 }, left)) },
  }
}
