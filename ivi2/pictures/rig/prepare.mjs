import fs from 'node:fs'; import * as esbuild from 'esbuild'
import { NodeIO, Logger } from '@gltf-transform/core'; import { ALL_EXTENSIONS } from '@gltf-transform/extensions'
import { clean } from './marks.mjs'; import draco3d from 'draco3dgltf'; import { MeshoptDecoder, MeshoptEncoder } from 'meshoptimizer'
const S = process.env.GEM_WORK, out = '../ivi2/pictures/rig/export.bundle.js'
await MeshoptDecoder.ready; await MeshoptEncoder.ready
for (const [src, out] of [['../app/src/main/assets/vehicles/gms-se-pet/car.glb', 'lo'], ['../vehicles/gms-se-pet/model.glb', 'hi']]) {
  const io = new NodeIO().registerExtensions(ALL_EXTENSIONS).registerDependencies({ 'draco3d.decoder': await draco3d.createDecoderModule(), 'meshopt.decoder': MeshoptDecoder })
  const d = await io.read(src); d.setLogger(new Logger(Logger.Verbosity.ERROR)); d.getRoot().listAnimations().forEach(a => a.dispose())
  console.log(out, clean('gms-se-pet', d), d.getRoot().listTextures().map(t => t.getSize()?.join('x')).join(' ').slice(0, 300), d.getRoot().listExtensionsUsed().map(e => e.extensionName).join())
  d.getRoot().listExtensionsUsed().filter(e => /draco|meshopt/i.test(e.extensionName)).forEach(e => e.dispose())
  await io.write(`${S}/car_${out}.glb`, d)
}
await esbuild.build({ entryPoints: ['../ivi2/pictures/rig/export.js'], bundle: true, format: 'esm', outfile: out, target: 'chrome110', nodePaths: [process.cwd() + '/node_modules']})
