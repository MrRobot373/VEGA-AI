// Parts the model has only as lines in its skin: cut out along those lines so that they open, with something behind them.
// Also the people in the seats, mist on the glass and rain. World frame: driver at +x, front to -z, metres.
import * as T from 'three'
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js'
import { V } from './rig.js'

/** A mesh's triangles in the world, with its corners welded together. */
function skin(o) {
  const p = o.geometry.attributes.position, ix = o.geometry.index, W = [], id = new Int32Array(p.count), same = new Map(), q = V(0, 0, 0)
  for (let i = 0; i < p.count; i++) { q.fromBufferAttribute(p, i).applyMatrix4(o.matrixWorld); const k = `${Math.round(q.x * 2500)},${Math.round(q.y * 2500)},${Math.round(q.z * 2500)}`; let n = same.get(k); if (n === undefined) { n = W.length; same.set(k, n); W.push(q.clone()) } id[i] = n }
  const tri = []; for (let i = 0; i < ix.count; i += 3) tri.push([id[ix.getX(i)], id[ix.getX(i + 1)], id[ix.getX(i + 2)]])
  return { W, tri, mid: t => W[t[0]].clone().add(W[t[1]]).add(W[t[2]]).divideScalar(3), normal: t => W[t[1]].clone().sub(W[t[0]]).cross(W[t[2]].clone().sub(W[t[0]])).normalize() }
}
/** Triangles reached from the one nearest to [at] without crossing an edge sharper than [angle]: a panel up to its groove. */
function flood(s, at, angle) {
  const edges = new Map(), key = (a, b) => a < b ? a * 1e6 + b : b * 1e6 + a, lim = Math.cos(angle), N = s.tri.map(s.normal)
  s.tri.forEach((t, i) => { for (let j = 0; j < 3; j++) { const a = t[j], b = t[(j + 1) % 3]; if (a !== b) { const k = key(a, b); (edges.get(k) ?? edges.set(k, []).get(k)).push(i) } } })
  let best = 0, d = 1e9; s.tri.forEach((t, i) => { const x = s.mid(t).distanceToSquared(at); if (x < d) { d = x; best = i } })
  const got = new Set([best]), todo = [best]
  while (todo.length) { const i = todo.pop(), t = s.tri[i]; for (let j = 0; j < 3; j++) for (const n of edges.get(key(t[j], t[(j + 1) % 3])) ?? []) if (!got.has(n) && (N[n].lengthSq() < .5 || Math.abs(N[i].dot(N[n])) >= lim)) { got.add(n); todo.push(n) } }
  return got
}
/** Moves the triangles [ids] of o into a mesh of their own. */
function split(o, ids) {
  const ix = o.geometry.index, stay = [], go = []; for (let i = 0; i < ix.count; i += 3) (ids.has(i / 3) ? go : stay).push(ix.getX(i), ix.getX(i + 1), ix.getX(i + 2))
  const g = o.geometry.clone(), h = o.geometry.clone(); g.setIndex(stay); h.setIndex(go); o.geometry = g; const n = new T.Mesh(h, o.material); n.castShadow = n.receiveShadow = true; o.parent.add(n); n.position.copy(o.position); n.quaternion.copy(o.quaternion); n.scale.copy(o.scale); n.updateMatrixWorld(true); return n
}
/** The outline of a panel: the longest ring of edges that only one triangle has. */
function rim(o) {
  const s = skin(o), seen = new Map(), nb = new Map()
  for (const t of s.tri) for (let j = 0; j < 3; j++) { const a = t[j], b = t[(j + 1) % 3]; if (a === b) continue; const k = a < b ? a + '_' + b : b + '_' + a; seen.set(k, (seen.get(k) ?? 0) + 1) }
  for (const [k, n] of seen) if (n === 1) { const [a, b] = k.split('_').map(Number); (nb.get(a) ?? nb.set(a, []).get(a)).push(b); (nb.get(b) ?? nb.set(b, []).get(b)).push(a) }
  let best = []; const left = new Set(nb.keys())
  while (left.size) { const ring = [left.values().next().value]; left.delete(ring[0]); for (;;) { const c = nb.get(ring.at(-1)).find(x => left.has(x)); if (c === undefined) break; ring.push(c); left.delete(c) } if (ring.length > best.length) best = ring }
  return best.map(i => s.W[i])
}
/** Walls from an outline through [rings], functions of a point, closed at the end. */
function tub(ring, rings, material) {
  const at = [], ix = [], n = ring.length; for (const f of rings) for (const p of ring) at.push(...f(p).toArray())
  for (let r = 0; r < rings.length - 1; r++) for (let i = 0; i < n; i++) { const a = r * n + i, b = r * n + (i + 1) % n; ix.push(a, b, b + n, a, b + n, a + n) }
  const c = at.length / 3, m = V(0, 0, 0); for (let i = 0; i < n; i++) m.add(rings.at(-1)(ring[i])); at.push(...m.divideScalar(n).toArray()); for (let i = 0; i < n; i++) ix.push((rings.length - 1) * n + i, (rings.length - 1) * n + (i + 1) % n, c)
  const g = new T.BufferGeometry(); g.setAttribute('position', new T.Float32BufferAttribute(at, 3)); g.setIndex(ix); g.computeVertexNormals(); return new T.Mesh(g, material)
}
const paint = (color, roughness = .5, metalness = 0, more = {}) => new T.MeshStandardMaterial({ color, roughness, metalness, side: T.DoubleSide, ...more })
const box = (m, x, y, z, w, h, d, r = .012) => { const o = new T.Mesh(new RoundedBoxGeometry(w, h, d, 3, Math.min(r, w / 2.1, h / 2.1, d / 2.1)), m); o.position.set(x, y, z); o.castShadow = o.receiveShadow = true; return o }
const rod = (m, x, y, z, r, h, seg = 28) => { const o = new T.Mesh(new T.CylinderGeometry(r, r, h, seg), m); o.position.set(x, y, z); return o }
const pipe = (m, r, ...p) => new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3(p.map(q => V(...q))), 28, r, 10), m)

