import table from '../can-table.json'
import dbc from '../gem-car.dbc'
import { Table, CarTalk, clock } from './can.js'
import { known, chooseUsb, chooseSerial } from './adapter.js'
import { makeCar, ELECTRIC } from './scene.js'

const $ = id => document.getElementById(id), t = new Table(table)
// The car as it stands when the page opens; the screen's settings replace these as soon as it is heard.
const values = { SeatedDriver: 1, BeltDriver: 1, BeltPassenger: 1, BeltRearLeft: 1, BeltRearMiddle: 1, BeltRearRight: 1, TyreFrontLeft: 3, TyreFrontRight: 3, TyreRearLeft: 3, TyreRearRight: 3, Locked: 1, TempDriver: 22, TempPassenger: 22, Fan: 2, ClimateOn: 1, AC: 1, AirFace: 1, SlideDriver: 50, SlidePassenger: 50, HeightDriver: 30, HeightPassenger: 30, Headlights: 2, MoodRed: 90, MoodGreen: 169, MoodBlue: 255, Gear: 0, Speed: 0, Outside: 30, Fuel: 78, ChargeLimit: 90, ChargeStart: 2550, ReadyAt: 2550, ChargeCurrent: 16, Regen: 2, CableLocked: 1, PluggedIn: 0, ChargePower: 0, BatteryTemp: 28 }

// ------------------------------------------------------------------ the bus
let adapter = null, heard = 0, rate = 0
/** Opened as a page of the car simulator (car3d.html?sim): the simulator is the car, this page shows it and passes on what is clicked. */
const sim = new URLSearchParams(location.search).has('sim')
const talk = new CarTalk(t, values, { put: f => { if (adapter) { heard++; adapter.send(f) } }, changed, screen: s => { car?.side(s.left); show(t.cars[s.car] ?? t.cars[0]) } })

function got(f) { heard++; talk.heard(f) }
const held = {} // what was clicked here a moment ago: older news from the simulator doesn't undo it
let alive = -1e9
if (sim) {
  talk.needs = false
  const here = talk.set.bind(talk)
  talk.set = v => {
    if (quiet && !('Outside' in v)) return
    const n = performance.now(); for (const k in v) held[k] = n
    fetch('/api/gem/set', { method: 'POST', body: JSON.stringify({ values: v }) }).catch(() => {})
    const { Speed, ...rest } = v; here(rest) // the speed follows by itself: this car has mass
  }
}
function fromSim(d) {
  const first = d.all; alive = performance.now()
  if (d.car !== $('car').dataset.id) show(d.car)
  for (const m of t.messages) {
    const c = {}
    for (const x of m.signals) if (x.name in d.values && values[x.name] !== d.values[x.name] && !(performance.now() - (held[x.name] ?? -1e9) < 600)) c[x.name] = values[x.name] = d.values[x.name]
    if (!Object.keys(c).length) continue
    if (first) continue
    heard++; quiet = m.fromCar && !(m.name in SEEN) || 'ChargePower' in c || 'BatteryTemp' in c; changed(c, m, 'car'); quiet = false
  }
  if (first) { car?.set(values, true); drive(); show2() }
}
async function connect(open) {
  const a = await open({ got, gone: () => { if (adapter === a) { adapter = null; state() } } })
  adapter = a; $('dialog').close(); state()
}
function state() {
  if (sim) { const on = performance.now() - alive < 4000; $('state').className = on ? 'linked' : 'on'; $('state').textContent = on ? 'This is the simulator\'s car' : 'The simulator has stopped'; $('connect').hidden = true; $('car').disabled = true; return }
  const e = $('state'), c = $('connect'), linked = adapter && talk.linked
  e.className = linked ? 'linked' : adapter ? 'on' : ''
  e.textContent = linked ? `Connected to the screen, ${rate} messages a second` : adapter ? `${adapter.name} ready, waiting for the screen` : 'No adapter connected'
  c.hidden = !!adapter; $('car').disabled = !!linked
}

/** Something changed: move it, look at it, list it. */
function changed(c, m, by) {
  car?.set(c, by === 'screen' && talk.needs)
  list(m, c, by)
  if (by === 'screen' && !talk.needs || by === 'car' && (sim || m.name in SEEN) && !quiet) look(m, c)
  if (m.name === 'Driving') drive()
  show2()
}

