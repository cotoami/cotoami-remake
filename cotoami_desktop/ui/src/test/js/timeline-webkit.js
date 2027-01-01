// Dedicated, single-use WKWebView. Instrument native ownership without keeping
// detached nodes alive. No private WebKit collection hooks or timeouts as GC proof.
const check = (ok, message) => { if (!ok) throw Error(message) }
const frame = () => new Promise(resolve => requestAnimationFrame(resolve))
async function until(predicate, label) {
  const start = performance.now()
  while (!predicate()) {
    check(performance.now() - start < 5000, label)
    await frame()
  }
}
const watched = {}
globalThis.track = (name, object) => (watched[name] ??= []).push(new WeakRef(object))
let messages = 0, local = 0
globalThis.delivered = () => messages++
globalThis.enqueued = () => local++
const counts = {ResizeObserver: 0, IntersectionObserver: 0}
for (const name of Object.keys(counts)) {
  const Native = window[name]
  window[name] = class extends Native {
    targets = new Set()
    observe(target, ...args) {
      super.observe(target, ...args)
      if (!this.targets.has(target)) counts[name]++
      this.targets.add(target)
    }
    unobserve(target) {
      super.unobserve(target)
      if (this.targets.delete(target)) counts[name]--
    }
    disconnect() {
      super.disconnect()
      counts[name] -= this.targets.size
      this.targets.clear()
    }
  }
}
const urls = new Set()
const create = URL.createObjectURL.bind(URL)
const revoke = URL.revokeObjectURL.bind(URL)
URL.createObjectURL = blob => {
  const url = create(blob)
  urls.add(url)
  return url
}
URL.revokeObjectURL = url => { urls.delete(url); revoke(url) }

// Count native listeners on the list descendants only. React delegates on
// the outer host, which is collected with the root.
const listeners = new WeakMap()
let active = 0
for (const op of ["add", "remove"]) {
  const method = op + "EventListener"
  const original = EventTarget.prototype[method]
  EventTarget.prototype[method] = function(type, callback, ...options) {
    if (this instanceof Element && this.matches("button,dialog,.image-pan,img,article,a")) {
      let events = listeners.get(this)
      if (!events) listeners.set(this, events = new Map())
      if (!events.has(type)) events.set(type, new Set())
      const callbacks = events.get(type)
      if (op === "add" && !callbacks.has(callback)) { callbacks.add(callback); active++ }
      if (op === "remove" && callbacks.delete(callback)) active--
    }
    return original.call(this, type, callback, ...options)
  }
}

