// What both rigs share: taking loose pieces out of a mesh, panes, displays, lamps, air and seat streams.
import * as T from 'three'

export const V = (x, y, z) => new T.Vector3(x, y, z)
export const BELT_GAP = .012

const parts = o => {
  const g = o.geometry, p = g.attributes.position, ix = g.index, n = p.count, par = new Int32Array(n), W = new Float32Array(n * 3), q = V(0, 0, 0), same = new Map()
  const top = a => { while (par[a] !== a) a = par[a] = par[par[a]]; return a }
  for (let i = 0; i < n; i++) { q.fromBufferAttribute(p, i).applyMatrix4(o.matrixWorld).toArray(W, i * 3); const k = `${Math.round(q.x * 1e3)},${Math.round(q.y * 1e3)},${Math.round(q.z * 1e3)}`, e = same.get(k); par[i] = e ?? i; if (e === undefined) same.set(k, i) }
  for (let i = 0; i < ix.count; i += 3) { const a = top(ix.getX(i)); par[top(ix.getX(i + 1))] = a; par[top(ix.getX(i + 2))] = top(a) }
  const bits = new Map()
  for (let i = 0; i < ix.count; i += 3) { const k = top(ix.getX(i)); let e = bits.get(k); if (!e) bits.set(k, e = { box: new T.Box3(), tri: [] }); for (let j = 0; j < 3; j++) { const a = ix.getX(i + j); e.tri.push(a); e.box.expandByPoint(q.fromArray(W, a * 3)) } }
  return [...bits.values()]
}

/** Takes loose pieces out of [meshes]: [which] gets a piece's bounds and names the group it belongs to. */
export const lifter = () => (meshes, which) => {
  const out = {}
  for (const o of meshes) {
    if (!o.geometry.index) continue
    const g = o.geometry, stay = [], go = {}
    for (const e of parts(o)) { const k = which(e.box.min, e.box.max, o); (k ? go[k] ??= [] : stay).push(e.tri) }
    for (const [k, tris] of Object.entries(go)) { const h = new T.BufferGeometry(); for (const a in g.attributes) h.setAttribute(a, g.attributes[a]); h.setIndex(tris.flat()); const x = new T.Mesh(h, o.material); x.name = k; o.parent.add(x); x.position.copy(o.position); x.quaternion.copy(o.quaternion); x.scale.copy(o.scale); x.updateMatrixWorld(true); (out[k] ??= []).push(x) }
    if (Object.keys(go).length) { const h = g.clone(); h.setIndex(stay.flat()); o.geometry = h; if (!stay.length) o.visible = false }
  }
  return out
}
lifter.pieces = o => o.geometry.index ? parts(o).map(e => [e.box.min, e.box.max]) : []

/**
 * Looks along an axis at [meshes]: hit(from, dir, which, test) gives the nearest point, on a mesh [which] accepts and where
 * [test] holds. Much faster than a general ray for the hundreds of questions asked while a car is being built.
 */
export function looker(meshes) {
  const list = meshes.filter(o => o.geometry.index).map(o => {
    const p = o.geometry.attributes.position, ix = o.geometry.index.array, m = o.matrixWorld.elements, W = new Float32Array(p.count * 3), lo = [1e9, 1e9, 1e9], hi = [-1e9, -1e9, -1e9]
    for (let i = 0; i < p.count; i++) { const x = p.getX(i), y = p.getY(i), z = p.getZ(i); for (let j = 0; j < 3; j++) W[i * 3 + j] = m[j] * x + m[j + 4] * y + m[j + 8] * z + m[j + 12] }
    for (const i of ix) for (let j = 0; j < 3; j++) { const v = W[i * 3 + j]; if (v < lo[j]) lo[j] = v; if (v > hi[j]) hi[j] = v }
    return { o, ix, W, lo, hi }
  })
  return (from, dir, which, test) => {
    const f = from.toArray(), d = dir.toArray(), a = d.findIndex(x => x), u = (a + 1) % 3, v = (a + 2) % 3, s = Math.sign(d[a]), pu = f[u], pv = f[v]; let best = Infinity, found = null
    for (const { o, ix, W, lo, hi } of list) {
      if (pu < lo[u] || pu > hi[u] || pv < lo[v] || pv > hi[v] || which && !which(o)) continue
      for (let i = 0; i < ix.length; i += 3) {
        const A = ix[i] * 3, B = ix[i + 1] * 3, C = ix[i + 2] * 3, au = W[A + u] - pu, bu = W[B + u] - pu, cu = W[C + u] - pu
        if (au > 0 && bu > 0 && cu > 0 || au < 0 && bu < 0 && cu < 0) continue
        const av = W[A + v] - pv, bv = W[B + v] - pv, cv = W[C + v] - pv; if (av > 0 && bv > 0 && cv > 0 || av < 0 && bv < 0 && cv < 0) continue
        const wa = bu * cv - cu * bv, wb = cu * av - au * cv, wc = au * bv - bu * av, w = wa + wb + wc; if (!w || wa / w < 0 || wb / w < 0 || wc / w < 0) continue
        const at = (wa * W[A + a] + wb * W[B + a] + wc * W[C + a]) / w, far = (at - f[a]) * s; if (far <= 0 || far >= best) continue
        const q = V(0, 0, 0); q.setComponent(a, at); q.setComponent(u, pu); q.setComponent(v, pv); if (test && !test(q)) continue
        best = far; found = { point: q, object: o }
      }
    }
    return found
  }
}