const LIST = $('list')
function list(m, c, by) {
  $('empty').hidden = true
  if (by === 'car' && m.name in SLOW && LIST.firstChild?.dataset.m === m.name) LIST.firstChild.remove()
  const li = document.createElement('li'), id = ((sim ? 0x18FE0000 : 0) + (by === 'car' ? m.id + t.report : m.id)).toString(16).toUpperCase(), d = [...t.payload(m, values)].map(x => x.toString(16).padStart(2, '0').toUpperCase()).join(' ')
  li.className = by; li.dataset.m = m.name
  li.innerHTML = '<code><b></b></code><i></i><span></span>'
  li.querySelector('b').textContent = id; li.querySelector('code').append(d); li.querySelector('i').textContent = by === 'car' ? 'car' : 'screen'; li.querySelector('span').textContent = t.say(m, c)
  LIST.prepend(li); while (LIST.childElementCount > 40) LIST.lastChild.remove()
}

// ------------------------------------------------------------------ which car
const CARS = { 'gms-se-pet': { name: 'GMS SE PET', mm: 4762, by: 'geyges, Sketchfab free standard licence' }, 'gms-se-ev-b': { name: 'GMS SE EV (Gem IVI)', mm: 4762, by: 'geyges, Sketchfab free standard licence, made electric' }, 'gms-se-ev': { name: 'GMS SE EV', mm: 4720, by: 'aarajesh, CC BY 4.0, changed' }, 'gms-gt-pet': { name: 'GMS GT PET', mm: 4866, by: 'geyges, Sketchfab free standard licence' }, 'gms-ht-pet': { name: 'GMS HT PET', mm: 4289, by: 'geyges, Sketchfab free standard licence' }, 'gms-sv-ev': { name: 'GMS SV EV', mm: 4690, by: 'koelkastasbers, Sketchfab free standard licence' }, 'gms-sv-hev': { name: 'GMS SV HEV', mm: 4600, by: 'ddiaz-design, CC BY-NC-SA 4.0, changed' } }
const remembered = () => { try { const id = localStorage.getItem('car'); return id in CARS ? id : t.cars[0] } catch { return t.cars[0] } }
function name(id) { $('car').value = $('car').dataset.id = id; document.title = CARS[id].name + ' on the CAN bus'; $('credit').textContent = 'Car model: ' + CARS[id].by }
/** Shows a car: the one the screen has selected, or one chosen here while no screen is connected. */
async function show(id) {
  if (!car || id === car.car && id === $('car').value) return
  if (!sim && id !== $('car').dataset.id) talk.set({ Speed: 0, Gear: 0, Charging: 0, PluggedIn: 0, ChargePower: 0, ChargePort: 0, Fuel: 100 }), drive() // another car: parked and full, as in the app
  name(id); try { localStorage.setItem('car', id) } catch { }
  await car.load(id); show2()
}
/** Cars that are charged; the others burn fuel. */
const electric = () => /-ev(-b)?$/.test($('car').dataset.id ?? '')
for (const id of t.cars) $('car').append(new Option(CARS[id].name, id))
$('car').onchange = e => show(e.target.value)

// ------------------------------------------------------------------ where to look
let follow = true, back = 0, touched = -1e9
const has = (c, ...n) => n.some(x => x in c)
function look(m, c) {
  if (!follow || performance.now() - touched < 12000) return
  const v = { Windows: () => has(c, 'WindowDriver', 'WindowRearRight') ? 'driver' : 'passenger', Doors: () => 'doors', Openings: () => 'Bonnet' in c ? 'bonnet' : 'FuelFlap' in c ? 'fuel' : 'Boot' in c ? 'rear' : 'Sunroof' in c ? 'top' : 'Glovebox' in c ? (/^gms-se-(pet|ev-b)$/.test(car.car) ? 'glove' : 'cabin') : 'Frunk' in c ? car.car === ELECTRIC ? 'bonnet' : 'front' : 'ChargePort' in c && car.car === ELECTRIC ? 'fuel' : 'car', Battery: () => 'PluggedIn' in c && car.car === ELECTRIC ? 'fuel' : null, Charging: () => 'Charging' in c && car.car === ELECTRIC ? 'fuel' : null, Climate: () => Object.keys(c).every(k => k === 'DefrostRear') ? 'rear' : 'cabin',
    Seats: () => 'HeatWheel' in c ? 'cabin' : has(c, 'HeatPassenger', 'CoolPassenger') && !has(c, 'HeatDriver', 'CoolDriver') ? 'seat2' : 'seat', SeatPosition: () => has(c, 'SlideDriver', 'BackrestDriver', 'HeightDriver') ? 'seat' : 'seat2',
    Lights: () => 'DomeLight' in c ? 'cabin' : 'FogRear' in c && !has(c, 'FogFront', 'Headlights') ? 'rear' : 'front', MoodLight: () => 'cabin', MoodDoors: () => 'cabin', Seated: () => 'people', Weather: () => 'Rain' in c ? 'car' : has(c, 'MistFront') ? 'wipers' : 'rear', Tyres: () => has(c, 'TyreFrontRight', 'TyreRearRight') ? 'driver' : 'passenger', Wipers: () => 'wipers', Mirrors: () => 'mirrors', Lock: () => 'car' }[m.name]?.()
  if (v) { car.view(v); back = performance.now() + 9000 }
}

