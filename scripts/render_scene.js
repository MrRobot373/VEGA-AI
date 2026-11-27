// Renders one bundled scene page in headless Chromium with a given state (used by compose_previews.py).
const { chromium } = require('playwright');
const http = require('http'), fs = require('fs'), path = require('path');
const [root, page, out, stateJson, w, h, model] = process.argv.slice(2);
const types = { '.html': 'text/html', '.js': 'text/javascript', '.json': 'application/json', '.glb': 'model/gltf-binary' };
const srv = http.createServer((req, res) => {
  const p = decodeURIComponent(req.url.split('?')[0]);
  const f = p === '/model.glb' ? model : path.join(root, p);
  fs.readFile(f, (e, d) => { if (e) { res.writeHead(404); return res.end(); } res.writeHead(200, { 'Content-Type': types[path.extname(f)] || 'application/octet-stream' }); res.end(d); });
}).listen(0, async () => {
  const port = srv.address().port;
  const b = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const pg = await b.newPage({ viewport: { width: +w, height: +h } });
  const state = JSON.parse(stateJson);
  const bindings = JSON.parse(fs.readFileSync(path.join(root, 'bindings/reference-suv.json')));
  await pg.addInitScript(([s, bnd, hasModel]) => {
    window.__VEGA_TEST_STATE__ = s;
    window.__VEGA_TEST_MODEL__ = hasModel ? { url: '/model.glb', bindings: bnd } : null;
  }, [state, bindings, model && model !== '-' && fs.existsSync(model)]);
  await pg.goto(`http://localhost:${port}/${page}`);
  await pg.waitForTimeout(page === 'index.html' ? 7000 : 5000);
  if (page === 'index.html') { await pg.evaluate((s) => window.vega.apply(s), state); await pg.waitForTimeout(8000); }
  await pg.screenshot({ path: out, omitBackground: true });
  await b.close(); srv.close();
});
