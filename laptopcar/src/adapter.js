// The USB-CAN adapter on this laptop, straight from the browser (Chrome or Edge). The same boards come with one of two
// firmwares: slcan shows up as a serial port, candleLight as a USB device. Both run the bus at 500 kbit/s.
import { Frame } from './can.js'

const text = s => new TextEncoder().encode(s), wait = ms => new Promise(k => setTimeout(k, ms))
export const SLCAN_IDS = [[0x16D0, 0x117E], [0xAD50, 0x60C4]]
export const CANDLE_IDS = [[0x1D50, 0x606F], [0x1209, 0x2323], [0x1CD2, 0x606F], [0x16D0, 0x10B8]]

export const slcan = {
  // Never an empty line: the original firmware repeats its last message on one.
  open: ['C\r', 'S6\r', 'O\r'],
  encode: f => text(`t${f.name}8${f.hex}\r`),
  reader() {
    let line = ''
    return bytes => {
      const out = []
      for (const b of bytes) {
        if (b === 13 || b === 7 || b === 10) { const m = /^t([0-9A-F]{3})8([0-9A-F]{16})/i.exec(line); if (m) out.push(new Frame(parseInt(m[1], 16), Uint8Array.from(m[2].match(/../g), x => parseInt(x, 16)))); line = '' }
        else if (line.length < 160) line += String.fromCharCode(b)
      }
      return out
    }
  },
}

export const candle = {
  ints: (...v) => new Uint8Array(Uint32Array.from(v).buffer),
  /** Exactly 500 kbit/s from this chip's clock, sampled as close to 87.5 % as it can. limits: its answer to request 4. */
  timing(limits, rate = 500000) {
    const l = Array.from({ length: 10 }, (_, i) => limits.getUint32(i * 4, true)), [, clock, min1, max1, min2, max2, jump, minDiv, maxDiv, inc] = l
    let best = null, worst = 9
    for (let div = Math.max(1, minDiv); div <= maxDiv && clock / div >= rate; div += Math.max(1, inc)) {
      if (clock % (div * rate)) continue
      const parts = clock / (div * rate), second = Math.min(max2, Math.max(min2, Math.round(parts * .125))), first = parts - 1 - second
      if (first < min1 || first > max1) continue
      const off = Math.abs((1 + first) / parts - .875)
      if (off < worst - 1e-9) { worst = off; best = [first >> 1, first - (first >> 1), second, Math.max(1, Math.min(jump, second >> 1)), div] }
    }
    return best && candle.ints(...best)
  },
  encode(f, echo) { const b = new Uint8Array(20), d = new DataView(b.buffer); d.setUint32(0, echo, true); d.setUint32(4, f.id, true); b[8] = 8; b.set(f.data, 12); return b },
  decode(d) {
    if (d.byteLength < 20 || d.getUint32(0, true) !== 0xFFFFFFFF) return null // our own message coming back
    const id = d.getUint32(4, true); if (id > 0x7FF || d.getUint8(8) !== 8 || d.getUint8(10) & 2) return null
    return new Frame(id, new Uint8Array(d.buffer.slice(d.byteOffset + 12, d.byteOffset + 20)))
  },
}

/**
 * Messages on their way out. They say how things are, so a newer one replaces an older one of its kind that still
 * waits: a laptop busy drawing never falls behind. Whatever waits goes out together.
 */
export function outbox(write, most = 10) {
  const waiting = new Map(); let busy = false
  const run = async () => {
    while (waiting.size) { const l = [...waiting.values()].slice(0, most); l.forEach(f => waiting.delete(f.id)); try { await write(l) } catch { } }
    busy = false
  }
  return f => { waiting.delete(f.id); waiting.set(f.id, f); if (!busy) { busy = true; queueMicrotask(run) } }
}

/** Opens a serial port that speaks slcan. */
export async function openSerial(port, { got, gone }) {
  await port.open({ baudRate: 115200 })
  const w = port.writable.getWriter(); let open = true
  for (const c of slcan.open) { await w.write(text(c)); await wait(20) }
  // Ten lines fit into the four packets the firmware can hold at once; then a short pause.
  const send = outbox(async l => { if (!open) return; await w.write(text(l.map(f => new TextDecoder().decode(slcan.encode(f))).join(''))); await wait(4) })
  const end = () => { if (open) { open = false; gone() } }
  ;(async () => {
    const read = slcan.reader()
    while (open && port.readable) {
      const r = port.readable.getReader()
      try { for (;;) { const { value, done } = await r.read(); if (done) break; read(value).forEach(got) } } catch (e) { if (e.name === 'NetworkError' || !port.readable) break } finally { r.releaseLock() }
    }
    end()
  })()
  return { name: 'slcan adapter', send, end }
}

/** Opens an adapter with candleLight firmware. */
export async function openCandle(dev, { got, gone }) {
  await dev.open()
  if (!dev.configuration) await dev.selectConfiguration(1)
  const bulk = (a, dir) => a.endpoints.find(e => e.type === 'bulk' && e.direction === dir)
  const part = dev.configuration.interfaces.find(i => bulk(i.alternate, 'in') && bulk(i.alternate, 'out')); if (!part) throw new Error('This device has no CAN data lines')
  const n = part.interfaceNumber, from = bulk(part.alternate, 'in').endpointNumber, to = bulk(part.alternate, 'out').endpointNumber
  await dev.claimInterface(n)
  const what = (request, value) => ({ requestType: 'vendor', recipient: 'interface', request, value, index: n })
  const tell = async (request, value, data) => { const r = await dev.controlTransferOut(what(request, value), data); if (r.status !== 'ok') throw new Error('The adapter refused its set-up') }
  await tell(0, 1, candle.ints(0xBEEF))
  const limits = await dev.controlTransferIn(what(4, 0), 40), timing = limits.data?.byteLength >= 40 && candle.timing(limits.data); if (!timing) throw new Error('The adapter can\'t run at 500 kbit/s')
  await tell(2, 0, candle.ints(0, 0)).catch(() => {})
  await tell(1, 0, timing); await tell(2, 0, candle.ints(1, 0))
  let open = true, echo = 0
  const end = () => { if (open) { open = false; gone() } }
  ;(async () => { try { while (open) { const r = await dev.transferIn(from, 64); const f = r.data && candle.decode(r.data); if (f) got(f) } } catch { } end() })()
  // With nobody on the other end of the wires the adapter stops taking messages; then only the newest of each wait.
  return { name: dev.productName?.trim() || 'candleLight adapter', end, send: outbox(l => open && Promise.all(l.map(f => dev.transferOut(to, candle.encode(f, echo++ % 10))))) }
}

/** The adapter chosen last time, if it is still plugged in and allowed. */
export async function known() {
  const is = (l, a, b) => l.some(([x, y]) => x === a && y === b)
  const u = (await navigator.usb?.getDevices() ?? []).find(d => is(CANDLE_IDS, d.vendorId, d.productId)); if (u) return on => openCandle(u, on)
  const p = (await navigator.serial?.getPorts() ?? []).find(p => { const i = p.getInfo(); return is(SLCAN_IDS, i.usbVendorId, i.usbProductId) }); if (p) return on => openSerial(p, on)
}
/** Shows the browser's list of adapters. Must be called from a click. */
export async function chooseUsb() { const d = await navigator.usb.requestDevice({ filters: CANDLE_IDS.map(([vendorId, productId]) => ({ vendorId, productId })) }); return on => openCandle(d, on) }
export async function chooseSerial() { const p = await navigator.serial.requestPort(); return on => openSerial(p, on) }
