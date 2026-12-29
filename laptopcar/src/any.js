// The rig for the GMS cars other than the SE PET. Doors, boot, front boot, charge flap and sunroof turn on the hinges that
// come with each model (animations named gem_…); windows, mirrors, wheels and seats are found by measuring the model.
import * as T from 'three'
import { V, lifter, looker, pane, display, BELT_GAP } from './rig.js'

// Per car, in metres of a car made 4.76 long, driver on the left (-x), front to -z.
// hub: middle of the steering wheel; axles: z of both axles, r: wheel radius; wide: how far the doors reach out;
// screens: displays as [kind, middle, facing, width, height]; cap: a plain cover where the emblem was, [middle, facing, radius].
const CARS = {
  'gms-se-ev': { glass: /Smoked.automotive.glass/i, hub: [-.426, .83, -.55], axles: [-1.585, 1.32], r: .34, wide: .955, seats: /Seat_Leather|Leather_white|Leather001|movsteer_100/i, screens: [['middle', [0, .8435, -.6465], [0, .226, .974], .335, .222]] },
  'gms-gt-pet': { glass: /Windows/i, inner: /^Int_Door/, hub: [-.352, .877, -.527], axles: [-1.487, 1.293], r: .324, wide: .93, seats: /Seats_/, cap: [[-.352, .8765, -.5275], [0, .492, .87], .026], cap2: [[-.352, .778, -.527], [0, .3, .95], [.052, .03]],
    view: [0, 0, -.2], screens: [['cluster', [-.3525, .8905, -.8135], [0, .089, .996], .236, .092], ['middle', [.014, .811, -.6855], [-.047, .48, .876], .172, .103]] },
  'gms-ht-pet': { glass: /Windows/i, inner: /^Int_Door/, hub: [-.39, 1.021, -.31], axles: [-1.405, 1.515], r: .365, wide: 1.01, seats: /Int_Seats/, cap: [[-.389, 1.0215, -.309], [0, .47, .883], .034], cap2: [[-.389, .905, -.276], [0, .669, .744], [.066, .034]],
    screens: [['cluster', [-.389, 1.05, -.6275], [0, .145, .989], .27, .1], ['middle', [.005, 1.099, -.5275], [-.205, .137, .969], .335, .182]] },
  'gms-sv-ev': { glass: /dark_glass(?!_?\.?001)/i, hub: [-.372, 1.072, -.392], axles: [-1.442, 1.443], r: .394, wide: .97, seats: /seat|leather|hash/i, cap: [[-.372, 1.0705, -.391], [0, .387, .922], .052, '#b9bdc1'], screens: [['cluster', [-.3635, 1.158, -.853], [0, 0, 1], .31, .118], ['middle', [.0265, 1.1085, -.6005], [0, .241, .97], .222, .124]] },
  'gms-sv-hev': { glass: /Tdummy_material_3_012/i, notGlass: /Light|SideMirror/i, hub: [-.36, 1.0, -.46], axles: [-1.436, 1.35], r: .384, wide: .985, seats: /SM_Body/, dark: true, front: /Light_F/, view: [-.06, .04, -.3], screens: [['cluster', [-.37, 1.105, -.7525], [0, .44, .9], .225, .095], ['middle', [.0115, 1.202, -.632], [0, .131, .991], .235, .11]] },
}
export const known = id => id in CARS