/** Cuts triangles that cross the edges of a box (x and y), so that a lid gets straight edges. Gives back the lid. */
function lidOf(o, [x0, x1, y0, y1], deep) {
  const g = o.geometry, ix = g.index, names = Object.keys(g.attributes), M = o.matrixWorld, q = V(0, 0, 0), stay = [], lid = [], rest = []
  const corner = i => { const c = {}; for (const n of names) { const a = g.attributes[n]; c[n] = Array.from({ length: a.itemSize }, (_, j) => a.getComponent(i, j)) } c.w = q.fromArray(c.position).applyMatrix4(M).toArray(); return c }
  const mix = (a, b, t) => { const c = {}; for (const n in a) c[n] = a[n].map((v, i) => v + (b[n][i] - v) * t); return c }
  const cut = (poly, f) => { const a = [], b = []; poly.forEach((p, i) => { const n = poly[(i + 1) % poly.length], u = f(p.w), v = f(n.w); (u >= 0 ? a : b).push(p); if (u >= 0 !== v >= 0) { const c = mix(p, n, u / (u - v)); a.push(c); b.push(c) } }); return [a, b] }
  for (let i = 0; i < ix.count; i += 3) {
    const n = [0, 1, 2].map(j => ix.getX(i + j)); let poly = n.map(corner); const z = poly.reduce((s, p) => s + p.w[2], 0) / 3
    if (!deep(z) || Math.max(...poly.map(p => p.w[0])) <= x0 || Math.min(...poly.map(p => p.w[0])) >= x1 || Math.max(...poly.map(p => p.w[1])) <= y0 || Math.min(...poly.map(p => p.w[1])) >= y1) { stay.push(...n); continue }
    for (const f of [w => w[0] - x0, w => x1 - w[0], w => w[1] - y0, w => y1 - w[1]]) { const [a, b] = cut(poly, f); if (b.length > 2) rest.push(b); poly = a; if (poly.length < 3) break }
    if (poly.length > 2) lid.push(poly)
  }
  const mesh = polys => { const h = new T.BufferGeometry(), c = polys.flatMap(p => p.slice(2).flatMap((_, i) => [p[0], p[i + 1], p[i + 2]])); for (const n of names) h.setAttribute(n, new T.Float32BufferAttribute(c.flatMap(x => x[n]), g.attributes[n].itemSize)); h.setIndex(c.map((_, i) => i)); const m = new T.Mesh(h, o.material); m.castShadow = m.receiveShadow = true; o.parent.add(m); m.position.copy(o.position); m.quaternion.copy(o.quaternion); m.scale.copy(o.scale); m.updateMatrixWorld(true); return m }
  if (!lid.length) return null
  o.geometry = g.clone(); o.geometry.setIndex(stay); if (rest.length) mesh(rest); return mesh(lid)
}