export const pane = opacity => { const m = new T.MeshPhysicalMaterial({ color: '#0d1417', transparent: true, opacity, roughness: .03, metalness: 0, envMapIntensity: 1.5, side: T.DoubleSide, depthWrite: false }); m.userData.pane = true; return m }

/** A round glow for lamps. */
export function halo() { const c = document.createElement('canvas'); c.width = c.height = 128; const g = c.getContext('2d'), q = g.createRadialGradient(64, 64, 2, 64, 64, 64); q.addColorStop(0, 'rgba(255,255,255,1)'); q.addColorStop(.16, 'rgba(255,255,255,.7)'); q.addColorStop(.45, 'rgba(255,255,255,.14)'); q.addColorStop(1, 'rgba(255,255,255,0)'); g.fillStyle = q; g.fillRect(0, 0, 128, 128); return new T.CanvasTexture(c) }

/** One of the car's own displays: 'cluster' behind the wheel, 'middle' on the dashboard. [ratio]: width to height. */
export function display(kind, ratio, mesh = false) {
  const k = document.createElement('canvas'); k.width = 1024; k.height = Math.round(1024 / ratio); const t = new T.CanvasTexture(k); t.colorSpace = T.SRGBColorSpace; if (mesh) t.flipY = false; t.wrapS = T.RepeatWrapping; t.repeat.x = -1; t.offset.x = 1; t.anisotropy = 8
  const put = (g, s, x, y, f, c = '#f3f5f6') => { g.font = f + ' Geist, sans-serif'; g.fillStyle = c; g.textAlign = 'center'; g.fillText(s, x, y) }
  return { texture: t, material: new T.MeshBasicMaterial({ map: t, toneMapped: false }), draw(v, left) {
    const g = k.getContext('2d'), w = k.width, h = k.height, n = (a, d) => v[a] ?? d; g.fillStyle = '#0b0d0e'; g.fillRect(0, 0, w, h)
    if (kind === 'cluster') {
      put(g, String(n('Speed', 0)), w / 2, h / 2 + 46, '500 170px'); put(g, 'km/h', w / 2, h / 2 + 104, '34px', '#a2a9b0')
      'PRND'.split('').forEach((x, i) => put(g, x, w / 2 - 330 + i * 46, h / 2 + 14, '500 40px', i === n('Gear', 0) ? '#fff' : '#4a5157')); put(g, `${Math.round(n('Fuel', 78))}%`, w / 2 + 300, h / 2 + 14, '500 40px')
    } else {
      const on = n('ClimateOn', 1), c = on ? '#f3f5f6' : '#4a5157', y = h * .56, solo = !v.cluster && ratio < 1.75
      put(g, `${n('TempPassenger', 22)}°`, left ? w * .8 : w * .2, y, '300 120px', c); put(g, `${n('TempDriver', 22)}°`, left ? w * .2 : w * .8, y, '300 120px', c); put(g, on ? `Fan ${n('Fan', 0)}` : 'Air off', w / 2, y - 8, '38px', '#a2a9b0')
      if (solo) { put(g, `${n('Speed', 0)} km/h`, w / 2, h * .24, '500 54px'); put(g, 'PRND'[n('Gear', 0)], w * .2, h * .24, '500 54px') }
      put(g, `${n('Outside', 30)}° outside`, w / 2, h * .92, '32px', '#a2a9b0')
    }
    t.needsUpdate = true
  } }
}