export function buildAny(id, gltf, s) {
  const k = CARS[id], m = gltf.scene, root = new T.Group(); s.add(root); root.add(m); m.updateMatrixWorld(true)
  let b = new T.Box3().setFromObject(m); const size = b.getSize(V(0, 0, 0)); m.scale.multiplyScalar(4.76 / Math.max(size.x, size.y, size.z)); m.updateMatrixWorld(true)
  b = new T.Box3().setFromObject(m); const mid = b.getCenter(V(0, 0, 0)); m.position.sub(V(mid.x, b.min.y, mid.z)); m.updateMatrixWorld(true)
  const name = o => { const p = []; for (let q = o; q && q !== m && p.length < 4; q = q.parent) p.push(q.name); return p.join('|') }
  const all = f => { const a = []; root.traverse(o => { if (o.isMesh && f(o)) a.push(o) }); return a }
  const box = o => new T.Box3().setFromObject(o)
  const hinge = (x, y, z, objs, parent = root) => { const p = new T.Group(); root.add(p); p.position.set(x, y, z); p.updateMatrixWorld(true); if (parent !== root) parent.attach(p); objs.forEach(o => p.attach(o)); return p }
  const lift = lifter(root)
  m.traverse(o => { if (/airbag/i.test(o.name)) o.visible = false })

  // ------------------------------------------------------------------ the model's own hinges
  const mixer = new T.AnimationMixer(m), moved = {}
  const own = part => {
    const a = gltf.animations.find(x => x.name === 'gem_' + part); if (!a) return () => {}
    const act = mixer.clipAction(a); act.play(); act.paused = true; mixer.update(0)
    moved[part] = [...new Set(a.tracks.map(t => T.PropertyBinding.findNode(m, T.PropertyBinding.parseTrackName(t.name).nodeName)))].filter(Boolean)
    return p => { act.time = Math.min(.9999, p) * a.duration }
  }
  const swing = { Driver: own('door_fl'), Passenger: own('door_fr'), RearRight: own('door_rl'), RearLeft: own('door_rr') }, boot = own('trunk'), hood = own('hood'), flap = own('charge')
  // One car's roof glass has no track of its own: its front pane is a loose piece that slides back over the rear one.
  const slide = id === 'gms-se-ev' && Object.values(lift(all(o => o.parent.name.startsWith('gem_sunroof')), (lo, hi) => hi.z < .5 ? 'roof' : null)).flat(), top = slide && hinge(0, 1.4, -.3, slide), roof = top ? p => { top.position.set(0, 1.4 + .03 * Math.min(1, p * 5), -.3 + .56 * p); top.rotation.x = .075 * p } : own('sunroof')
  if (top) top.userData.part = { roof: 1 }
  const parts = { door_fl: { door: 'Driver' }, door_fr: { door: 'Passenger' }, door_rl: { door: 'RearRight' }, door_rr: { door: 'RearLeft' }, trunk: { boot: 1 }, hood: { hood: 1 }, charge: { flap: 1 }, sunroof: { roof: 1 } }
  for (const [p, l] of Object.entries(moved)) l.forEach(o => o.userData.part = parts[p])
  mixer.update(0); m.updateMatrixWorld(true)
  const under = p => { const a = []; (moved[p] ?? []).forEach(o => o.traverse(q => { if (q.isMesh) a.push(q) })); return a }

  // ------------------------------------------------------------------ glass
  const isGlass = o => k.glass.test(o.material.name) && !(k.notGlass?.test(name(o)))
  const glass = {}, belts = []
  for (const [p, w] of [['door_fl', 'Driver'], ['door_fr', 'Passenger'], ['door_rl', 'RearRight'], ['door_rr', 'RearLeft']]) {
    glass[w] = []
    for (const o of under(p)) if (isGlass(o)) {
      const q = box(o), h = q.max.y - q.min.y; if (h < .2) continue
      if (glass[w].length) { o.visible = false; continue } // the inner layer of the same window
      const belt = q.min.y + BELT_GAP, at = o.parent.worldToLocal(o.getWorldPosition(V(0, 0, 0))), low = o.parent.worldToLocal(o.getWorldPosition(V(0, 0, 0)).add(V(0, -1, 0)))
      const plane = new T.Plane(V(0, 1, 0), -belt); belts.push([plane, belt])
      o.material = pane(.46); o.material.clippingPlanes = [plane]; o.castShadow = false; o.userData.part = { window: w }
      glass[w].push({ o, shut: o.position.clone(), down: low.sub(at).multiplyScalar(h * .97) })
    }
  }
  const taken = new Set(Object.values(glass).flat().map(g => g.o))
  for (const o of all(o => isGlass(o) && !taken.has(o))) { if (k.inner?.test(o.parent.name)) { o.visible = false; continue } const c = box(o).getCenter(V(0, 0, 0)); o.material = pane(c.z < -.2 ? .3 : .55) }

  // ------------------------------------------------------------------ mirrors, wheels, front seats
  const mirrors = []; let mirrorAt
  for (const [q, p] of [[-1, 'door_fl'], [1, 'door_fr']]) {
    const door = moved[p]?.[0]; let l = all(o => new RegExp(q < 0 ? 'SideMirror_L' : 'SideMirror_R').test(name(o)))
    if (!l.length) l = Object.values(lift(under(p).filter(o => !taken.has(o)), (lo, hi) => Math.max(q * lo.x, q * hi.x) > k.wide + .045 && hi.z - lo.z < .5 && hi.y - lo.y < .4 && lo.y > .75 && hi.z < 0 ? 'x' : null)).flat()
    if (!l.length) continue
    const e = l.reduce((a, o) => a.union(box(o)), new T.Box3()); mirrorAt = [Math.max(-e.min.x, e.max.x) - .03, (e.min.y + e.max.y) / 2 + .02, e.min.z + .02]; const f = hinge(q * (k.wide - .03), 1, e.min.z + .05, l, door ?? root); f.userData = { in: q < 0 ? 1 : -1, part: { mirrors: 1 }, still: f.quaternion.clone() }; mirrors.push(f)
  }
  const wheels = [0, 1, 2, 3].map(i => ({ i, x: i % 2 ? 1 : -1, z: k.axles[i >> 1] }))
  const round = lift(all(o => !/brake|calip|disc|suspens|chassis|Body(?!\w*wheel)|bumper|fender|door|seat|interior|arch/i.test(name(o)) || /wheel|tire|rim|hub_|polySurface/i.test(name(o))), (lo, hi) => {
    const x = (lo.x + hi.x) / 2, y = (lo.y + hi.y) / 2, z = (lo.z + hi.z) / 2; if (Math.abs(x) < .55 || hi.x - lo.x > .5) return null
    const w = wheels.find(w => Math.sign(x) === w.x && Math.hypot(z - w.z, y - k.r) < k.r && hi.z < w.z + k.r + .03 && lo.z > w.z - k.r - .03 && hi.y < 2 * k.r + .04); return w ? 'w' + w.i : null })
  const spinning = wheels.map(w => { const l = round['w' + w.i] ?? []; const e = l.reduce((a, o) => a.union(box(o)), new T.Box3()); return l.length ? hinge(e.getCenter(V(0, 0, 0)).x, k.r, w.z, l) : null }).filter(Boolean)

  const base = k.hub[1] - .38, loose = lift(all(o => k.seats.test(name(o)) && !under('door_fl').includes(o)), (lo, hi) => { const x = (lo.x + hi.x) / 2, a = Math.abs(x), z = (lo.z + hi.z) / 2
    if (a < .14 || hi.x - lo.x > .66 || Math.max(-lo.x, hi.x) > .74 || Math.min(Math.abs(lo.x), Math.abs(hi.x)) < .04 && a < .3 || lo.z < k.hub[2] - .25 || hi.z > k.hub[2] + 1.16 || z < k.hub[2] + .1 || hi.y - lo.y < .05 && hi.z - lo.z < .05 || lo.y > base + .85) return null
    return (x < 0 ? 'Driver' : 'Passenger') + ((lo.y + hi.y) / 2 > base + .22 ? 'Back' : 'Base') })
  const seat = {}
  for (const w of ['Driver', 'Passenger']) { const q = seat[w] = hinge(0, 0, 0, loose[w + 'Base'] ?? []), t = hinge(0, base + .02, k.hub[2] + .55, loose[w + 'Back'] ?? [], q); q.userData = { back: t } }

  // ------------------------------------------------------------------ displays, covers over the emblems, wipers
  const faces = [], screens = (k.screens ?? []).map(([kind, at, n, w, h]) => { const d = display(kind, w / h), p = new T.Mesh(new T.PlaneGeometry(w, h), d.material); p.position.set(...at).addScaledVector(V(...n).normalize(), .0015); p.lookAt(p.position.clone().add(V(...n))); p.name = 'screen'; root.add(p); faces.push(d.texture); return d })
  if (k.cap) { const [at, n, r, col = '#17191b'] = k.cap, c = new T.Mesh(new T.CylinderGeometry(r, r, .006, 48), new T.MeshStandardMaterial({ color: col, roughness: .55 })); c.position.set(...at); c.quaternion.setFromUnitVectors(V(0, 1, 0), V(...n).normalize()); root.add(c) }
  if (k.cap2) { const [at, n, [w, h]] = k.cap2, c = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshStandardMaterial({ color: '#141618', roughness: .5 })); c.position.set(...at).addScaledVector(V(...n).normalize(), .003); c.lookAt(c.position.clone().add(V(...n))); root.add(c) }

  // The windscreen is found by looking from the front; two blades of our own appear while they wipe.
  const look = looker(all(o => isGlass(o) || o.material.userData.pane).filter(o => o.visible)), on = (x, y) => look(V(x, y, -4), V(0, 0, 1), null, p => p.z < k.hub[2])?.point
  let foot = .7; while (foot < 1.5 && !on(-.14, foot)) foot += .01; foot += .025
  const wipers = []
  for (const [x, len] of [[-.13, .6], [-.62, .5]]) {
    const a = on(x, foot), c = on(x, foot + .2), d = on(x + .25, foot); if (!a || !c || !d) continue
    const up = c.clone().sub(a).normalize(), side = d.clone().sub(a).normalize(), n = side.clone().cross(up).normalize(), w = new T.Group(); w.position.copy(a).addScaledVector(n, .014); root.add(w)
    const arm = new T.Mesh(new T.BoxGeometry(len, .012, .012), new T.MeshStandardMaterial({ color: '#0c0d0e', roughness: .7 })); arm.position.x = len / 2; const g = new T.Group(); g.add(arm); w.add(g)
    w.userData = { flat: new T.Quaternion().setFromRotationMatrix(new T.Matrix4().makeBasis(side, n.clone().cross(side), n)), reach: 1.5 }; w.visible = false; wipers.push(w)
  }

  // ------------------------------------------------------------------ lamps: where the model has them
  const lampBox = (f, front) => { const e = new T.Box3(); for (const o of all(f)) for (const [lo, hi] of lifter.pieces(o)) { const c = lo.clone().add(hi).multiplyScalar(.5); if (c.x < -.3 && (front ? c.z < -1.3 : c.z > 1.3) && c.y > .55 && hi.y - lo.y < .5) e.expandByPoint(lo).expandByPoint(hi) } return e }
  const isFront = o => k.front ? k.front.test(name(o)) : /^headlight/.test(o.material.name), isRear = o => /^tail-light/.test(o.material.name)
  const f = lampBox(isFront, true), r = lampBox(isRear, false), fc = f.getCenter(V(0, 0, 0)), rc = r.getCenter(V(0, 0, 0)), fw = f.max.x - f.min.x, rw = Math.min(.5, r.max.x - r.min.x)
  const where = { low: [-fc.x, fc.y], high: [-fc.x - fw * .22, fc.y - .01], turn: [-fc.x + fw * .3, fc.y], fog: [-fc.x * .98, .36 * k.r / .33], tail: [-rc.x, rc.y], back: [Math.max(.36, -rc.x - rw * .3), rc.y] }
  const lit = (g, front) => { const l = []; for (const o of all(g)) { const c = box(o).getCenter(V(0, 0, 0)); if (front ? c.z < -1 : c.z > .8) { o.material = o.material.clone(); o.material.emissive ??= new T.Color(); if (o.material.emissive.getHex() === 0) o.material.emissive.set(front ? '#fff6e6' : '#ff1b10'); if (!front) o.material.emissive.set('#ff1b10'); o.material.emissiveMap = null; if (front) { o.material.color.set('#8d959c'); o.material.metalness = .75; o.material.roughness = .22 } l.push(o.material) } } return l }
  const day = k.front ? [] : lit(isFront, true), tail = lit(isRear, false)
  const mood = all(o => /ambilight/i.test(name(o) + o.material.name)).map(o => { o.material = o.material.clone(); o.material.emissiveMap = null; o.material.map = null; o.material.color.set('#1a1c1e'); return o.material })
  const wheel = []
  all(isFront).forEach(o => o.userData.part = { lights: 1 })

  root.traverse(o => { if (!o.isMesh) return; const g = /glass|window|lens/i.test(o.material.name) || o.material.userData.pane; o.castShadow = !g; o.receiveShadow = true })
  root.scale.x = -1; root.updateMatrixWorld(true)

  const seatMeshes = all(o => !/door/i.test(name(o)) && !o.material.transparent && o.visible)
  return {
    root, belts, faces, where, day, tail, amber: [], mood, wheel, pads: tint(seat, k), radius: k.r, gap: [-k.hub[0] - .3505, k.hub[1] - .921, k.hub[2] + .4665],
    mirror: mirrorAt, dark: !!k.dark, view: k.view ?? [0, 0, 0],
    rear: o => o.material.userData.pane, seatHit: () => seatMeshes,
    swing(w, p) { swing[w](p) }, glass(w, p) { for (const g of glass[w]) g.o.position.copy(g.shut).addScaledVector(g.down, p) },
    boot, hood, flap, roof,
    fold(p) { for (const q of mirrors) q.quaternion.copy(q.userData.still).multiply(new T.Quaternion().setFromAxisAngle(V(0, 1, 0), q.userData.in * p * 1.1)) },
    place(w, slide, lean, up = 0) { seat[w].position.z = slide; seat[w].position.y = up; seat[w].userData.back.rotation.x = lean },
    wipe(p, going) { for (const w of wipers) { w.visible = going; w.quaternion.copy(w.userData.flat); w.children[0].rotation.z = w.userData.reach * p } },
    spin(a) { spinning.forEach(w => w.rotation.x = a) }, settle() { mixer.update(0) },
    screens(v, left) { screens.forEach(d => d.draw(v, left)) }, seat,
    found: { glass: Object.fromEntries(Object.entries(glass).map(([w, l]) => [w, l.length])), mirrors: mirrors.length, wheels: spinning.length, seats: Object.fromEntries(Object.entries(loose).map(([w, l]) => [w, l.length])), wipers: wipers.length, own: Object.keys(moved), mood: mood.length, day: day.length, tail: tail.length, where },
  }
}

/** The front seats' materials, one set per seat, so that each can glow in its own colour. */
function tint(seat) { const pads = {}; for (const w in seat) { pads[w] = []; seat[w].traverse(o => { if (o.isMesh) { o.material = o.material.clone(); o.material.userData.own = o.material.color.clone(); pads[w].push(o.material) } }) } return pads }