// ------------------------------------------------------------------ driving and views
const HELD = { door: 'Door', window: 'Window' }
function drive() {
  document.querySelectorAll('[data-gear]').forEach(b => { b.setAttribute('role', 'radio'); b.setAttribute('aria-checked', +b.dataset.gear === values.Gear) })
  $('speed').textContent = values.Speed; if (sim && performance.now() - (held.Speed ?? -1e9) < 20000) return // shows the wanted speed while the car gets there
  $('throttle').value = values.Speed; $('throttle').style.setProperty('--at', values.Speed / 1.4 + '%')
}
document.querySelectorAll('[data-gear]').forEach(b => b.onclick = () => { const g = +b.dataset.gear; if (g && values.PluggedIn) return // not with the cable in
  talk.set({ Gear: g, ...(g === 0 || g === 2 ? { Speed: 0 } : g === 1 ? { Speed: Math.min(values.Speed, 20) } : {}) }); drive() })
$('throttle').oninput = e => { const v = values.PluggedIn ? 0 : +e.target.value; talk.set({ Speed: v, ...(v > 0 && values.Gear !== 3 && !(values.Gear === 1 && v <= 20) ? { Gear: 3 } : {}) }); drive() }
const views = on => document.querySelectorAll('[data-view]').forEach(b => b.setAttribute('aria-pressed', b.dataset.view === on))
document.querySelectorAll('[data-view]').forEach(b => b.onclick = () => { const v = b.dataset.view; follow = v === 'auto'; touched = -1e9; back = 0; views(v); car.view(follow ? 'car' : v) })

/** What flows into the battery now, in kW: a wall box gives what its current allows, a fast charger less and less as the battery fills. */
const KWH = 60, FAST = 170
function power() {
  const p = values.Fuel; if (!values.PluggedIn) return 0
  return values.PluggedIn === 1 ? Math.min(11, .6875 * values.ChargeCurrent) : FAST * (p < 40 ? 1 : p < 80 ? 1 - (p - 40) / 40 * .7 : .3 - (p - 80) / 20 * .22)
}
let minute = -1
/** Once a second: charging fills the battery, driving empties it, and what was set for a time of the day happens then. */
function level() {
  const d = new Date(), m = d.getHours() * 60 + d.getMinutes()
  if (m !== minute) { if (minute >= 0) { if (values.PluggedIn && !values.Charging && Math.floor(values.ChargeStart / 10) === Math.floor(m / 10) && m % 10 === 0) plugged(values.PluggedIn, true); if ((values.ReadyAt - 20 + 1440) % 1440 === m && values.ReadyAt < 1440) talk.set({ ClimateOn: 1 }) } minute = m }
  if (values.Charging && (!values.PluggedIn && car.car === ELECTRIC || values.Fuel >= (values.ChargeLimit || 90))) talk.set({ Charging: 0, ChargePower: 0 })
  const kw = values.Charging ? values.PluggedIn ? power() : 11 : 0; if (Math.round(kw) !== Math.round(values.ChargePower)) drift({ ChargePower: Math.round(kw) })
  const by = kw ? kw / KWH / 36 : values.PowerOut ? -.3 / KWH / 36 : values.Speed ? -values.Speed / 3600 / 5 : 0
  if (by) { values.Fuel = Math.max(0, Math.min(100, values.Fuel + by)); car?.set({}) }
  around()
}

