// Builds dist/laptop-car.html: page, 3D engine, car model and typeface in one file that opens with a double click.
import fs from 'node:fs'; import path from 'node:path'; import { fileURLToPath } from 'node:url'
import * as esbuild from 'esbuild'
import { NodeIO, Logger } from '@gltf-transform/core'; import { ALL_EXTENSIONS } from '@gltf-transform/extensions'; import { meshopt, prune } from '@gltf-transform/functions'
import { clean } from './marks.mjs'
import draco3d from 'draco3dgltf'; import { MeshoptDecoder, MeshoptEncoder } from 'meshoptimizer'

const here = path.dirname(fileURLToPath(import.meta.url)), at = (...p) => path.join(here, ...p), b64 = f => fs.readFileSync(f).toString('base64')
fs.mkdirSync(at('.cache'), { recursive: true }); fs.mkdirSync(at('dist'), { recursive: true })
// The app's car models, without makers' marks, packed so that the page can unpack them without loading anything.
const cars = JSON.parse(fs.readFileSync(at('can-table.json'))).cars
await MeshoptDecoder.ready; await MeshoptEncoder.ready
for (const id of cars.filter(c => c !== 'gms-se-ev-b')) {
  const source = at(`../app/src/main/assets/vehicles/${id}/car.glb`), model = at(`.cache/${id}.glb`), old = [source, at('marks.mjs'), at('build.mjs')].some(f => !fs.existsSync(model) || fs.statSync(model).mtimeMs < fs.statSync(f).mtimeMs)
  if (!old) continue
  const io = new NodeIO().registerExtensions(ALL_EXTENSIONS).registerDependencies({ 'draco3d.decoder': await draco3d.createDecoderModule(), 'meshopt.decoder': MeshoptDecoder, 'meshopt.encoder': MeshoptEncoder })
  const d = await io.read(source); d.setLogger(new Logger(Logger.Verbosity.ERROR))
  // The page moves the parts of the GMS SE PET by itself; the others bring their hinges as animations.
  if (id === 'gms-se-pet') d.getRoot().listAnimations().forEach(a => a.dispose())
  const said = clean(id, d)
  d.getRoot().listExtensionsUsed().filter(e => /draco/i.test(e.extensionName)).forEach(e => e.dispose())
  await d.transform(prune({ keepLeaves: true, keepAttributes: true }), meshopt({ encoder: MeshoptEncoder, level: 'medium' })); await io.write(model, d)
  console.log(id, (fs.statSync(model).size / 1e6).toFixed(1), 'MB,', said)
}
// What is under the bonnet and behind the flap, as petrol and as electric car: models of our own.
const OWN = ['engine', 'electric']
for (const n of OWN) { const io = new NodeIO().registerExtensions(ALL_EXTENSIONS).registerDependencies({ 'meshopt.encoder': MeshoptEncoder }), d = await io.read(at(`models/${n}.glb`)); d.setLogger(new Logger(Logger.Verbosity.ERROR)); await d.transform(prune({ keepLeaves: true, keepAttributes: true }), meshopt({ encoder: MeshoptEncoder, level: 'medium' })); await io.write(at(`.cache/${n}.glb`), d) }
const js = await esbuild.build({ entryPoints: [at('src/main.js')], bundle: true, format: 'esm', minify: true, write: false, target: 'chrome110', loader: { '.json': 'json', '.dbc': 'text' }, legalComments: 'none' })
const font = w => 'data:font/ttf;base64,' + b64(at(`../ivi2/src/main/res/font/geist_${w}.ttf`))
const safe = s => s.replace(/<\/script/gi, '<\\/script')
const html = fs.readFileSync(at('src/index.html'), 'utf8')
  .replace('/*STYLE*/', () => fs.readFileSync(at('src/style.css'), 'utf8').replace('REGULAR', () => font('regular')).replace('MEDIUM', () => font('medium')))
  .replace('<!--MODELS-->', () => [...cars.filter(c => c !== 'gms-se-ev-b'), ...OWN].map(id => `<script type="application/octet-stream" id="${id}">${b64(at(`.cache/${id}.glb`))}</script>`).join('\n')).replace('/*SCRIPT*/', () => safe(js.outputFiles[0].text))
fs.writeFileSync(at('dist/laptop-car.html'), html)
console.log(`dist/laptop-car.html ${(html.length / 1e6).toFixed(1)} MB, ${cars.length} cars`)
