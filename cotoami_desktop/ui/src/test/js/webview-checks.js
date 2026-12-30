// Runs only in a dedicated build with a disposable Desktop fixture.
import { getIdentifier } from "@tauri-apps/api/app"
import { emit } from "@tauri-apps/api/event"

const find = selector => document.querySelector(selector)
const wait = ms => new Promise(resolve => setTimeout(resolve, ms))
const frame = () => new Promise(resolve => requestAnimationFrame(resolve))
const articles = ".timeline .posts [data-flip-id] article.coto"
const require = (value, reason) => { if (!value) throw Error(reason) }
async function until(test, reason) {
  const start = performance.now()
  while (!test()) {
    require(performance.now() - start < 10000, reason)
    await frame()
  }
}
function input(field, value, isComposing = false) {
  const proto = Object.getPrototypeOf(field)
  Object.getOwnPropertyDescriptor(proto, "value").set.call(field, value)
  field.dispatchEvent(new InputEvent("input", { bubbles: true, isComposing }))
}
function compose(field, event, data) {
  field.dispatchEvent(new CompositionEvent("composition" + event, { bubbles: true, data }))
}
function key(field, key, options = {}) {
  field.dispatchEvent(new KeyboardEvent("keydown", { bubbles: true, cancelable: true, key, ...options }))
}

async function compare(metrics) {
  const article = find(articles)
  const times = []
  metrics?.start()
  for (let i = 0; i < 110; i++) {
    for (const selected of [true, false]) {
      const button = article.querySelector(".select-check-box")
      const start = performance.now()
      button.click()
      await until(() => article.classList.contains("selected") === selected, "selection")
      await frame()
      const elapsed = performance.now() - start
      await frame()
      if (i >= 10) times.push(elapsed)
    }
  }
  require(!document.hidden, "hidden during comparison")
  const samples = metrics?.stop().samples
  require(!samples || samples.length === 220 && samples.every(s => s.status === "ok"), "overlap")
  return times
}

async function search() {
  const selector = ".timeline input[name=query]"
  const field = find(selector)
  field.focus()
  compose(field, "start", "")
  compose(field, "update", "にほんご")
  input(field, "にほんご", true)
  await wait(1000)
  require(find(articles)?.textContent.includes("Post 1000"), "pre-edit replaced results")
  require(field === find(selector) && field === document.activeElement, "search focus")
  input(field, "日本語", true)
  compose(field, "end", "日本語")
  await until(() => find(articles)?.textContent.includes("日本語入力"), "committed search")
  require(field.value === "日本語", "committed value")
  find(".timeline .search button.clear").click()
  await until(() => find(articles)?.textContent.includes("Post 1000"), "clear")
  require(field !== find(selector) && !find(selector).value, "search reset")
}

async function draft(metrics) {
  const field = find(".flow-input textarea")
  require(!field.value, "pre-existing draft")
  field.focus()
  await wait(400)
  metrics.start()
  input(field, "AB")
  await wait(50)
  compose(field, "start", "")
  input(field, "AにほんごB", true)
  await until(() => !metrics.busy, "pending pre-edit")
  field.setSelectionRange(5, 5)
  metrics.dispatchNoop()
  await until(() => metrics.last?.action === "noop", "unrelated render")
  await wait(1000)
  require(metrics.last.status === "ok" && document.activeElement === field &&
    field.selectionStart === 5 && field.value === "AにほんごB", "lost composition")
  input(field, "A日本語B", true)
  await wait(50)
  key(field, "Enter", { isComposing: true })
  compose(field, "end", "日本語")
  await wait(100)
  input(field, "A日本語!B")
  await wait(550)
  const rows = metrics.stop().samples
  const sync = rows.filter(s => s.action === "sync")
  const inputs = rows.filter(s => s.action === "input")
  require(inputs.length === 4 &&
    sync.length === 2 && sync.every(s => s.status === "ok") &&
    sync[0].startMs >= inputs[2].startMs &&
    field.value === "A日本語!B", "draft publication " + sync.map(s => s.status))
  input(field, "")
  await wait(450)
  field.blur()
  return sync.map(s => s.debounceMs)
}

