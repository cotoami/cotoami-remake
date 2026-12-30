import assert from "node:assert/strict"
import test from "node:test"
import { JSDOM } from "jsdom"
import { installMetrics, summarize } from "../../../assets/js/render-metrics.js"

function fixture(t) {
  const { window } = new JSDOM(`
    <section class="timeline"><div class="posts"><section data-flip-id="a">
      <article class="coto"><button class="select-check-box"></button>
        <button class="repost-coto"></button></article>
    </section></div></section>
    <section class="flow-input"><textarea></textarea></section>`)
  t.after(() => window.close())
  let time = 0
  const frames = new Set()
  window.performance.now = () => time
  window.requestAnimationFrame = cb => frames.add(cb) && cb
  window.cancelAnimationFrame = cb => frames.delete(cb)
  function advance(ms) { time += ms }
  function frame(ms) {
    advance(ms)
    for (const cb of [...frames]) {
      frames.delete(cb)
      cb(time)
    }
  }
  const metrics = installMetrics(window)
  metrics.start()
  const find = selector => window.document.querySelector(selector)
  function request(msg, valid = true) {
    metrics.update(msg)
    advance(2)
    metrics.updated(valid, 20)
    metrics.article()
    advance(3)
    return metrics.request()
  }
  return { window, metrics, find, frame, request, advance }
}

test("P5 waits for its revision, then two frames, and checks the row", t => {
  const { metrics, find, frame, request } = fixture(t)
  const msg = {}
  find("button").click()
  metrics.clicked(msg, "select", "a")
  metrics.commit(request({}))
  metrics.markdown()
  const target = request(msg)
  find("article").classList.add("selected")
  metrics.commit(target)
  frame(10)
  frame(16)
  const [row] = metrics.stop().samples
  assert.equal(row.status, "ok")
  assert.equal(row.commitMs, 10)
  assert.equal(row.durationMs, 36)
  assert.equal(row.queueMs, 5)
  assert.equal(row.updateMs, 4)
  assert.equal(row.viewMs, 6)
  assert.equal(row.commits, 2)
  assert.equal(row.articles, 2)
  assert.equal(row.markdown, 1)
  assert.equal(row.mounted, 1)
})

test("P7 reports debounce separately and never exports the content", t => {
  const { metrics, window, find, advance, request } = fixture(t)
  const field = find("textarea")
  field.value = "private draft"
  field.dispatchEvent(new window.Event("input", { bubbles: true }))
  advance(302)
  const msg = {}
  metrics.publish(msg, "flow", field.value)
  const revision = request(msg)
  advance(7)
  metrics.commit(revision)
  const [row] = metrics.stop().samples
  assert.equal(row.status, "ok")
  assert.equal(row.debounceMs, 302)
  assert.equal(row.durationMs, 12)
  assert.ok(!JSON.stringify(row).includes(field.value))
})

test("P8 distinguishes opening with focus and closing the dialog", t => {
  const { metrics, window, find, frame, request } = fixture(t)
  find(".repost-coto").click()
  const open = {}
  metrics.clicked(open, "open", "a")
  const modal = window.document.createElement("dialog")
  modal.className = "repost"
  modal.open = true
  modal.innerHTML = '<div class="repost-form"><input></div><button class="close"></button>'
  window.document.body.append(modal)
  find("input").focus()
  metrics.commit(request(open))
  frame(16)
  frame(16)
  find(".close").click()
  const close = {}
  metrics.clicked(close, "close", "")
  modal.remove()
  metrics.commit(request(close))
  frame(16)
  frame(16)
  assert.deepEqual(metrics.stop().samples.map(r => [r.action, r.status]),
    [["open", "ok"], ["close", "ok"]])
})

test("overlap and rejected updates are retained as failures", t => {
  const { metrics, find, request } = fixture(t)
  find("button").click()
  find("button").click()
  const msg = {}
  metrics.clicked(msg, "select", "a")
  request(msg, false)
  assert.deepEqual(metrics.stop().samples.map(r => r.status), ["overlap", "model-mismatch"])
  metrics.start()
  assert.deepEqual(metrics.stop().samples, [])
})

test("summary separates sizes, reports exclusions and uses nearest-rank p95", () => {
  const rows = Array.from({ length: 20 }, (_, i) =>
    ({ loaded: 20, status: "ok", durationMs: 20 - i }))
  const [small, large] = summarize([...rows,
    { loaded: 20, status: "timeout", durationMs: 5000 },
    { loaded: 200, status: "batched", durationMs: 50 }
  ])
  assert.equal(small.count, 20)
  assert.equal(small.excluded, 1)
  assert.equal(small.medianMs, 10.5)
  assert.equal(small.p95Ms, 19)
  assert.equal(small.maxMs, 20)
  assert.equal(large.count, 0)
  assert.equal(large.medianMs, null)
})

test("frame estimates use the idle median and stale callbacks cannot finish a new trial", t => {
  const { metrics, find, frame, request } = fixture(t)
  for (let i = 0; i <= 315; ++i) frame(16)
  find("button").click()
  const first = {}
  metrics.clicked(first, "select", "a")
  metrics.commit(request(first))
  frame(16)
  find("button").click()
  const next = {}
  metrics.clicked(next, "select", "a")
  find("article").classList.add("selected")
  metrics.commit(request(next))
  frame(48)
  frame(16)
  const { frameMs, samples } = metrics.stop()
  assert.equal(frameMs, 16)
  assert.equal(samples[0].status, "overlap")
  assert.equal(samples[1].durationMs, 69)
  assert.equal(samples[1].missedFrames, 2)
})

test("P7 flags replaced drafts and later commits instead of reporting a fast sync", t => {
  const { metrics, window, find, request } = fixture(t)
  const field = find("textarea")
  field.value = "current"
  const input = () => field.dispatchEvent(new window.Event("input", { bubbles: true }))
  input()
  metrics.publish({}, "flow", "old")
  input()
  const msg = {}
  metrics.publish(msg, "flow", field.value)
  request(msg)
  metrics.commit(request({}))
  const result = metrics.stop()
  assert.deepEqual(result.samples.map(r => r.status), ["input-mismatch", "batched"])
  assert.ok(result.summary.every(group => group.count === 0))
})

test("P5 requires the expected article to be selected in the DOM", t => {
  const { metrics, find, frame, request } = fixture(t)
  find("button").click()
  const msg = {}
  metrics.clicked(msg, "select", "a")
  metrics.commit(request(msg))
  frame(16)
  frame(16)
  assert.equal(metrics.stop().samples[0].status, "dom-mismatch")
})
