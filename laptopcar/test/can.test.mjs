import test from 'node:test'; import assert from 'node:assert/strict'; import fs from 'node:fs'
import { Frame, Table, CarTalk } from '../src/can.js'; import { slcan, candle, openSerial, openCandle, outbox } from '../src/adapter.js'
const T = () => new Table(JSON.parse(fs.readFileSync(new URL('../can-table.json', import.meta.url))))
const hex = b => Buffer.from(b).toString('hex').toUpperCase(), str = b => Buffer.from(b).toString()
const f = Frame.of(0x2A0, [70, 0, 100, 5], 9)

// The same bytes as in the app's own tests (CanTest.kt), so both ends agree.
test('both adapter languages, byte for byte as the app writes them', () => {
  assert.equal(str(slcan.encode(f)), 't2A0846006405000009B8\r')
  assert.equal(hex(candle.encode(f, 3)), '03000000A00200000800000046006405000009B8')
  const rx = candle.encode(f, 0xFFFFFFFF); assert.deepEqual(candle.decode(new DataView(rx.buffer)), f); assert.equal(candle.decode(new DataView(candle.encode(f, 1).buffer)), null)
  const all = Buffer.concat([Buffer.from('\rz\rV1013\r\x07'), slcan.encode(f), Buffer.from('t2A08460064\r'), slcan.encode(f).slice(0, -1), Buffer.from('1A2B\r')])
  for (const n of [1, 3, 20, 500]) { const r = slcan.reader(), out = []; for (let i = 0; i < all.length; i += n) out.push(...r(all.subarray(i, i + n))); assert.deepEqual(out, [f, f]) }
})
test('speed settings equal the app\'s for every chip', () => {
  const lim = (clock, t1, t2, j, d) => new DataView(candle.ints(0, clock, 1, t1, 1, t2, j, 1, d, 1).buffer)
  assert.equal(hex(candle.timing(lim(48e6, 16, 8, 4, 1024))), '0600000007000000020000000100000006000000')
  assert.equal(hex(candle.timing(lim(170e6, 256, 128, 128, 512))), '4A0000004A000000150000000A00000002000000')
  assert.equal(hex(candle.timing(lim(80e6, 256, 128, 128, 512))), '4500000046000000140000000A00000001000000')
})

const car = () => { let time = 0; const out = [], did = [], screens = []; const t = T(); const c = new CarTalk(t, { WindowDriver: 0 }, { put: x => out.push(x), changed: (v, m, by) => did.push([v, by]), screen: x => screens.push(x), clock: () => time }); return { c, t, out, did, screens, go: ms => time += ms, take: () => out.splice(0) } }
test('asks for the settings, takes them, then reports every second', () => {
  const { c, t, take, go, did, screens } = car()
  c.tick(); const own = t.messages.filter(m => m.fromCar).map(m => (m.id + 0x400).toString(16).toUpperCase()); assert.deepEqual(take().map(x => x.name), ['500', ...own], 'how it drives and what it sees is said at once'); go(100)
  c.heard(Frame.of(0x100, [0], 0)); assert.deepEqual(take().map(x => [x.name, x.data[0]]), [['500', 1]]); assert.ok(c.linked)
  const want = { WindowDriver: 30, TempDriver: 22.5, BackrestDriver: 10, FogRear: 1, Headlights: 3, MoodBlue: 255 }
  for (const m of t.messages) if (!m.fromCar) c.heard(Frame.of(m.id, t.payload(m, want), 1))
  for (const [k, v] of Object.entries(want)) assert.equal(c.v[k], v, k)
  assert.equal(c.needs, false); assert.equal(take().length, t.messages.length - own.length, 'each one answered'); assert.ok(did.length)
  go(1001); c.tick(); const r = take(); assert.equal(r[0].data[0], 0); assert.equal(r.length, t.messages.length + 1); c.tick(); assert.equal(take().length, 0)
  go(200); take(); c.heard(Frame.of(0x100, [2, 9], 0)); assert.equal(c.needs, true, 'another app took over: its settings count now'); assert.deepEqual([...take()[0].data.slice(0, 2)], [1, 9], 'and it is told that it was heard'); assert.deepEqual(screens, [{ left: false, car: 0 }, { left: true, car: 0 }])
  c.heard(Frame.of(0x100, [2, 9, 3], 0)); assert.deepEqual(screens.at(-1), { left: true, car: 3 }, 'another car was selected')
  take(); c.heard(Frame.of(0x2A0, [0], 0)); go(900); c.heard(Frame.of(0x100, [2, 9, 3], 0)); assert.equal(c.needs, true); go(900); c.heard(Frame.of(0x100, [2, 9, 3], 0)); assert.equal(c.needs, false, 'an older app that knows fewer messages is enough')
  go(5000); assert.ok(!c.linked); c.heard(Frame.of(0x100, [0], 0)); assert.equal(c.needs, true, 'after a silence the screen\'s settings count again')
})
test('by hand at the car, and nonsense on the bus', () => {
  const { c, take, did } = car(); c.set({ DoorDriver: 1, Locked: 0 }); assert.deepEqual(take().map(x => x.name), ['6B0', '6B4']); assert.equal(did[0][1], 'car')
  const bad = Frame.of(0x2A0, [70], 0); bad.data[0] = 1; assert.equal(c.heard(bad), null); assert.equal(c.heard(Frame.of(0x123, [1], 0)), null); assert.equal(c.heard(Frame.of(0x210, [3, 50], 0)), null)
})
test('a value nobody has set yet is zero, not the lowest one', () => { const t = T(), m = t.byId.get(0x354); assert.deepEqual([...t.payload(m, {})], [0, 0, 40, 40, 0, 0]) })
test('words for people', () => { const t = T(); assert.equal(t.say(t.byId.get(0x2A0), { WindowDriver: 30 }), 'Driver window 30%'); assert.equal(t.say(t.byId.get(0x220), { Headlights: 3 }), 'Headlights on'); assert.equal(t.say(t.byId.get(0x310), { TempDriver: 22.5 }), 'Driver temperature 22.5°C') })