async function crop() {
  find("button.node-profile").click()
  await until(() => find(".sidebar .node-icon button.edit"), "profile")
  find(".sidebar .node-icon button.edit").click()
  const selector = "dialog.image input[type=file]"
  await until(() => find(selector), "picker")
  const picker = find(selector)
  const canvas = document.createElement("canvas")
  canvas.width = 300
  canvas.height = 600
  const image = new File([await new Promise(resolve => canvas.toBlob(resolve))],
    "portrait.png", { type: "image/png" })
  const invalid = new File(["bad"], "x.txt", { type: "text/plain" })
  for (const files of [[image, image], [invalid], [image]]) {
    const dataTransfer = new DataTransfer()
    for (const f of files) dataTransfer.items.add(f)
    const drop = new DragEvent("drop", { bubbles: true, cancelable: true, dataTransfer })
    picker.dispatchEvent(drop)
    await wait(150)
    require(drop.defaultPrevented, "drop navigation")
    if (files.length !== 1 || files[0] !== image) require(find(selector) === picker, "invalid drop")
  }
  await until(() => find(".crop-frame img")?.style.top, "portrait preview")
  const box = find(".crop-frame")
  const y = () => Math.round(-parseFloat(box.querySelector("img").style.top) * 3)
  require(y() === 150, "center")
  key(box, "ArrowUp")
  await frame()
  require(y() === 151, "one pixel")
  key(box, "ArrowUp", { shiftKey: true })
  await frame()
  require(y() === 161, "ten pixels")
  for (let i = 0; i < 18; ++i) {
    key(box, "ArrowDown", { shiftKey: true })
    await frame()
  }
  require(y() === 0, "top bound")
  find("dialog.image button.cancel").click()
  await until(() => !find("dialog.image"), "cancel")
}

async function markdown() {
  const post = [...document.querySelectorAll(articles)].find(el => el.textContent.includes("Post 0996"))
  // Mermaid defers rendering until each diagram approaches the viewport.
  async function reveal() {
    await until(() => post.querySelectorAll(".mermaid-diagram").length === 2, "diagram containers")
    for (const diagram of post.querySelectorAll(".mermaid-diagram")) {
      diagram.scrollIntoView({ block: "center" })
      await until(() => diagram.querySelector(".diagram-preview img"), "diagram preview")
    }
  }
  await reveal()
  const theme = find("button.toggle-dark-mode")
  theme.click()
  try {
    await wait(800)
    require(post.querySelector(".diagram-preview"), "theme redraw")
  } finally {
    theme.click()
  }
  await reveal()
  post.querySelector("button.edit-coto").click()
  await until(() => find(".modeless-edit-coto input.summary"), "summary")
  const summary = find(".modeless-edit-coto input.summary")
  summary.focus()
  input(summary, "Diagram check")
  await wait(600)
  find(".modeless-edit-coto button.save").click()
  await until(() => !find(".modeless-edit-coto") && post.querySelector(".content-toggle"), "edit")
  const toggle = post.querySelector(".content-toggle")
  if (post.querySelector(".details")) {
    toggle.click()
    await until(() => !post.querySelector(".details"), "initial fold")
  }
  for (let i = 0; i < 2; ++i) {
    toggle.click()
    await reveal()
    toggle.click()
    await until(() => !post.querySelector(".details"), "fold")
  }
}

async function scroll() {
  const viewport = find(".timeline .scroll-viewport")
  viewport.scrollTop = 350
  await wait(350)
  const top = viewport.scrollTop
  require(top > 0, "scroll")
  find(articles + " .select-check-box").click()
  await wait(350)
  require(viewport.scrollTop === top, "offset changed")
  find(articles + " .select-check-box").click()
  viewport.scrollTop = 0
  await wait(350)
  return top
}

// The test may submit if the application mishandles a composing key.
// Run on a disposable database and report the observed outcome.
async function shortcuts() {
  const results = []
  for (const modifier of ["ctrlKey", "metaKey"]) {
    const field = find(".flow-input textarea")
    require(!field.value && !find("dialog[open]"), "invalid shortcut setup")
    field.focus()
    const value = "IME test " + modifier
    input(field, value)
    await wait(500)
    const before = find(articles)
    compose(field, "start", "")
    input(field, value + "に", true)
    await wait(350)
    key(field, "Enter", { [modifier]: true, isComposing: true })
    await wait(800)
    const submitted = find(articles) !== before
    require(submitted || field.value === value + "に", "lost pre-edit")
    results.push({ modifier, submitted })
    if (!submitted) {
      compose(field, "end", "に")
      // Wait for the confirmation update before starting another trial.
      await wait(500)
      require(field.value === value + "に", "confirmation lost the draft")
      input(field, "")
      await wait(500)
      require(!field.value, "draft did not clear")
    }
  }
  require(!results.some(s => s.submitted), "pre-edit submission " + JSON.stringify(results))
}