/** Bonnet with an engine bay, fuel flap and glovebox of the GMS SE PET. s: the car's group, find(re): its meshes, hinge as in the scene. */
export function openings(s, find, hinge) {
  const out = { bonnet() {}, fuel() {}, glovebox() {} }
  const turn = (at, parts, part) => { const p = hinge(at, parts); if (part) p.userData.part = part; return p }
  const body = find(/^Ext_Body#Car_Paint/)[0]; if (!body) return out
  const plast = paint('#1d1f21', .46), satin = paint('#2a2d30', .34), dark = paint('#101214', .8), steel = paint('#aab0b5', .3, 1), rubber = paint('#121314', .6), felt = paint('#17191b', 1), tank = paint('#d6d2ca', .3), lip = paint('#7b8186', .35, .6)
  const bay = new T.Group(); s.add(bay); const own = []

  const bon = split(body, flood(skin(body), V(0, 1, -1.6), .25)), ring = rim(bon)
  if (ring.length > 20) {
    const mz = -1.62, k = (a, b, y) => p => V(p.x * a, y ?? p.y - .004, mz + (p.z - mz) * b)
    bay.add(tub(ring, [k(1, 1), p => V(p.x * .985, p.y - .045, mz + (p.z - mz) * .985), k(.955, .965, .70), k(.90, .95, .42)], dark))
    bay.add(box(satin, 0, .775, -1.66, .66, .13, .46, .035)); for (let i = 0; i < 5; i++) bay.add(box(plast, -.2 + i * .1, .842, -1.66, .022, .012, .34, .005)); bay.add(box(steel, 0, .838, -1.462, .5, .012, .012, .003))
    bay.add(rod(plast, .235, .846, -1.52, .03, .03), rod(paint('#d8a21c', .4), .235, .863, -1.52, .012, .012))
    bay.add(box(plast, .5, .755, -1.8, .27, .15, .3, .022), box(satin, .5, .835, -1.8, .25, .022, .28), pipe(plast, .04, [.42, .8, -1.7], [.34, .8, -1.5], [.18, .79, -1.4]), pipe(plast, .035, [.52, .76, -1.94], [.4, .75, -2.03], [.18, .74, -2.06]))
    bay.add(box(plast, -.5, .745, -1.78, .25, .18, .19), box(paint('#aeb3b8', .5), -.5, .84, -1.78, .235, .012, .175, .004), rod(paint('#b3241c', .35), -.585, .856, -1.84, .018, .03), rod(steel, -.415, .853, -1.84, .014, .024))
    bay.add(box(plast, -.52, .8, -1.5, .17, .1, .24), box(satin, -.52, .853, -1.5, .155, .014, .225), box(tank, .555, .79, -1.46, .15, .13, .17, .045), rod(rubber, .555, .872, -1.46, .032, .034), rod(paint('#2a63c9', .35), -.6, .775, -2.0, .034, .03), box(tank, .4, .845, -1.255, .1, .06, .09), rod(paint('#d8a21c', .38), .4, .885, -1.255, .03, .036))
    for (const q of [-1, 1]) bay.add(rod(satin, q * .565, .84, -1.285, .088, .07), rod(steel, q * .565, .882, -1.285, .036, .02))
    bay.add(pipe(rubber, .021, [-.2, .72, -2.07], [-.3, .76, -1.95], [-.36, .77, -1.8], [-.3, .76, -1.66]), pipe(rubber, .017, [.55, .8, -1.4], [.44, .8, -1.36], [.34, .78, -1.45], [.3, .76, -1.58]), pipe(paint('#8e1d17', .5), .009, [-.585, .87, -1.84], [-.52, .885, -1.7], [-.5, .86, -1.6]), box(plast, 0, .748, -2.085, .92, .035, .055), box(plast, 0, .895, -1.165, 1.16, .05, .075))
    const under = new T.Mesh(bon.geometry, felt); bon.parent.add(under); under.position.copy(bon.position); under.quaternion.copy(bon.quaternion); under.scale.copy(bon.scale); under.updateMatrixWorld(true)
    const lid = turn(V(0, .985, -1.085), [bon, under], { bonnet: 1 }); under.position.y -= .016; under.updateMatrixWorld(true)
    const struts = [-1, 1].map(q => { const o = rod(steel, 0, 0, 0, .007, 1, 12); bay.add(o); o.userData.q = q; return o }), up = V(0, 1, 0)
    out.bonnet = p => { lid.rotation.x = p * .98; bay.visible = p > 0; for (const o of struts) { const q = o.userData.q, a = V(q * .665, .845, -1.42), y = .872 - .985, z = -1.86 + 1.085, c = Math.cos(p * .98), n = Math.sin(p * .98), b = V(q * .64, .985 + y * c - z * n, -1.085 + y * n + z * c), d = b.clone().sub(a); o.position.copy(a).add(b).multiplyScalar(.5); o.scale.y = d.length(); o.quaternion.setFromUnitVectors(up, d.normalize()) } }
    out.bonnet(0)
  }

  // The fuel flap on the left, behind the rear door: outline measured along its groove, [z, y].
  const edge = [[205, 250], [235, 190], [275, 125], [310, 90], [370, 70], [700, 60], [750, 68], [788, 90], [795, 120], [760, 190], [705, 290], [668, 325], [610, 338], [300, 348], [245, 340], [215, 305], [207, 280]].map(([x, y]) => [1.35 - (500 - x) * .0005, .9 + (300 - y) * .0005])
  const inside = (z, y) => { let r = false; for (let i = 0, j = edge.length - 1; i < edge.length; j = i++) { const [a, b] = edge[i], [c, d] = edge[j]; if (b > y !== d > y && z < (c - a) * (y - b) / (d - b) + a) r = !r } return r }
  const k = skin(body), ids = new Set(); k.tri.forEach((t, i) => { const c = k.mid(t); if (c.x < -.7 && inside(c.z, c.y)) ids.add(i) })
  if (ids.size > 10) {
    const flap = split(body, ids), r2 = rim(flap), m = r2.reduce((a, p) => a.add(p), V(0, 0, 0)).divideScalar(r2.length), f = (a, d) => p => V(p.x + d, m.y + (p.y - m.y) * a, m.z + (p.z - m.z) * a), hole = new T.Group(); s.add(hole)
    hole.add(tub(r2, [f(1, .001), f(.985, .012), f(.93, .022), f(.9, .1)], lip), tub(r2, [f(.925, .0215), f(.86, .055), f(.8, .095)], plast)); const cap = rod(satin, m.x + .046, m.y, m.z + .015, .044, .034); cap.rotation.z = Math.PI / 2; hole.add(cap, box(satin, m.x + .022, m.y, m.z + .015, .024, .016, .074, .006))
    const back = new T.Mesh(flap.geometry, plast); flap.parent.add(back); back.position.copy(flap.position); back.quaternion.copy(flap.quaternion); back.scale.copy(flap.scale); back.updateMatrixWorld(true)
    const h = turn(V(m.x - .006, m.y, 1.206), [flap, back], { fuel: 1 }); back.position.x += .005
    out.fuel = p => { h.rotation.y = -p * 1.81; hole.visible = p > 0 }; out.fuel(0)
  }

  const E = [-.654, -.2176, .624, .8155], dash = find(/^Int#Leather_Rough_Black/), lids = dash.map(o => lidOf(o, E, z => z < -.45 && z > -.86)).filter(Boolean)
  if (lids.length) {
    const r3 = rim(lids[0]), low = Math.min(...r3.filter(p => p.y < E[2] + .008).map(p => p.z)), m = r3.reduce((a, p) => a.add(p), V(0, 0, 0)).divideScalar(r3.length), f = (a, d) => p => V(m.x + (p.x - m.x) * a, m.y + (p.y - m.y) * a, p.z - d), inner = new T.Group(); s.add(inner)
    const flock = paint('#3b3e42', .95); inner.add(tub(r3, [f(1, .002), f(.97, .012), f(.955, .03), f(.94, .27)], flock), box(paint('#24405f', .6), -.53, E[2] + .03, low - .11, .18, .022, .14, .004), box(paint('#d2d0c9', .9), -.33, E[2] + .016, low - .11, .15, .004, .12, .001), box(paint('#ffffff', .4, 0, { emissive: '#ffe9c4', emissiveIntensity: 3 }), -.436, E[3] - .008, m.z - .03, .08, .008, .03, .003))
    const lamp = new T.PointLight('#ffe6c0', 0, .7, 1.6); lamp.position.set(-.436, E[3] - .03, low - .06); s.add(lamp)
    const knob = find(/^Int#Material_Atlas/).map(o => lidOf(o, E, z => z < -.45 && z > -.80)).filter(Boolean)
    const pads = lids.map(o => { const n = new T.Mesh(o.geometry, flock); o.parent.add(n); n.position.copy(o.position); n.quaternion.copy(o.quaternion); n.scale.copy(o.scale); n.updateMatrixWorld(true); return n })
    const h = turn(V(0, E[2] + .002, low - .004), [...lids, ...knob, ...pads], { glove: 1 }); pads.forEach(n => n.position.z -= .010); out.glovebox = p => { h.rotation.x = p * .87; inner.visible = p > 0; lamp.intensity = Math.min(1, p * 2) * .5 }; out.glovebox(0)
  }
  own.push(bay); return out
}

/** Plain figures for whoever sits in the car: grey and strapped in, red without a belt, amber for a child or an animal left behind. */
export function people(s) {
  const all = {}, grey = '#8f979e', strap = paint('#14171a', .7)
  const body = (x, y, z, k, col) => { const g = new T.Group(), m = new T.MeshStandardMaterial({ color: col, roughness: .55 }), put = (geo, a, b, c, rx = 0) => { const o = new T.Mesh(geo, m); o.position.set(a, b, c); o.rotation.x = rx; g.add(o); return o }
    put(new T.CapsuleGeometry(.135, .30, 6, 18), 0, .30, .03, .20).scale.x = 1.18; put(new T.SphereGeometry(.098, 24, 18), 0, .655, .10).scale.y = 1.16; put(new T.CapsuleGeometry(.05, .06, 4, 12), 0, .53, .085)
    for (const q of [-1, 1]) { put(new T.CapsuleGeometry(.068, .34, 5, 14), q * .088, .10, -.17, Math.PI / 2 - .10); put(new T.CapsuleGeometry(.05, .30, 5, 12), q * .088, -.09, -.42, .35); put(new T.CapsuleGeometry(.042, .24, 5, 12), q * .19, .30, -.10, .95) }
    g.position.set(x, y, z); g.scale.setScalar(k); g.visible = false; g.userData.m = m; s.add(g); return g }
  const belt = (g, q) => { const o = new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3([V(q * .16, .50, .03), V(q * .07, .42, -.075), V(-q * .06, .27, -.125), V(-q * .16, .12, -.09)]), 24, .013, 6), strap); const l = new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3([V(-q * .16, .12, -.09), V(0, .16, -.17), V(q * .17, .12, -.08)]), 20, .013, 6), strap); g.add(o, l); g.userData.belt = [o, l] }
  for (const [n, x, z] of [['Driver', .36, .05], ['Passenger', -.36, .05], ['RearLeft', -.36, .80], ['RearMiddle', 0, .80], ['RearRight', .36, .80]]) { const g = all[n] = body(x, n[0] === 'R' ? .49 : .50, z, 1, grey); belt(g, x < 0 ? -1 : 1) }
  const child = body(-.36, .50, .78, .62, '#f0a43c'), pet = new T.Group(), fur = new T.MeshStandardMaterial({ color: '#c98a3e', roughness: .8 })
  const bit = (geo, x, y, z, rx = 0, rz = 0) => { const o = new T.Mesh(geo, fur); o.position.set(x, y, z); o.rotation.set(rx, 0, rz); pet.add(o) }
  bit(new T.CapsuleGeometry(.10, .22, 6, 16), 0, .15, .05, .9); bit(new T.SphereGeometry(.085, 20, 16), 0, .33, -.09); bit(new T.CapsuleGeometry(.04, .05, 5, 12), 0, .305, -.175, Math.PI / 2); for (const q of [-1, 1]) { bit(new T.ConeGeometry(.035, .08, 12), q * .055, .42, -.075, 0, -q * .2); bit(new T.CapsuleGeometry(.03, .16, 5, 10), q * .06, .09, -.10) }
  pet.position.set(-.36, .50, .80); pet.visible = false; s.add(pet)
  return { set(v, left) { for (const n in all) { const w = left ? { RearLeft: 'RearRight', RearRight: 'RearLeft' }[n] ?? n : n, g = all[n], sits = v['Seated' + w] === 1, on = v['Belt' + w] !== 0; g.visible = sits && !(n === 'RearLeft' && v.Rider); g.userData.m.color.set(on ? grey : '#e0382c'); g.userData.m.emissive.set(on ? '#000000' : '#5a0d08'); g.userData.belt.forEach(b => b.visible = on) } child.visible = v.Rider === 1; pet.visible = v.Rider === 2 } }
}