/**
 * Lamps, mood and cabin light, air, seat streams and the rear window's wires. In the frame of a car whose driver sits at +x.
 * o.gap: how far this car's steering wheel is from the GMS SE PET's, for whose cabin the numbers are;
 * o.where: lamp positions [x, y]; o.seatHit(w): meshes a seat consists of; o.rear(mesh): is it the rear window.
 */
export function fittings(s, root, o) {
  const [gx, gy, gz] = o.gap, G = p => [p[0] + Math.sign(p[0]) * gx * Math.min(1, Math.abs(p[0]) / .35), p[1] + gy, p[2] + gz]
  const lamp = (x, y, z, tx, tz, angle, reach, color = '#fff1d8') => { const l = new T.SpotLight(color, 0, reach, angle, .9, 1.4); l.position.set(x, y, z); l.target.position.set(tx, 0, tz); s.add(l, l.target); return l }
  const soft = halo(), glowAt = (x, y, z, size, color) => { const p = new T.Sprite(new T.SpriteMaterial({ map: soft, color, blending: T.AdditiveBlending, depthWrite: false, transparent: true })); p.scale.setScalar(size); p.position.set(x, y, z); p.visible = false; s.add(p); return p }
  // A lamp's glow sits on the body: the spot is found by looking at the car from outside.
  const seen = []; root.traverseVisible(q => { if (q.isMesh) seen.push(q) })
  const look = looker(seen), onto = (x, y, dir, size, color) => { const h = look(V(x, y, dir * 6), V(0, 0, -dir))?.point; return glowAt(x, y, (h?.z ?? dir * 2.2) + dir * .035, size, color) }, both = (f, ...a) => [-1, 1].map(q => f(q * a[0], ...a.slice(1)))
  const w = o.where, mz = o.mirror ?? [1, 1.03 + gy * .8, -.9 + gz]
  const glow = { low: both(onto, ...w.low, -1, .5, '#fff4dc'), high: both(onto, ...w.high, -1, .72, '#ffffff'), fog: both(onto, ...w.fog, -1, .34, '#fff0cf'), turn: [...both(onto, ...w.turn, -1, .36, '#ff8a1c'), ...both(onto, ...w.tail, 1, .42, '#ff8a1c'), ...both(glowAt, ...mz, .16, '#ff8a1c')], back: both(onto, ...w.back, 1, .36, '#f3f7ff'), rearFog: onto(w.tail[0] - .1, w.tail[1] - .03, 1, .6, '#ff2a1a') }
  const lamps = { low: [-1, 1].map(q => lamp(q * .68, w.low[1], -2.2, q * .85, -5.2, .52, 13)), high: [-1, 1].map(q => lamp(q * .5, w.high[1], -2.25, q * .45, -9, .4, 22, '#ffffff')), fog: [-1, 1].map(q => lamp(q * .74, .36, -2.2, q * 1.5, -3.6, .75, 5)) }
  const point = (p, reach, fall, color = 0xffffff) => { const l = new T.PointLight(color, 0, reach, fall); l.position.set(...G(p)); s.add(l); return l }
  const moodLamps = [[.62, .72, -.5], [-.62, .72, -.5], [0, .62, -.42], [0, .5, .5]].map(p => point(p, 1.6, 1.6)), dome = point([0, 1.22, -.2], 3, 1.5, '#ffe9c8')

  const flows = [], stream = (kind, side, pts, color, at, size = .0028, on) => { const geo = new T.TubeGeometry(new T.CatmullRomCurve3(pts.map(p => p.isVector3 ? p : V(...G(p)))), 48, size, 6); const m = new T.Mesh(geo, new T.MeshBasicMaterial({ color, transparent: true, opacity: kind === 'heat' || kind === 'cool' ? .85 : .34, blending: T.AdditiveBlending, toneMapped: false, depthWrite: false })); m.visible = false; (on ?? s).attach(m); flows.push({ kind, side, mesh: m, at: (at * 7.31) % 1, count: geo.index.count, n: flows.length }) }
  for (const [x, y, z] of [[.075, .853, -.58], [.665, .915, -.6], [-.07, .848, -.56], [-.665, .915, -.6]]) for (let i = 0; i < 7; i++) {
    const u = (i - 3) / 3, side = x > 0 ? 'Driver' : 'Passenger', aim = Math.sign(x) * .36
    stream('face', side, [[x + u * .05, y, z], [x + (aim - x) * .25 + u * .07, y + .05 + .012 * (i % 3), z + .16], [x + (aim - x) * .55 + u * .1, y + .1 + .02 * (i % 3), z + .33], [x + (aim - x) * .8 + u * .13, y + .11 + .03 * (i % 2), z + .5]], '#9fd8ff', i * .37 + x)
  }
  for (const q of [-1, 1]) for (let i = 0; i < 8; i++) { const u = (i - 3.5) / 3.5; stream('feet', q > 0 ? 'Driver' : 'Passenger', [[q * .37 + u * .13, .56, -.62], [q * .37 + u * .16, .42, -.66], [q * .37 + u * .18, .28, -.62], [q * .37 + u * .2, .22, -.45]], '#9fd8ff', i * .29) }
  for (let i = 0; i < 15; i++) { const u = (i - 7) / 7; stream('ice', 'Driver', [[u * .5, .945, -.98], [u * .56, 1.03, -.9], [u * .55, 1.15, -.71], [u * .52, 1.27, -.5]], '#ffb27a', i * .41) }
  const up = V(0, 1, 0)
  for (const who of ['Driver', 'Passenger']) { const q = who === 'Driver' ? 1 : -1, back = o.seat[who].userData.back, meshes = new Set(); o.seatHit(who).forEach(q => q.traverse(e => meshes.add(e))); let n = 0
    const spots = []; for (let a = 0; a < 5; a++) for (let b = 0; b < 4; b++) spots.push([V(...G([q * .36 + (a - 2) * .075, 1.0, -.42 + b * .1])), V(0, -1, 0)]); for (let a = 0; a < 5; a++) for (let b = 0; b < 5; b++) spots.push([V(...G([q * .36 + (a - 2) * .075, .6 + b * .085, -.5])), V(0, 0, 1)])
    for (const [from, dir] of spots) { const hit = look(from, dir, q => meshes.has(q), p => dir.y ? p.y < .8 + gy && p.y > .35 + gy : p.z > -.2 + gz && p.z < .5 + gz); if (!hit) continue; const p = hit.point, d = dir.y ? V(0, 1, 0) : V(0, .45, -1).normalize(); n++; for (const [kind, col] of [['heat', '#ff7a3c'], ['cool', '#4aaaff']]) stream(kind, who, [p, p.clone().addScaledVector(d, .045).add(V(.006 * (n % 3 - 1), 0, 0)), p.clone().addScaledVector(d, .09).addScaledVector(up, .01)], col, n * .31, .0034, dir.y ? o.seat[who] : back) } }
  flows.filter(f => f.kind === 'heat' || f.kind === 'cool').forEach((f, i) => f.n = Math.floor(i / 2) % 3)

  // The rear window's heating wires: from its lower to its upper edge, found by looking from behind.
  const wires = new T.Group(); s.add(wires); 
  const on = (x, y) => { const h = look(V(x, y, 4), V(0, 0, -1), o.rear); return h && h.point.z > .9 ? h.point : null }
  let lo = .8, hi = 1.9; while (lo < 1.9 && !on(0, lo)) lo += .01; while (hi > lo && !on(0, hi)) hi -= .01
  if (hi - lo > .15) for (let i = 0; i < 8; i++) { const p = [], y = hi - .04 - (hi - lo - .08) * i / 7; for (let j = 0; j <= 14; j++) { const h = on((j / 7 - 1) * (.42 + i * .012), y); if (h) p.push(h.add(V(0, .004, .006))) } if (p.length > 3) wires.add(new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3(p), 30, .0022, 5), new T.MeshBasicMaterial({ color: '#ff8a4a', toneMapped: false }))) }
  wires.visible = false
  return { glow, lamps, moodLamps, dome, flows, wires, wireCount: wires.children.length }
}
