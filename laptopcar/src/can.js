// CAN messages and the car's half of the conversation. The list of messages comes from the app (can-table.json).

export class Frame {
  constructor(id, data) { this.id = id; this.data = data }
  static of(id, payload, counter) {
    const d = new Uint8Array(8); d.set(payload.slice(0, 6)); d[6] = counter & 15
    d[7] = d.subarray(0, 7).reduce((a, b) => a + b, 0)
    return new Frame(id, d)
  }
  get ok() { return this.data.length === 8 && this.data[7] === (this.data.subarray(0, 7).reduce((a, b) => a + b, 0) & 255) }
  get hex() { return [...this.data].map(x => x.toString(16).padStart(2, '0')).join('').toUpperCase() }
  get name() { return this.id.toString(16).padStart(3, '0').toUpperCase() }
}

export class Table {
  constructor(json) {
    Object.assign(this, json)
    this.byId = new Map(this.messages.map(m => [m.id, m])); this.of = new Map()
    for (const m of this.messages) for (const x of m.signals) this.of.set(x.name, m)
  }
  message(id) { return this.byId.get(id >= this.report ? id - this.report : id) }
  payload(m, v) {
    const d = new Uint8Array(6)
    for (const x of m.signals) {
      const raw = Math.max(0, Math.min(x.max, Math.round(((v[x.name] ?? 0) - x.offset) / x.scale)))
      if (x.bit >= 0) d[x.at] |= raw << x.bit; else d[x.at] = raw
    }
    return d
  }
  /** The values in message m that differ from v. */
  read(m, data, v) {
    const now = this.payload(m, v), out = {}
    for (const x of m.signals) {
      const of = d => x.bit >= 0 ? d[x.at] >> x.bit & 1 : Math.min(d[x.at], x.max)
      if (of(data) !== of(now)) out[x.name] = of(data) * x.scale + x.offset
    }
    return out
  }
  say(m, changed) {
    const unit = { C: '°C', deg: '°', '%': '%', '': '' }
    const l = m.signals.filter(x => x.name in changed).map(x => `${x.label} ${x.unit === 'min of day' ? clock(changed[x.name]) : x.words[changed[x.name]] ?? +changed[x.name].toFixed(1) + (unit[x.unit] ?? ' ' + x.unit)}`).join(', ')
    return l && l[0].toUpperCase() + l.slice(1)
  }
}

/** A minute of the day as people say it, or "off". */
export const clock = m => m >= 1440 ? 'off' : `${(Math.floor(m / 60) + 11) % 12 + 1}:${String(m % 60).padStart(2, '0')} ${m < 720 ? 'AM' : 'PM'}`

/** The car on the bus: does what the screen asks, reports it, and tells the screen what was done by hand. */
export class CarTalk {
  /** screen({ left, car }): which side the connected screen's driver sits on, and the number of the car it shows. */
  constructor(table, values, { put, changed, screen = () => {}, clock = () => performance.now() }) {
    Object.assign(this, { t: table, v: values, put, changed, screen, clock })
    this.needs = true; this.got = new Set(); this.gotAt = 0; this.visit = -1; this.screenAt = -1e9; this.saidAt = -1e9; this.n = 0
  }
  get linked() { return this.clock() - this.screenAt < 3000 }
  #send(id, payload) { this.put(Frame.of(id, payload, this.n++)) }
  report(m) { this.#send(m.id + this.t.report, this.t.payload(m, this.v)) }
  #alive() { this.saidAt = this.clock(); this.#send(this.t.alive + this.t.report, [this.needs ? 1 : 0, Math.max(0, this.visit)]) }

  /** Returns what a message changed, or null when it isn't one for the car. */
  heard(f) {
    if (!f.ok || f.id >= this.t.report) return null
    if (f.id === this.t.alive) {
      // The screen is back after a silence, or it is another one (the second app): its settings count, so ask for all.
      if (!this.linked || this.visit !== f.data[1]) { this.needs = true; this.got.clear(); this.visit = f.data[1]; this.car = f.data[2]; this.screen({ left: (f.data[0] & 2) > 0, car: f.data[2] }) }
      else if (this.car !== f.data[2]) { this.car = f.data[2]; this.screen({ left: (f.data[0] & 2) > 0, car: f.data[2] }) }
      // An older app knows fewer messages than this page: once they stop coming, that was all of them.
      else if (this.needs && this.got.size && this.clock() - this.gotAt > 1500) { this.needs = false; this.got.clear() }
      this.screenAt = this.clock()
      if (this.needs) this.#alive()
      return {}
    }
    const m = this.t.byId.get(f.id); if (!m || m.fromCar) return null
    const c = this.t.read(m, f.data, this.v)
    Object.assign(this.v, c)
    this.gotAt = this.clock()
    if (this.needs && this.got.add(m.id).size === this.t.messages.filter(x => !x.fromCar).length) { this.needs = false; this.got.clear() }
    this.report(m)
    if (Object.keys(c).length) this.changed(c, m, 'screen')
    return c
  }

  /** Something done at the car itself. */
  set(values) {
    const touched = new Set()
    for (const [k, x] of Object.entries(values)) if (this.v[k] !== x) { this.v[k] = x; touched.add(this.t.of.get(k)) }
    for (const m of touched) { this.report(m); this.changed(Object.fromEntries(m.signals.filter(x => x.name in values).map(x => [x.name, this.v[x.name]])), m, 'car') }
  }

  /** Call a few times a second. */
  tick() {
    if (this.clock() - this.saidAt < 1000) return
    this.#alive()
    for (const m of this.t.messages) if (!this.needs || m.fromCar) this.report(m)
  }
}
