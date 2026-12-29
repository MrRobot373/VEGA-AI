import table from '../can-table.json'
import dbc from '../gem-car.dbc'
import { Table, CarTalk } from './can.js'
import { known, chooseUsb, chooseSerial } from './adapter.js'
import { makeCar } from './scene.js'

const $ = id => document.getElementById(id), t = new Table(table)
// The car as it stands when the page opens; the screen's settings replace these as soon as it is heard.
const values = { Locked: 1, TempDriver: 22, TempPassenger: 22, Fan: 2, ClimateOn: 1, AC: 1, AirFace: 1, SlideDriver: 50, SlidePassenger: 50, HeightDriver: 30, HeightPassenger: 30, Headlights: 2, MoodRed: 90, MoodGreen: 169, MoodBlue: 255, Gear: 0, Speed: 0, Outside: 30, Fuel: 78 }

// ------------------------------------------------------------------ the bus
let adapter = null, heard = 0, rate = 0
const talk = new CarTalk(t, values, { put: f => { if (adapter) { heard++; adapter.send(f) } }, changed, screen: s => { car?.side(s.left); show(t.cars[s.car] ?? t.cars[0]) } })

function got(f) { heard++; talk.heard(f) }
async function connect(open) {
  const a = await open({ got, gone: () => { if (adapter === a) { adapter = null; state() } } })
  adapter = a; $('dialog').close(); state()
}
function state() {
  const e = $('state'), c = $('connect'), linked = adapter && talk.linked
  e.className = linked ? 'linked' : adapter ? 'on' : ''
  e.textContent = linked ? `Connected to the screen, ${rate} messages a second` : adapter ? `${adapter.name} ready, waiting for the screen` : 'No adapter connected'
  c.hidden = !!adapter; $('car').disabled = !!linked
}

/** Something changed: move it, look at it, list it. */
function changed(c, m, by) {
  car?.set(c, by === 'screen' && talk.needs)
  list(m, c, by)
  if (by === 'screen' && !talk.needs) look(m, c)
  if (m.name === 'Driving') drive()
}

const LIST = $('list')
function list(m, c, by) {
  $('empty').hidden = true
  if (by === 'car' && m.name === 'Driving' && LIST.firstChild?.dataset.m === 'Driving') LIST.firstChild.remove()
  const li = document.createElement('li'), id = (by === 'car' ? m.id + t.report : m.id).toString(16).toUpperCase(), d = [...t.payload(m, values)].map(x => x.toString(16).padStart(2, '0').toUpperCase()).join(' ')
  li.className = by; li.dataset.m = m.name
  li.innerHTML = '<code><b></b></code><i></i><span></span>'
  li.querySelector('b').textContent = id; li.querySelector('code').append(d); li.querySelector('i').textContent = by === 'car' ? 'car' : 'screen'; li.querySelector('span').textContent = t.say(m, c)
  LIST.prepend(li); while (LIST.childElementCount > 40) LIST.lastChild.remove()
}

// ------------------------------------------------------------------ which car
const CARS = { 'gms-se-pet': { name: 'GMS SE PET', mm: 4762, by: 'geyges, Sketchfab free standard licence' }, 'gms-se-ev': { name: 'GMS SE EV', mm: 4720, by: 'aarajesh, CC BY 4.0, changed' }, 'gms-gt-pet': { name: 'GMS GT PET', mm: 4866, by: 'geyges, Sketchfab free standard licence' }, 'gms-ht-pet': { name: 'GMS HT PET', mm: 4289, by: 'geyges, Sketchfab free standard licence' }, 'gms-sv-ev': { name: 'GMS SV EV', mm: 4690, by: 'koelkastasbers, Sketchfab free standard licence' }, 'gms-sv-hev': { name: 'GMS SV HEV', mm: 4600, by: 'ddiaz-design, CC BY-NC-SA 4.0, changed' } }
const remembered = () => { try { const id = localStorage.getItem('car'); return id in CARS ? id : t.cars[0] } catch { return t.cars[0] } }
function name(id) { $('car').value = $('car').dataset.id = id; document.title = CARS[id].name + ' on the CAN bus'; $('credit').textContent = 'Car model: ' + CARS[id].by }
/** Shows a car: the one the screen has selected, or one chosen here while no screen is connected. */
async function show(id) {
  if (!car || id === car.car && id === $('car').value) return
  if (id !== $('car').dataset.id) talk.set({ Speed: 0, Gear: 0, Charging: 0, Fuel: 100 }), drive() // another car: parked and full, as in the app
  name(id); try { localStorage.setItem('car', id) } catch { }
  await car.load(id)
}
for (const id of t.cars) $('car').append(new Option(CARS[id].name, id))
$('car').onchange = e => show(e.target.value)