export function checkWebView(folder, metrics) {
  if (!folder.match(/\/desktop-webview-v1\/check-[a-z0-9_]+$/)) return
  // Arm only from a fresh welcome screen. Reload to use the normal
  // DatabaseFolder.restore path before Scala.js initializes the application.
  if (!sessionStorage.DatabaseFolder) {
    document.addEventListener("keydown", async event => {
      if (event.code !== "KeyY" || !event.ctrlKey || !event.shiftKey || event.repeat) return
      event.preventDefault()
      if (await getIdentifier() !== "app.cotoami.webviewchecks" || sessionStorage.DatabaseFolder) return
      sessionStorage.DatabaseFolder = folder
      sessionStorage.fixtureRun = folder
      location.reload()
    })
    return
  }
  if (sessionStorage.fixtureRun !== folder || sessionStorage.DatabaseFolder !== folder) return
  sessionStorage.removeItem("fixtureRun")
  const batch = folder.split("/").pop()
  const results = {}
  async function run() {
    require(await getIdentifier() === "app.cotoami.webviewchecks", "wrong app")
    await until(() => find('nav.cotonomas a[title="Timeline 1000"]'), "fixture")
    require(document.body.textContent.includes("Desktop fixture v1"), "wrong node")
    find('nav.cotonomas a[title="Timeline 1000"]').click()
    await until(() => find(".current-cotonoma")?.textContent.includes("Timeline 1000") &&
      find(articles)?.textContent.includes("Post 1000"), "timeline")
    for (let i = 0; document.hidden && i < 120; ++i) await wait(500)
    await wait(2000)
    require(!document.hidden, "background")
    require(sessionStorage.DatabaseFolder === folder, "wrong database")
    const field = find(".flow-input textarea")
    if (/^IME test (ctrlKey|metaKey)に?$/.test(field.value)) {
      input(field, "")
      await wait(500)
    }
    require(!field.value, "unexpected draft")
    const tests = {
      compare, scroll, markdown, search, menu, motion,
      ...(metrics ? { draft } : {}), shortcuts, crop
    }
    for (const [name, test] of Object.entries(tests)) {
      try {
        results[name] = { value: await test(metrics), ok: true }
      } catch (error) {
        results[name] = { error: String(error) }
        if (metrics?.recording) metrics.stop()
      }
    }
  }
  setTimeout(async () => {
    try { await run() }
    catch (error) { results.failure = String(error) }
    await emit("render-metrics", { batch, instrumented: !!metrics, results })
  }, 500)
}

async function menu() {
  const source = [...document.querySelectorAll(articles)].find(el => el.textContent.includes("Post 0997"))
  source.querySelector(".repost-coto").click()
  await until(() => find("dialog.repost input[role=combobox]"), "repost")
  try {
    const field = find("dialog.repost input[role=combobox]")
    field.focus()
    input(field, "Station")
    await until(() => document.querySelectorAll(".select-menu [role=option]").length >= 10, "options")
    const count = document.querySelectorAll(".select-menu [role=option]").length
    const active = () => document.getElementById(field.getAttribute("aria-activedescendant"))
    for (const name of ["End", "PageUp", "Home", "PageDown", "ArrowUp", "ArrowDown"]) {
      key(field, name)
      await frame()
      await frame()
      const rect = active().getBoundingClientRect()
      const menu = find(".select-menu").getBoundingClientRect()
      require(rect.top >= menu.top - 1 && rect.bottom <= menu.bottom + 1 &&
        rect.top >= 0 && rect.bottom <= innerHeight, name + " clipped")
    }
    const option = active()
    for (const name of ["ArrowDown", "Escape", "Enter"]) {
      key(field, name, { isComposing: true })
      await frame()
      require(active() === option, name + " moved selection")
    }
    key(field, "Tab")
    await frame()
    require(find("dialog.repost .select-clear") && !find(".select-menu"), "Tab")
    key(field, "Delete")
    await frame()
    require(!find("dialog.repost .select-clear"), "Delete")
    return count
  } finally {
    find("dialog.repost button.close")?.click()
    await wait(300)
  }
}

async function motion() {
  const match = window.matchMedia
  const traces = []
  try {
    for (const reduced of [false, true]) {
      window.matchMedia = q => q === "(prefers-reduced-motion: reduce)" ?
        { matches: reduced } : match.call(window, q)
      const field = find(".flow-input textarea")
      require(!field.value, "existing draft")
      field.focus()
      const text = "Motion check " + reduced
      input(field, text)
      await wait(600)
      const original = find(articles).closest("[data-flip-id]")
      const durations = new Set()
      const start = performance.now()
      find(".flow-input button.post").click()
      do {
        await frame()
        for (const a of original.getAnimations()) durations.add(a.effect.getTiming().duration)
      } while (performance.now() - start < 1000)
      require(original.isConnected && find(articles).textContent.includes(text), "prepend")
      require(!original.getAnimations().length, "still moving")
      traces.push([...durations])
    }
  } finally {
    window.matchMedia = match
  }
  require(traces[0].includes(250) && !traces[1].length, "motion " + JSON.stringify(traces))
  return traces
}
