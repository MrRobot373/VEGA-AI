// Builds dist/laptop-car.html: page, 3D engine, car model and typeface in one file that opens with a double click.
import fs from 'node:fs'; import path from 'node:path'; import { fileURLToPath } from 'node:url'
import * as esbuild from 'esbuild'
import { NodeIO, Logger } from '@gltf-transform/core'; import { ALL_EXTENSIONS } from '@gltf-transform/extensions'; import { meshopt } from '@gltf-transform/functions'
import draco3d from 'draco3dgltf'; import { MeshoptDecoder, MeshoptEncoder } from 'meshoptimizer'

const here = path.dirname(fileURLToPath(import.meta.url)), at = (...p) => path.join(here, ...p), b64 = f => fs.readFileSync(f).toString('base64')
const source = at('../app/src/main/assets/vehicles/gms-se-pet/car.glb'), model = at('.cache/car.glb')
fs.mkdirSync(at('.cache'), { recursive: true }); fs.mkdirSync(at('dist'), { recursive: true })
// The app's car model, packed so that the page can unpack it without loading anything from the net.
if (!fs.existsSync(model) || fs.statSync(model).mtimeMs < fs.statSync(source).mtimeMs) {
  await MeshoptDecoder.ready; await MeshoptEncoder.ready
  const io = new NodeIO().registerExtensions(ALL_EXTENSIONS).registerDependencies({ 'draco3d.decoder': await draco3d.createDecoderModule(), 'meshopt.decoder': MeshoptDecoder, 'meshopt.encoder': MeshoptEncoder })
  const d = await io.read(source); d.setLogger(new Logger(Logger.Verbosity.ERROR)); d.getRoot().listAnimations().forEach(a => a.dispose())
  d.getRoot().listExtensionsUsed().filter(e => /draco/i.test(e.extensionName)).forEach(e => e.dispose())
  await d.transform(meshopt({ encoder: MeshoptEncoder, level: 'medium' })); await io.write(model, d)
}
const js = await esbuild.build({ entryPoints: [at('src/main.js')], bundle: true, format: 'esm', minify: true, write: false, target: 'chrome110', loader: { '.json': 'json', '.dbc': 'text' }, legalComments: 'none' })
const font = w => 'data:font/ttf;base64,' + b64(at(`../ivi2/src/main/res/font/geist_${w}.ttf`))
const safe = s => s.replace(/<\/script/gi, '<\\/script')
const html = fs.readFileSync(at('src/index.html'), 'utf8')
  .replace('/*STYLE*/', () => fs.readFileSync(at('src/style.css'), 'utf8').replace('REGULAR', () => font('regular')).replace('MEDIUM', () => font('medium')))
  .replace('/*MODEL*/', () => b64(model)).replace('/*SCRIPT*/', () => safe(js.outputFiles[0].text))
fs.writeFileSync(at('dist/laptop-car.html'), html)
console.log(`dist/laptop-car.html ${(html.length / 1e6).toFixed(1)} MB (model ${(fs.statSync(model).size / 1e6).toFixed(1)} MB)`)
