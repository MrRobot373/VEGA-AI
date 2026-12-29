const { chromium } = require('playwright'), fs = require('fs'); const S = process.env.GEM_WORK, here = __dirname
;(async () => {
  const which = process.argv[2]; const b = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--allow-file-access-from-files'] }); const p = await b.newPage({ viewport: { width: 1280, height: 720 } })
  p.on('console', m => /error/i.test(m.type()) && console.log('>', m.text().slice(0, 300))); p.on('pageerror', e => console.log('!!', e.message.slice(0, 400)))
  await p.goto('file://' + here + '/export.html'); await p.waitForFunction('!!window.go')
  console.log(JSON.stringify(await p.evaluate(b => go(b), fs.readFileSync(`${S}/car_${which}.glb`).toString('base64'))))
  fs.writeFileSync(`${S}/rig_${which}.glb`, Buffer.from(await p.evaluate(() => glb()), 'base64')); console.log('glb', fs.statSync(`${S}/rig_${which}.glb`).size)
  await b.close()
})()