// Hold just one object per visit during a diagnostic round. This tests
// which detached owners keep other objects reachable, independent of GC timing.
const held = []
const controls = ["host", "row", "dialog", "animation", "dispatch", "dispose", "scope", "none"]
const paths = ["runtime", "gate", "enqueue", "view", "program", "released", "dispose", "none"]
const closures = ["inline", "isolated", "dispatch", "dispose", "inline", "isolated", "released", "none"]
async function visit(finish, hold = "none") {
  const scope = {}
  track("scope", scope)
  let host = document.body.appendChild(document.createElement("div"))
  const image = new Blob(['<svg xmlns="http://www.w3.org/2000/svg" width="16" height="16"/>'],
    {type:"image/svg+xml"})
  globalThis.timelinePaths = {}
  await mountRows(host, image)
  const find = selector => host.querySelector(selector)
  await until(() => find(".zoomable-image"), "mount")
  let row = find(".post")
  let trigger = find(".select-check-box")
  track("row", row)
  track("other", host.querySelectorAll(".post")[22])
  track("control", document.createElement("section"))
  track("trigger", trigger)
  track("host", host)
  check(counts.IntersectionObserver === 1 && urls.size === 1, "offscreen diagram and preview")
  for (let i = 1; i <= 20; i++) {
    changeRows(i)
    await until(() => find('[data-flip-id="1"] p')?.textContent === "revision-" + i, "edit")
  }
  find(".content-toggle").click()
  await until(() => row.querySelector(".details"), "local expansion")
  const before = messages
  trigger.click()
  check(messages === before + 1, "positive event control")
  find(".zoomable-image").click()
  await until(() => find("dialog[open] img")?.naturalWidth, "viewer")
  let dialog = find("dialog")
  track("dialog", dialog)
  check(counts.ResizeObserver === 2 && active > 200, "attached owners")
  const peak = active
  changeRows(21)
  await until(() => find('[data-flip-id="201"]'), "prepend")
  let motion = row.getAnimations()
  let owners = { host, row, dialog, animation: motion[0], dispatch: changeRows, dispose: disposeRows, scope }
  for (const key of ["animation", "dispatch", "dispose"]) {
    if (owners[key]) track(key, owners[key])
  }
  if (hold !== "none" && hold !== "released") {
    const value = owners[hold] ?? globalThis.timelinePaths[hold]
    check(value, "missing hold " + hold)
    held.push(value)
  }
  track("inline", globalThis.timelinePaths.inline)
  delete globalThis.timelinePaths
  const reduced = matchMedia("(prefers-reduced-motion: reduce)").matches
  check(reduced || motion.length, "in flight")
  if (finish) {
    await Promise.all(motion.map(a => a.finished))
    await until(() => motion.every(a => !a.onfinish && !a.oncancel), "finish callbacks")
  }
  let released = disposeRows()
  track("released", released)
  if (hold === "released") held.push(released)
  await released
  delete globalThis.changeRows
  delete globalThis.disposeRows
  host.remove()
  const submitted = local
  trigger.click()
  dialog.dispatchEvent(new Event("cancel"))
  await frame()
  await frame()
  check(!dialog.open && !host.childNodes.length && messages === before + 1 &&
    submitted === local, "stale event")
  check(motion.every(a => !a.onfinish && !a.oncancel &&
    !a.timeline && a.playState === "idle"), "animation leak")
  check(!active && !counts.ResizeObserver && !counts.IntersectionObserver && !urls.size,
    JSON.stringify({active, counts, urls: urls.size}))
  const result = {hold, finish, peak, active, motion: motion.length, ...counts, urls: urls.size}
  // Keep scope as an independent sentinel for retention of this async frame.
  if (globalThis.timelineOwnership === "clear") {
    owners = released = motion = dialog = trigger = row = host = null
  }
  return result
}

async function run() {
  const rounds = []
  const diagnostic = globalThis.timelineOwnership === "closures" ? closures :
    globalThis.timelineOwnership === "paths" ? paths :
    globalThis.timelineOwnership === true ? controls : null
  for (let i = 0; i < 8; i++) rounds.push(await visit(i % 2 === 1, diagnostic ? diagnostic[i] : "none"))
  // Give the engine opportunities to collect, without assuming deterministic GC.
  async function sample() {
    for (let i = 0; i < 180; i++) {
      const pressure = Array.from({length: 90000}, (_, index) => ({index}))
      await frame()
      check(pressure.length === 90000, "allocation")
    }
    return Object.fromEntries(Object.entries(watched).map(([key, refs]) =>
      [key, refs.flatMap((ref, index) => ref.deref() ? [index] : [])]))
  }
  const first = await sample()
  held.length = 0
  // Leave the deref job before checking the same visit IDs again.
  await new Promise(resolve => setTimeout(resolve, 1500))
  const later = await sample()
  // If a graph is still reachable, check whether it survives another
  // set of visits or whether only the most recent mount remains.
  let revisited
  if (Object.values(later).some(ids => ids.length)) {
    for (let i = 0; i < 8; i++) rounds.push(await visit(i % 2 === 1))
    revisited = await sample()
  }
  const survivors = Object.fromEntries(Object.entries(revisited ?? later).map(([key, ids]) => [key, ids.length]))
  return {rounds, first, later, revisited, survivors, messages, local}
}
run().then(data => document.body.setAttribute("result", "events=" + JSON.stringify(data)),
  error => document.body.setAttribute("result", String(error)))
