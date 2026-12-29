import { makeCar } from '../../../laptopcar/src/scene.js'
import { GLTFExporter } from 'three/addons/exporters/GLTFExporter.js'
import * as T from 'three'
window.go = async (b64) => {
  const buf = Uint8Array.from(atob(b64), c => c.charCodeAt(0)).buffer
  const car = await makeCar(document.getElementById('c'), { model: () => buf, lengths: { 'gms-se-pet': 4760 }, first: 'gms-se-pet' })
  window.car = car; car.T = T; return car.found
}
window.shot = (v, set) => { car.set(set || {}, true); car.view(v, true); car.wake(); car.step(.001); car.step(.001); return document.getElementById('c').toDataURL('image/png') }
window.glb = async () => {
  const world = car.scene.children.find(o => o.isGroup && o.children.some(c => c.scale?.x === -1)); 
  world.updateMatrixWorld(true)
  world.traverse(o => { const p = o.userData.part; if (p) o.name = 'P_' + Object.entries(p).flat().join('_'); if (o.userData.back) o.userData.back.name = 'P_back_' + p.seat; if (o.userData.axis) o.name += '_' + (o.userData.reach > 1.5 ? 'b' : 'a') })
  world.traverse(o => { o.userData = {} }); 
  const drop = []; world.traverse(o => { if (o.isLight || o.isSprite || !o.visible) drop.push(o) }); drop.forEach(o => o.parent?.remove(o))
  world.traverse(o => { if (o.isMesh) { o.material = o.material.clone(); o.material.clippingPlanes = null } })
  const out = await new GLTFExporter().parseAsync(world, { binary: true, onlyVisible: true, maxTextureSize: 2048 })
  let s = ''; const u = new Uint8Array(out); for (let i = 0; i < u.length; i += 32768) s += String.fromCharCode(...u.subarray(i, i + 32768)); return btoa(s)
}