/** Mist on a pane of glass, clearing from its lower edge up (or along the heating wires). */
export function mist(o, wires) {
  const b = new T.Box3().setFromObject(o), m = new T.ShaderMaterial({ transparent: true, depthWrite: false, side: T.DoubleSide, polygonOffset: true, polygonOffsetFactor: -2, uniforms: { level: { value: 0 }, lo: { value: b.min.y }, hi: { value: b.max.y } },
    vertexShader: 'varying vec3 w; uniform float lo,hi; void main(){ w=(modelMatrix*vec4(position,1.)).xyz; gl_Position=projectionMatrix*viewMatrix*vec4(w,1.); }',
    fragmentShader: `varying vec3 w; uniform float level,lo,hi; float h(vec2 p){return fract(sin(dot(p,vec2(41.3,289.1)))*43758.5);} float n(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h(i),h(i+vec2(1,0)),f.x),mix(h(i+vec2(0,1)),h(i+vec2(1,1)),f.x),f.y);}
      void main(){ float u=clamp((w.y-lo)/(hi-lo),0.,1.); float d=${wires ? '.5+.36*cos(u*6.283*8.)' : '1.-(u*.94+.05)'}+.14*(n(w.xz*7.)-.5)+.05*(n(w.xy*24.)-.5); float a=smoothstep(-.18,.24,level*1.42-.18-d)*(.6+.4*level); gl_FragColor=vec4(vec3(.62,.66,.69),a*.86); }` })
  const x = new T.Mesh(o.geometry, m); x.position.copy(o.position); x.quaternion.copy(o.quaternion); x.scale.copy(o.scale); o.parent.add(x); x.renderOrder = 4; x.visible = false
  return l => { m.uniforms.level.value = l; x.visible = l > .004 }
}

/** Rain around the car: short lines that fall and start again at the top. */
export function shower() {
  const N = 900, at = new Float32Array(N * 6), seed = Array.from({ length: N }, () => [Math.random() * 9 - 4.5, Math.random() * 4, Math.random() * 10 - 5, 6 + Math.random() * 3]), g = new T.BufferGeometry(); g.setAttribute('position', new T.BufferAttribute(at, 3))
  const o = new T.LineSegments(g, new T.LineBasicMaterial({ color: '#b9c9d6', transparent: true, opacity: .34, depthWrite: false })); o.frustumCulled = false; o.visible = false
  o.userData.fall = (dt, k) => { o.visible = k > 0; if (!k) return false; g.setDrawRange(0, Math.round(N * k / 3) * 2); seed.forEach((d, i) => { d[1] -= d[3] * dt; if (d[1] < 0) d[1] += 4; at.set([d[0], d[1], d[2], d[0] + .012, d[1] + .10, d[2]], i * 6) }); g.attributes.position.needsUpdate = true; return true }
  return o
}