// ------------------------------------------------------------------ where to look
let follow = true, back = 0, touched = -1e9
const has = (c, ...n) => n.some(x => x in c)
function look(m, c) {
  if (!follow || performance.now() - touched < 12000) return
  const v = { Windows: () => has(c, 'WindowDriver', 'WindowRearRight') ? 'driver' : 'passenger', Doors: () => 'doors', Openings: () => 'Boot' in c ? 'rear' : 'Sunroof' in c ? 'top' : 'Glovebox' in c ? 'cabin' : 'Frunk' in c ? 'front' : 'car', Climate: () => Object.keys(c).every(k => k === 'DefrostRear') ? 'rear' : 'cabin',
    Seats: () => 'HeatWheel' in c ? 'cabin' : has(c, 'HeatPassenger', 'CoolPassenger') && !has(c, 'HeatDriver', 'CoolDriver') ? 'seat2' : 'seat', SeatPosition: () => has(c, 'SlideDriver', 'BackrestDriver', 'HeightDriver') ? 'seat' : 'seat2',
    Lights: () => 'DomeLight' in c ? 'cabin' : 'FogRear' in c && !has(c, 'FogFront', 'Headlights') ? 'rear' : 'front', MoodLight: () => 'cabin', MoodDoors: () => 'cabin', Wipers: () => 'wipers', Mirrors: () => 'mirrors', Lock: () => 'car' }[m.name]?.()
  if (v) { car.view(v); back = performance.now() + 9000 }
}

// ------------------------------------------------------------------ driving and views
const HELD = { door: 'Door', window: 'Window' }
function drive() {
  document.querySelectorAll('[data-gear]').forEach(b => { b.setAttribute('role', 'radio'); b.setAttribute('aria-checked', +b.dataset.gear === values.Gear) })
  $('speed').textContent = values.Speed; $('throttle').value = values.Speed; $('throttle').style.setProperty('--at', values.Speed / 1.4 + '%')
}
document.querySelectorAll('[data-gear]').forEach(b => b.onclick = () => { const g = +b.dataset.gear; talk.set({ Gear: g, ...(g === 0 || g === 2 ? { Speed: 0 } : g === 1 ? { Speed: Math.min(values.Speed, 20) } : {}) }); drive() })
$('throttle').oninput = e => { const v = +e.target.value; talk.set({ Speed: v, ...(v > 0 && values.Gear !== 3 && !(values.Gear === 1 && v <= 20) ? { Gear: 3 } : {}) }); drive() }
const views = on => document.querySelectorAll('[data-view]').forEach(b => b.setAttribute('aria-pressed', b.dataset.view === on))
document.querySelectorAll('[data-view]').forEach(b => b.onclick = () => { const v = b.dataset.view; follow = v === 'auto'; touched = -1e9; back = 0; views(v); car.view(follow ? 'car' : v) })

/** Once a second: charging fills the battery (11 kW into 75 kWh), driving empties it. */
function level() {
  const by = values.Charging ? 11 / 75 / 36 : values.Speed ? -values.Speed / 3600 / 5 : 0
  if (by) { values.Fuel = Math.max(0, Math.min(100, values.Fuel + by)); car?.set({}) }
}

