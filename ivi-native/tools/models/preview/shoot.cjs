// node preview/shoot.cjs <modelsDir> <out.png> <query> [w h]
const { chromium } = require('/opt/node22/lib/node_modules/playwright') ;
const http = require('http'), fs = require('fs'), path = require('path');
const [models, out, query, w = 1200, h = 700] = process.argv.slice(2);
const here = __dirname, three = path.join(here, '..', 'node_modules', 'three');
const types = { '.html': 'text/html', '.js': 'text/javascript', '.glb': 'model/gltf-binary' };
const srv = http.createServer((q, s) => {
  const u = decodeURIComponent(q.url.split('?')[0]);
  const f = u.startsWith('/three/') ? path.join(three, u.slice(7)) : u.startsWith('/models/') ? path.join(models, u.slice(8)) : path.join(here, u);
  fs.readFile(f, (e, d) => { if (e) { s.writeHead(404); return s.end(); } s.writeHead(200, { 'Content-Type': types[path.extname(f)] || 'application/octet-stream' }); s.end(d); });
}).listen(0, async () => {
  const b = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const p = await b.newPage({ viewport: { width: +w, height: +h } });
  p.on('pageerror', (e) => console.log('ERR', e.message));
  await p.goto(`http://localhost:${srv.address().port}/view.html?${query}`);
  await p.waitForFunction('window.done === true', null, { timeout: 60000 });
  await p.screenshot({ path: out, omitBackground: /bg=none/.test(process.argv[4] || '') }); await b.close(); srv.close();
});
