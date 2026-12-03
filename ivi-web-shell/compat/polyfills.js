/* Polyfills for older Android System WebView builds on head units (loaded as a classic script before the app).
 * Covers the newer built-ins the prototype's code calls; syntax is lowered separately at build time. */
(function () {
  var g = typeof globalThis !== 'undefined' ? globalThis : typeof self !== 'undefined' ? self : window;
  if (typeof globalThis === 'undefined') g.globalThis = g;
  function def(obj, name, fn) { if (obj && !obj[name]) Object.defineProperty(obj, name, { value: fn, writable: true, configurable: true }); }
  function at(i) { var n = this.length; i = Math.trunc(i) || 0; if (i < 0) i += n; return i < 0 || i >= n ? undefined : this[i]; }
  def(Array.prototype, 'at', at); def(String.prototype, 'at', at);
  if (typeof Int8Array !== 'undefined') def(Object.getPrototypeOf(Int8Array.prototype), 'at', at);
  def(Array.prototype, 'flat', function flat(d) {
    d = d === undefined ? 1 : Math.floor(d);
    return d < 1 ? Array.prototype.slice.call(this) : Array.prototype.reduce.call(this, function (a, v) { return a.concat(Array.isArray(v) ? flat.call(v, d - 1) : v); }, []);
  });
  def(Array.prototype, 'flatMap', function (f, t) { return Array.prototype.map.call(this, f, t).flat(1); });
  def(Object, 'fromEntries', function (it) { var o = {}; Array.from(it).forEach(function (e) { o[e[0]] = e[1]; }); return o; });
  def(Object, 'hasOwn', function (o, k) { return Object.prototype.hasOwnProperty.call(o, k); });
  def(String.prototype, 'replaceAll', function (s, r) { return s instanceof RegExp ? this.replace(s, r) : this.split(s).join(r); });
  if (typeof g.queueMicrotask !== 'function') g.queueMicrotask = function (cb) { Promise.resolve().then(cb).catch(function (e) { setTimeout(function () { throw e; }); }); };
  if (typeof g.structuredClone !== 'function') g.structuredClone = function (v) { return v === undefined ? v : JSON.parse(JSON.stringify(v)); };
})();