// ------------------------------------------------------------------ by hand: a click on the part itself
function hand(p) {
  if (!p) return
  if (p.door) talk.set(values['Door' + p.door] ? { ['Door' + p.door]: 0 } : { ['Door' + p.door]: 1, Locked: 0 })
  else if (p.window) talk.set({ ['Window' + p.window]: values['Window' + p.window] ? 0 : 100 })
  else if (p.boot) talk.set({ Boot: values.Boot ? 0 : 1 })
  else if (p.hood) talk.set({ Frunk: values.Frunk ? 0 : 1 })
  else if (p.flap) talk.set({ ChargePort: values.ChargePort ? 0 : 1 })
  else if (p.roof) talk.set({ Sunroof: values.Sunroof ? 0 : 1 })
  else if (p.mirrors) talk.set({ MirrorsFolded: values.MirrorsFolded ? 0 : 1 })
  else if (p.lights) talk.set({ Headlights: values.Headlights === 3 ? 0 : 3 })
  else if (p.wipers) talk.set({ Wipes: ((values.Wipes ?? 0) + 1) & 255 })
}

// ------------------------------------------------------------------ the adapter dialog
$('connect').onclick = () => { $('error').textContent = ''; if (!navigator.usb && !navigator.serial) { $('hint').textContent = 'This browser can\'t reach USB adapters. Open this file in Chrome or Edge on a computer.'; $('usb').hidden = $('serial').hidden = true } $('dialog').showModal() }
$('close').onclick = () => $('dialog').close()
const choose = f => async () => {
  $('error').textContent = ''
  try { await connect(await f()) } catch (e) {
    if (e.name === 'NotFoundError') return // the list was closed without a choice
    $('error').textContent = /access|claim|open/i.test(e.message) ? 'Another program is using this adapter. Close it, unplug the adapter, plug it in again and try once more.' : e.message
  }
}
$('usb').onclick = choose(chooseUsb); $('serial').onclick = choose(chooseSerial)
// Plugged in again, or allowed on an earlier visit: no need to choose once more.
const again = () => { if (!adapter) known().then(o => o && !adapter && connect(o)).catch(() => {}) }
navigator.usb?.addEventListener('connect', () => setTimeout(again, 400)); navigator.serial?.addEventListener('connect', () => setTimeout(again, 400))

// ------------------------------------------------------------------ start
$('dbc').href = URL.createObjectURL(new Blob([dbc], { type: 'text/plain' }))
let car = null
await Promise.all([document.fonts.load('400 20px Geist'), document.fonts.load('500 20px Geist')]).catch(() => {})
const bytes = id => { const s = atob($(id).textContent), b = new Uint8Array(s.length); for (let i = 0; i < s.length; i++) b[i] = s.charCodeAt(i); return b.buffer }
car = await makeCar($('view'), { model: bytes, lengths: Object.fromEntries(Object.entries(CARS).map(([id, x]) => [id, x.mm])), first: remembered(), panel: 372 })
car.set(values, true); name(car.car); drive(); views('auto'); state(); again()
car.onTouch = () => { touched = performance.now(); back = 0 }
let down = null
$('view').addEventListener('pointerdown', e => down = [e.clientX, e.clientY]); $('view').addEventListener('pointerup', e => { if (down && Math.hypot(e.clientX - down[0], e.clientY - down[1]) < 5) hand(car.pick(e.clientX, e.clientY)); down = null })
let over = 0; $('view').addEventListener('pointermove', e => { if (e.buttons || performance.now() - over < 140) return; over = performance.now(); $('view').style.cursor = car.pick(e.clientX, e.clientY) ? 'pointer' : '' })
new ResizeObserver(() => car.size()).observe($('view'))
setInterval(() => { talk.tick() }, 200); setInterval(() => { rate = heard; heard = 0; state(); level() }, 1000)
let last = performance.now()
function frame(now) {
  const dt = Math.min(.25, (now - last) / 1000); last = now
  if (follow && back && now > back && !car.moved) { back = 0; car.view('car') }
  car.step(dt); $('dim').style.opacity = car.dim
  requestAnimationFrame(frame)
}
requestAnimationFrame(frame)
// For tests and for trying things in the browser's console.
globalThis.gemCar = { talk, car, values, got, use: a => { adapter = a; state() } }