// ------------------------------------------------------------------ by hand: a click on the part itself
function hand(p) {
  if (!p) return
  if (p.door) talk.set(values['Door' + p.door] ? { ['Door' + p.door]: 0 } : { ['Door' + p.door]: 1, Locked: 0 })
  else if (p.window) talk.set({ ['Window' + p.window]: values['Window' + p.window] ? 0 : 100 })
  else if (p.boot) talk.set({ Boot: values.Boot ? 0 : 1 })
  else if (p.bonnet) flip('Bonnet')
  else if (p.fuel) flip('FuelFlap')
  else if (p.glove) flip('Glovebox')
  else if (p.hood) talk.set({ Frunk: values.Frunk ? 0 : 1 })
  else if (p.flap) talk.set({ ChargePort: values.ChargePort ? 0 : 1 })
  else if (p.roof) talk.set({ Sunroof: values.Sunroof ? 0 : 1 })
  else if (p.mirrors) talk.set({ MirrorsFolded: values.MirrorsFolded ? 0 : 1 })
  else if (p.lights) talk.set({ Headlights: values.Headlights === 3 ? 0 : 3 })
  else if (p.wipers) talk.set({ Wipes: ((values.Wipes ?? 0) + 1) & 255 })
}

// ------------------------------------------------------------------ what only the car knows: who sits where, the weather, the tyres
/** Messages the car sends by itself: shown when they change here, and those that creep are listed once. */
const SEEN = { Seated: 1, Weather: 1, Tyres: 1, Openings: 1, Battery: 1 }, SLOW = { Driving: 1, Trip: 1, Weather: 1, Battery: 1 }
let quiet = false
const flip = n => talk.set({ [n]: values[n] ? 0 : 1 })
/** Set by the passing of time, not by a hand: the camera stays where it is. */
const drift = v => { quiet = true; talk.set(v); quiet = false }
const exact = { front: 0, rear: 0, km: 0, time: 0, since: 0, still: 0 }
/** Once a second: glass mists up in the rain and clears with air on it, and the trip counts on. */
function around() {
  const fan = values.ClimateOn, dry = fan && values.AC && !values.Recirculate, rain = values.Rain ?? 0, open = ['WindowDriver', 'WindowPassenger', 'WindowRearLeft', 'WindowRearRight'].some(n => values[n] > 0)
  for (const [k, n, d] of [['front', 'MistFront', values.DefrostFront || fan && values.AirWindscreen ? -4.5 : dry ? -.8 : rain && !open ? .6 * rain : 0], ['rear', 'MistRear', values.DefrostRear ? -4 : rain && !open && !dry ? .5 * rain : 0]]) {
    if (Math.abs(exact[k] - (values[n] ?? 0)) > 1) exact[k] = values[n] ?? 0
    exact[k] = Math.max(0, Math.min(100, exact[k] + d)); const r = Math.round(exact[k]); if (r !== (values[n] ?? 0)) drift({ [n]: r }) }
  const v = values.Speed ?? 0; if (v > 0) { exact.km += v / 3600; exact.time += 1 / 60; exact.since += 1 / 60; exact.still = 0 } else if (++exact.still > 600) exact.since = 0
  drift({ TripKm: Math.min(255, Math.floor(exact.km)), TripTime: Math.min(510, Math.floor(exact.time / 2) * 2), SinceBreak: Math.min(510, Math.floor(exact.since / 2) * 2), TopSpeed: Math.max(values.TopSpeed ?? 0, v) }); show2()
}
const newTrip = () => { Object.assign(exact, { km: 0, time: 0, since: 0 }); drift({ TripKm: 0, TripTime: 0, SinceBreak: 0, TopSpeed: 0 }) }

