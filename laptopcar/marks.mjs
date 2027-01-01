// Takes makers' marks out of the car models before they go into the page: emblems and badges are cut away, and displays
// that show a maker's start-up picture turn plain (the page draws its own on them). Boxes are in metres of a car made
// 4.76 long, driver on the left, front to -z. scene: a glTF-Transform scene.
import { getBounds } from '@gltf-transform/functions'

const CUT = {
  'gms-se-pet': [[/#(?!Car_Paint)/, [-.2, .775, 2.1], [.2, .845, 2.5]], ...[-1, 1].flatMap(q => [-1.455, 1.225].map(z => [/GMS_18|Rim/i, [q < 0 ? -.90 : .82, .285, z - .045], [q < 0 ? -.82 : .90, .375, z + .045]]))],
  'gms-gt-pet': [[/SW#/, [-.38, .855, -.545], [-.325, .899, -.51]], [/SW#/, [-.385, .755, -.56], [-.318, .80, -.50]], [/^Ext_Trunk_Lid#(?!Car_Paint)/, [-.3, .69, 2.2], [.62, .80, 2.4]]],
  'gms-ht-pet': [[/SW#/, [-.42, .995, -.332], [-.355, 1.047, -.29]], [/SW#Material/, [-.425, .885, -.33], [-.352, .93, -.255]], [/Badge/, [-9, -9, -9], [9, 9, 9]], [/^Ext_(Door_F.|Body)#(?!Car_Paint)/, [-1.05, .84, -1.05], [-.9, .96, -.55]], [/^Ext_(Door_F.|Body)#(?!Car_Paint)/, [.9, .84, -1.05], [1.05, .96, -.55]], [/^Ext_.*#(?!Car_Paint)/, [-.3, .48, 2.1], [.3, .62, 2.5]]],
  'gms-se-ev': [[/^movsteer_10_movsteer_101/, [-.462, .80, -.566], [-.388, .862, -.536]], [/^wheels\d*_movsteer_101/, [-9, -9, -9], [9, 9, 9]]],
  'gms-sv-hev': [[/_036/, [-.413, 1.092, -.462], [-.337, 1.141, -.43]], [/_040/, [0, 1.132, -.632], [.022, 1.146, -.622]]],
  'gms-sv-ev': [[/^steeringwheel/, [-.425, 1.038, -.406], [-.318, 1.106, -.374]]],
}
const PLAIN = { 'gms-gt-pet': /^Display_/, 'gms-ht-pet': /Screen_[12]|Seats_Tag/, 'gms-se-ev': /^LCDs/, 'gms-sv-ev': /^dash$/, 'gms-sv-hev': /_1_031$/ }

export function clean(id, doc) {
  const scene = doc.getRoot().getDefaultScene() ?? doc.getRoot().listScenes()[0], b = getBounds(scene), size = b.max.map((v, i) => v - b.min[i]), k = 4.76 / Math.max(...size), mid = b.min.map((v, i) => i === 1 ? v : (v + b.max[i]) / 2)
  let cut = 0, plain = 0
  scene.traverse(n => {
    const mesh = n.getMesh(); if (!mesh) return
    const name = (n.getParentNode()?.getName() ?? '') , own = n.getName(), boxes = (CUT[id] ?? []).filter(([re]) => re.test(name) || re.test(own)); if (!boxes.length) return
    const m = n.getWorldMatrix(), at = (p, i) => { const v = p.getElement(i, []); return [0, 1, 2].map(r => (m[r] * v[0] + m[r + 4] * v[1] + m[r + 8] * v[2] + m[r + 12] - mid[r]) * k) }
    for (const prim of mesh.listPrimitives()) {
      const p = prim.getAttribute('POSITION'), ix = prim.getIndices(); if (!ix) continue
      const a = ix.getArray(), keep = [], inside = (v, [, lo, hi]) => v.every((x, i) => x >= lo[i] && x <= hi[i])
      for (let i = 0; i < a.length; i += 3) { const t = [at(p, a[i]), at(p, a[i + 1]), at(p, a[i + 2])]; if (boxes.some(q => t.every(v => inside(v, q)))) cut++; else keep.push(a[i], a[i + 1], a[i + 2]) }
      if (!keep.length) prim.dispose(); else if (keep.length !== a.length) prim.setIndices(doc.createAccessor().setType('SCALAR').setArray(new a.constructor(keep)).setBuffer(ix.getBuffer()))
    }
  })
  for (const m of doc.getRoot().listMaterials()) if (PLAIN[id]?.test(m.getName())) { plain++; m.setBaseColorTexture(null).setEmissiveTexture(null).setEmissiveFactor([0, 0, 0]).setBaseColorFactor([.012, .014, .016, 1]).setRoughnessFactor(.35).setMetallicFactor(0).setAlphaMode('OPAQUE') }
  // Leather, plastic and stitching that are marked as see-through but are not: drawn as solid, or they shine through each other.
  for (const m of doc.getRoot().listMaterials()) if (m.getAlphaMode() === 'BLEND' && m.getAlpha() > .95 && !/glass|window|lens/i.test(m.getName())) m.setAlphaMode('MASK').setAlphaCutoff(.4)
  return `${cut} triangles cut, ${plain} displays plain`
}
