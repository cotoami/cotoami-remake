// Dedicated test build only. Each process consumes one disposable fixture.
// The next process starts only after a successful export.
import { getIdentifier } from "@tauri-apps/api/app"
import { relaunch } from "@tauri-apps/plugin-process"
import { getCurrentWindow } from "@tauri-apps/api/window"

export function writeReplay(root, metrics, save) {
  if (!root.match(/\/desktop-webview-v1\/writes-[a-z0-9_]+$/)) throw Error("Unexpected test directory")
  // A separate latency-only protocol. No P6 bursts or frame calibration.
  const latency = import.meta.env.VITE_WRITE_LATENCY === "1"
  const sizes = latency ? [20, 200] : [20, 200, 1000]
  const launches = latency ? (import.meta.env.VITE_TIMELINE_SMOKE === "1" ? 4 : 80) : 18
  const key = "fixture:" + root
  const index = Number(localStorage.getItem(key))
  if (!Number.isInteger(index) || index < 0 || index >= launches) return
  const folder = root + "/" + index
  const size = sizes[Math.floor(index / 2) % sizes.length]
  const action = index % 2 ? "prepend" : "edit"
  const wait = ms => new Promise(resolve => setTimeout(resolve, ms))
  const find = s => document.querySelector(s)
  const posts = ".timeline .posts [data-flip-id] article.coto"
  const require = (ok, msg) => { if (!ok) throw Error(msg) }
  let stage = "boot"
  async function until(test, label) {
    stage = label
    const start = performance.now()
    while (!test()) {
      require(performance.now() - start < 15000, label)
      if (document.hidden) await wait(100)
      else await new Promise(resolve => requestAnimationFrame(resolve))
    }
  }
  function type(field, value) {
    Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, "value").set.call(field, value)
    field.dispatchEvent(new Event("input", { bubbles: true }))
  }
  async function finish(operation, before) {
    await until(() => !metrics.busy && metrics.last !== before && metrics.last?.action === operation, operation)
    require(metrics.last?.action === operation && metrics.last.status === "ok", operation + " failed")
  }
  async function trial() {
    require(await getIdentifier() === "app.cotoami.webviewwrites", "wrong application")
    if (latency && document.hidden) {
      await getCurrentWindow().show()
      await getCurrentWindow().setFocus()
    }
    await until(() => find('nav.cotonomas a[title="Timeline 1000"]'), "database")
    require(document.body.textContent.includes("Desktop fixture v1"), "wrong node")
    find('nav.cotonomas a[title="Timeline 1000"]').click()
    await until(() => find(posts)?.textContent.includes("Post 1000") && metrics.loaded === 20, "timeline")
    await until(() => !document.hidden, "window hidden")
    metrics.start()
    await wait(latency ? 600 : 5200)
    while (metrics.loaded < size) {
      const before = metrics.last
      metrics.nextPage()
      await finish("page", before)
    }
    const list = [...document.querySelectorAll(posts)]
    require(list.length === size && list.every((el, i) =>
      el.textContent.includes("Post " + String(1000 - i).padStart(4, "0"))), "order")
    const draft = find(".flow-input textarea")
    // A terminated test process may have left its own generated draft.
    // Never clear an unrelated draft, even in the diagnostic application.
    if (draft?.value && ["abcdefghijklmnopqrst", "ABCDEFGHIJKLMNOPQRST",
      "Desktop performance probe"].includes(draft.value)) {
      draft.focus()
      type(draft, "")
      await wait(700)
      metrics.stop()
      require(size === 20, "unexpected stale draft")
      metrics.start()
      await wait(latency ? 600 : 5200)
    }
    require(draft && !draft.value, "existing draft")
    if (!latency || action === "prepend") {
      draft.focus()
      await wait(500)
    }
    if (!latency && action === "edit") {
      for (let n = 0; n < 5; n++) {
        const before = metrics.last
        const text = n % 2 ? "ABCDEFGHIJKLMNOPQRST" : "abcdefghijklmnopqrst"
        for (let i = 1; i <= text.length; i++) {
          type(draft, text.slice(0, i))
          await wait(100)
        }
        await finish("sync", before)
        require(draft.value === text, "lost edit")
      }
      type(draft, "")
      await wait(700)
      draft.blur()
      await wait(500)
    }
    if (action === "edit") {
      list[0].querySelector("button.edit-coto").click()
      await until(() => find(".modeless-edit-coto textarea")?.value.startsWith("Post 1000"), "editor")
      const field = find(".modeless-edit-coto textarea")
      field.focus()
      type(field, field.value + " updated")
    } else {
      type(draft, "Desktop performance probe")
    }
    await wait(800)
    const button = find(action === "edit" ? ".modeless-edit-coto button.save" : ".flow-input button.post")
    require(sessionStorage.DatabaseFolder === folder && !document.hidden &&
      find("nav.cotonomas .current-cotonoma")?.textContent.includes("Timeline 1000") &&
      button && !button.disabled && metrics.loaded === size, "write precondition")
    const before = metrics.last
    button.click()
    await finish(action, before)
    require(metrics.loaded === size + (action === "prepend" ? 1 : 0), "count")
    await wait(600)
  }
  // Never resume a partially executed write or attach to an existing session.
  if (sessionStorage.DatabaseFolder || localStorage.getItem(key + ":active")) return
  localStorage.setItem(key + ":active", "1")
  sessionStorage.DatabaseFolder = folder
  const meta = { batch: root.split("/").pop(), index, action, size, latency }
  async function run() {
    const timeout = setTimeout(() => save({ ...meta, error: "stalled", stage,
      hidden: document.hidden, loaded: metrics.loaded }), 60000)
    try {
      await trial()
      clearTimeout(timeout)
    } catch (error) {
      clearTimeout(timeout)
      await save({ ...meta, stage, error: String(error), ...metrics.stop() })
      return
    }
    await save({ ...meta, ...metrics.stop() })
    localStorage.setItem(key, String(index + 1))
    localStorage.removeItem(key + ":active")
    await wait(500)
    if (index + 1 < launches) await relaunch()
  }
  setTimeout(run, 500)
}