const D = $('drive'), el = (tag, props = {}, ...kids) => { const e = Object.assign(document.createElement(tag), props); e.append(...kids); return e }, redo = []
function show2() { redo.forEach(f => f()) }
const section = (title, now, ...kids) => { const b = el('b'), h = el('h3', {}, typeof title === 'string' ? title : title(), b), s = el('section', {}, h, ...kids); if (typeof title !== 'string') redo.push(() => h.firstChild.textContent = title()); if (now) redo.push(() => b.textContent = now()); D.append(s); return s }
/** Shown only while [when] holds: a petrol car has no charger, an electric one no fuel flap. */
const only = (when, e) => { redo.push(() => e.hidden = !when()); return e }
const key = (text, act, on) => { const b = el('button', { type: 'button', onclick: act }, text); if (on) redo.push(() => b.setAttribute('aria-pressed', !!on())); return b }
const row = (two, ...b) => el('div', { className: two ? 'row two' : 'row' }, ...b)
section('With the key', () => values.Locked ? 'Locked' : 'Unlocked', row(true,
  key('Get in', () => { if (values.SeatedDriver === 0) newTrip(); talk.set({ SeatedDriver: 1, Rider: 0, Locked: 0 }) }), key('Lock and leave', () => leave(0)), key('Leave a child', () => leave(1)), key('Leave a pet', () => leave(2))))
function leave(rider) {
  const shut = Object.fromEntries(['DoorDriver', 'DoorPassenger', 'DoorRearLeft', 'DoorRearRight'].filter(n => values[n]).map(n => [n, 0]))
  talk.set({ ...shut, Speed: 0, Gear: 0, SeatedDriver: 0, SeatedPassenger: 0, SeatedRearLeft: 0, SeatedRearMiddle: 0, SeatedRearRight: 0, Rider: rider, Locked: 1 }); drive()
}
/** Somebody comes with a cable, or takes it out: 0 none, 1 wall box, 2 fast charger. It charges at once unless a time is set. */
function plugged(kind, now) {
  const start = kind && values.Fuel < values.ChargeLimit && (now || kind === 2 || values.ChargeStart >= 1440)
  talk.set({ PluggedIn: kind, Charging: start ? 1 : 0, CableLocked: 1, ...(kind ? { ChargePort: 1, Speed: 0, Gear: 0, PowerOut: 0 } : { ChargePort: 0, ChargePower: 0 }) }); drive(); level()
}
only(electric, section('Charger', () => values.Charging ? `${Math.round(values.ChargePower)} kW, ${Math.round(values.Fuel)}%` : values.PluggedIn && values.ChargeStart < 1440 ? `Waits until ${clock(values.ChargeStart)}` : values.PluggedIn ? values.Fuel >= values.ChargeLimit ? 'Charged' : 'Not charging' : 'No cable', row(false, ...['Unplug', 'Wall box', 'Fast'].map((n, i) => key(n, () => plugged(i), () => (values.PluggedIn ?? 0) === i)))))
section(() => electric() ? 'Battery' : 'Fuel', () => `${Math.round(values.Fuel)}%`, row(false, ...[12, 40, 80, 100].map(p => key(`${p}%`, () => talk.set({ Fuel: p }), () => Math.round(values.Fuel) === p))))
// As seen from behind: the passenger on the left, the driver on the right (the other way round for a driver on the left).
const SEATS = [['Passenger', 'Passenger'], null, ['Driver', 'Driver'], ['RearLeft', 'Rear left'], ['RearMiddle', 'Middle'], ['RearRight', 'Rear right']]
section('Who sits where', () => 'Tap for the belt', el('div', { className: 'seats' }, ...SEATS.map(s => {
  if (!s) return el('span'); const [n, name] = s, small = el('small'), b = el('button', { type: 'button', onclick: () => { const sits = values['Seated' + n] === 1, on = values['Belt' + n] !== 0; talk.set(!sits ? { ['Seated' + n]: 1, ['Belt' + n]: 1, Rider: 0 } : on ? { ['Belt' + n]: 0 } : { ['Seated' + n]: 0, ['Belt' + n]: 1 }) } }, name, small)
  redo.push(() => { const sits = values['Seated' + n] === 1, on = values['Belt' + n] !== 0; small.textContent = !sits ? 'Empty' : on ? 'Belt on' : 'Belt open'; b.className = !sits ? '' : on ? 'on' : 'off'; b.setAttribute('aria-label', `${name}: ${small.textContent}`) }); return b })))