test('a slow way out never falls behind', async () => {
  const wrote = []; let free; const send = outbox(l => { wrote.push(l.map(x => x.name + x.data[0])); return new Promise(k => free = k) }), say = (id, v) => send(Frame.of(id, [v], 0)), turn = () => new Promise(k => setTimeout(k, 1))
  say(0x6A0, 1); say(0x6B0, 1); await turn(); for (let v = 2; v < 60; v++) { say(0x6A0, v); say(0x6B0, v) }
  assert.deepEqual(wrote, [['6A01', '6B01']]); free(); await turn(); assert.deepEqual(wrote[1], ['6A059', '6B059'], 'only the newest'); free(); await turn(); assert.equal(wrote.length, 2)
  say(0x6A0, 7); await turn(); assert.deepEqual(wrote[2], ['6A07'])
})
test('a serial port that speaks slcan', async () => {
  const wrote = []; let feed; const got = []
  const port = { async open() { this.readable = new ReadableStream({ start(c) { feed = c } }); this.writable = new WritableStream({ write(b) { wrote.push(str(b)) } }) } }
  let gone = 0; const a = await openSerial(port, { got: x => got.push(x), gone: () => gone++ }); a.send(f); await new Promise(k => setTimeout(k, 30))
  assert.deepEqual(wrote, ['C\r', 'S6\r', 'O\r', 't2A0846006405000009B8\r'])
  feed.enqueue(slcan.encode(f).slice(0, 7)); feed.enqueue(slcan.encode(f).slice(7)); await new Promise(k => setTimeout(k, 10)); assert.deepEqual(got, [f])
  port.readable = null; feed.close(); await new Promise(k => setTimeout(k, 10)); assert.equal(gone, 1)
})
test('a candleLight device', async () => {
  const log = [], got = []; let give; const inn = [candle.encode(f, 0xFFFFFFFF)]
  const dev = { configuration: { interfaces: [{ interfaceNumber: 0, alternate: { endpoints: [{ type: 'bulk', direction: 'in', endpointNumber: 1 }, { type: 'bulk', direction: 'out', endpointNumber: 2 }] } }] }, async open() {}, async claimInterface(n) { log.push('claim ' + n) },
    async controlTransferOut(s, d) { log.push(`${s.request} ${s.value} ${hex(d)}`); return { status: 'ok' } }, async controlTransferIn(s, n) { log.push(`read ${s.request} ${n}`); return { data: new DataView(candle.ints(0, 170e6, 1, 256, 1, 128, 128, 1, 512, 1).buffer) } },
    async transferOut(e, b) { log.push(`out ${e} ${hex(b)}`) }, async transferIn() { const b = inn.shift(); if (b) return { data: new DataView(b.buffer) }; await new Promise(k => give = k); throw new Error('unplugged') } }
  let gone = 0; const a = await openCandle(dev, { got: x => got.push(x), gone: () => gone++ }); a.send(f); await new Promise(k => setTimeout(k, 10))
  assert.deepEqual(log, ['claim 0', '0 1 EFBE0000', 'read 4 40', '2 0 0000000000000000', '1 0 4A0000004A000000150000000A00000002000000', '2 0 0100000000000000', 'out 2 00000000A00200000800000046006405000009B8']); assert.deepEqual(got, [f])
  give(); await new Promise(k => setTimeout(k, 10)); assert.equal(gone, 1)
})