section('Rain', null, row(false, ...['None', 'Light', 'Steady', 'Heavy'].map((n, i) => key(n, () => talk.set({ Rain: i }), () => (values.Rain ?? 0) === i))))
section('Mist on the glass', () => `${values.MistFront ?? 0}% front, ${values.MistRear ?? 0}% rear`, row(false, key('Mist up', () => talk.set({ MistFront: 100, MistRear: 100 })), key('Clear', () => talk.set({ MistFront: 0, MistRear: 0 }))))
section('Tyres', () => { const l = ['TyreFrontLeft', 'TyreFrontRight', 'TyreRearLeft', 'TyreRearRight'].map(n => values[n] ?? 3); return `${Math.min(...l).toFixed(1)} bar at the lowest` }, row(true, ...[['TyreFrontLeft', 'Front left'], ['TyreFrontRight', 'Front right'], ['TyreRearLeft', 'Rear left'], ['TyreRearRight', 'Rear right']].map(([n, name]) => { const b = key('', () => talk.set({ [n]: values[n] < 2.4 ? 3 : 1.8 }), () => values[n] < 2.4); redo.push(() => b.textContent = `${name} ${(values[n] ?? 3).toFixed(1)}`); return b })))
section('This trip', () => `${values.TripKm ?? 0} km, ${values.SinceBreak ?? 0} min without a break`, row(false, key('Two hours later', () => { exact.km += 128; exact.time += 120; exact.since = Math.max(exact.since, 0) + 120; talk.set({ TripKm: Math.min(255, Math.floor(exact.km)), TripTime: Math.min(510, Math.floor(exact.time / 2) * 2), SinceBreak: Math.min(510, Math.floor(exact.since / 2) * 2), TopSpeed: Math.max(98, values.TopSpeed ?? 0) }) }), key('New trip', newTrip)))
section('Turn signals', null, row(false, key('Left', () => talk.set({ TurnSignal: values.TurnSignal === 1 ? 0 : 1 }), () => values.TurnSignal === 1), key('Hazard', () => flip('Hazard'), () => values.Hazard === 1), key('Right', () => talk.set({ TurnSignal: values.TurnSignal === 2 ? 0 : 2 }), () => values.TurnSignal === 2)))
const petrol = () => !electric()
section('Open or fold', null, row(true, only(petrol, key('Bonnet', () => flip('Bonnet'), () => values.Bonnet === 1)), only(petrol, key('Fuel flap', () => flip('FuelFlap'), () => values.FuelFlap === 1)), only(electric, key('Front boot', () => flip('Frunk'), () => values.Frunk === 1)), only(electric, key('Charge port', () => values.PluggedIn ? plugged(0) : flip('ChargePort'), () => values.ChargePort === 1)), ...[['Glovebox', 'Glovebox'], ['Boot', 'Boot'], ['Sunroof', 'Sunroof'], ['MirrorsFolded', 'Mirrors in']].map(([n, name]) => key(name, () => flip(n), () => values[n] === 1))))
section('Outside', () => `${Math.round(values.Outside ?? 30)}°C`, (() => { const i = el('input', { type: 'range', min: -5, max: 48, oninput: () => drift({ Outside: +i.value }) }); i.setAttribute('aria-label', 'Outside temperature'); redo.push(() => { i.value = values.Outside ?? 30; i.style.setProperty('--at', (i.value - -5) / 53 * 100 + '%') }); return i })())
for (const n of ['drive', 'bus']) $('t-' + n).onclick = () => { for (const k of ['drive', 'bus']) { $(k).hidden = k !== n; $('t-' + k).setAttribute('aria-selected', k === n) } }
show2()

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
car.set(values, true); name(car.car); show2(); drive(); views('auto'); state(); again()
car.onTouch = () => { touched = performance.now(); back = 0 }
let down = null
$('view').addEventListener('pointerdown', e => down = [e.clientX, e.clientY]); $('view').addEventListener('pointerup', e => { if (down && Math.hypot(e.clientX - down[0], e.clientY - down[1]) < 5) hand(car.pick(e.clientX, e.clientY)); down = null })
let over = 0; $('view').addEventListener('pointermove', e => { if (e.buttons || performance.now() - over < 140) return; over = performance.now(); $('view').style.cursor = car.pick(e.clientX, e.clientY) ? 'pointer' : '' })
new ResizeObserver(() => car.size()).observe($('view'))
setInterval(() => { talk.tick() }, 200); setInterval(() => { rate = heard; heard = 0; state(); if (!sim) level(); else show2() }, 1000)
if (sim) { car.side(false); document.body.classList.add('sim'); new EventSource('/api/gem/stream').onmessage = e => fromSim(JSON.parse(e.data)) }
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
