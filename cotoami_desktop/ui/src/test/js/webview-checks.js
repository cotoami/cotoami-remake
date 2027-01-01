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

async function compare(metrics, index = 0, commits = false) {
  const article = document.querySelectorAll(articles)[index]
  require(article.textContent.includes(index ? "Post 0999" : "Post 1000"), "selection target")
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
      const count = find("button.selected-cotos .count")
      require(selected ? count?.textContent === "1" : !count, "selection count")
      if (i >= 10) times.push(elapsed)
    }
  }
  require(!document.hidden, "hidden during comparison")
  const samples = metrics?.stop().samples
  require(!samples || samples.length === 220 && samples.every(s => s.status === "ok"), "overlap")
  if (commits) {
    const id = article.closest("[data-flip-id]").dataset.flipId
    require(samples?.every((s, i) => s.scenario === "P5" && s.target === id &&
      s.action === (i % 2 ? "deselect" : "select") && Number.isFinite(s.commitMs) &&
      s.revision === s.committedRevision && s.revision > (samples[i-1]?.revision ?? 0)),
      "unmatched P5 commit")
    return samples.map(({action, revision, committedRevision, commitMs, articles, markdown}) =>
      ({action, revision, committedRevision, commitMs, articles, markdown}))
  }
  return times
}

// Dedicated debug build only. Start after attaching the Web Inspector.
// Do not enable the render counters or keep the recording in app memory.
async function inspectSelection() {
  const viewport = find(".timeline .scroll-viewport")
  for (let n = 40; n <= 200; n += 20) {
    viewport.scrollTop = viewport.scrollHeight
    await until(() => document.querySelectorAll(articles).length === n, "page")
    await wait(300)
  }
  viewport.scrollTop = 0
  const button = document.body.appendChild(document.createElement("button"))
  button.style.cssText = "position:fixed;top:50px;left:24px;width:180px;z-index:2147483647"
  button.textContent = "Start P5"
  await new Promise(resolve => button.addEventListener("click", resolve, {once: true}))
  button.disabled = true
  button.textContent = "Recording P5"
  try {
    require(document.querySelectorAll(articles).length === 200, "wrong size")
    console.timeStamp?.("P5 begin")
    const times = await compare()
    console.timeStamp?.("P5 end")
    button.textContent = "P5 complete"
    return times.length
  } catch (error) {
    button.textContent = "P5 failed"
    throw error
  }
}

async function selectionCommits(metrics) {
  require(metrics && metrics.loaded === 20, "missing metrics or initial page")
  const results = []
  for (const size of [20, 200]) {
    while (metrics.loaded < size) {
      const expected = metrics.loaded + 20
      metrics.nextPage()
      await until(() => metrics.loaded === expected &&
        document.querySelectorAll(articles).length === expected, "page")
      await wait(300)
    }
    const rows = [...document.querySelectorAll(articles)]
    require(rows.length === size, "wrong size")
    for (let set = 0; set < 3; set++) {
      await wait(500)
      for (const index of [0, 1]) {
        const samples = await compare(metrics, index, true)
        require(rows[index] === document.querySelectorAll(articles)[index], "row replaced")
        results.push({size, set, index, samples})
      }
    }
  }
  return results
}

// Use the same endpoint and warm-ups as compare, with one series per post.
async function selectionSets(size) {
  const rows = [...document.querySelectorAll(articles)]
  require(rows.length === size, "unexpected size " + size)
  const sets = []
  for (let set = 0; set < 3; set++) {
    await wait(500)
    const pair = []
    for (const index of [0, 1]) {
      pair.push(await compare(undefined, index))
      require(rows[index] === document.querySelectorAll(articles)[index], "row replaced")
    }
    sets.push(pair)
  }
  return sets
}

async function search(metrics) {
  const start = metrics?.fetchNumber
  const counts = []
  function count() {
    if (metrics) counts.push(metrics.fetchNumber - start)
  }
  const selector = ".timeline input[name=query]"
  const field = find(selector)
  field.focus()
  compose(field, "start", "")
  compose(field, "update", "にほんご")
  input(field, "にほんご", true)
  await wait(1000)
  count()
  require(find(articles)?.textContent.includes("Post 1000"), "pre-edit replaced results")
  require(field === find(selector) && field === document.activeElement, "search focus")
  input(field, "日本語", true)
  compose(field, "end", "日本語")
  await until(() => find(articles)?.textContent.includes("日本語入力"), "committed search")
  count()
  require(field.value === "日本語", "committed value")
  find(".timeline .search button.clear").click()
  await until(() => find(articles)?.textContent.includes("Post 1000"), "clear")
  require(field !== find(selector) && !find(selector).value, "search reset")
  count()
  require(!metrics || counts.join() === "0,1,2", "fetch deltas " + counts)
  return counts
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

// Resetting a file input can clear its FileList. A fresh selection
// supplies a new list containing the same File.
function chooseImage(picker, image) {
  const selection = new DataTransfer()
  selection.items.add(image)
  picker.files = selection.files
  require(picker.files.length === 1, "missing file")
  picker.dispatchEvent(new Event("change", { bubbles: true }))
  require(!picker.value, "picker reset")
}

async function dropImage(selector, image, preview) {
  const picker = find(selector)
  const invalid = new File(["bad"], "x.txt", { type: "text/plain" })
  const transfer = new DataTransfer()
  transfer.items.add(image)
  function drag(target, type) {
    const event = new DragEvent(type, { bubbles: true, cancelable: true, dataTransfer: transfer })
    target.dispatchEvent(event)
    return event.defaultPrevented
  }
  drag(picker, "dragenter")
  await frame()
  require(picker.closest(".drag-active"), "drag enter")
  drag(picker, "dragleave")
  await frame()
  require(!picker.closest(".drag-active") && drag(document.body, "drop"), "leave or outside")
  for (const files of [[image, image], [invalid], [image]]) {
    const dataTransfer = new DataTransfer()
    for (const f of files) dataTransfer.items.add(f)
    const drop = new DragEvent("drop", { bubbles: true, cancelable: true, dataTransfer })
    picker.dispatchEvent(drop)
    await wait(150)
    require(drop.defaultPrevented, "drop navigation")
    if (files.length !== 1 || files[0] !== image) require(find(selector) === picker && !find(preview), "invalid drop")
  }
}

async function crop() {
  find("button.node-profile").click()
  await until(() => find(".sidebar .node-icon button.edit"), "profile")
  find(".sidebar .node-icon button.edit").click()
  const selector = "dialog.image input[type=file]"
  await until(() => find(selector), "picker")
  const canvas = document.createElement("canvas")
  canvas.width = 300
  canvas.height = 600
  const ctx = canvas.getContext("2d")
  ctx.fillStyle = "red"
  ctx.fillRect(0, 0, 300, 300)
  ctx.fillStyle = "blue"
  ctx.fillRect(0, 300, 300, 300)
  const image = new File([await new Promise(resolve => canvas.toBlob(resolve))],
    "portrait.png", { type: "image/png" })
  await dropImage(selector, image, ".crop-frame")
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
  const width = box.getBoundingClientRect().width
  box.style.width = width / 2 + "px"
  await wait(300)
  require(box.getBoundingClientRect().width < width && y() === 161, "resize")
  for (let i = 0; i < 18; ++i) {
    key(box, "ArrowDown", { shiftKey: true })
    await frame()
  }
  require(y() === 0, "top bound")
  const zoom = find(".crop input[type=range]")
  for (const value of ["300", "100"]) {
    input(zoom, value)
    await frame()
    require(parseFloat(box.querySelector("img").style.width) === Number(value), "zoom " + value)
  }
  find("dialog.image button.cancel").click()
  await until(() => !find("dialog.image"), "cancel")
  const oldIcon = find(".sidebar img.node-icon").src
  for (const save of [false, true]) {
    find(".sidebar .node-icon button.edit").click()
    await until(() => find(selector), "reopen")
    const field = find(selector)
    chooseImage(field, image)
    await until(() => find(".crop-frame img")?.style.top, save ? "reselect" : "first selection")
    key(find(".crop-frame"), "ArrowUp", { shiftKey: true })
    await wait(300)
    find(save ? "dialog.image .buttons button:not(.cancel)" : "dialog.image button.cancel").click()
    await until(() => !find("dialog.image"), "close icon")
    if (!save) require(find(".sidebar img.node-icon").src === oldIcon, "cancel replaced icon")
  }
  const icon = find(".sidebar img.node-icon")
  await icon.decode()
  require(icon.src !== oldIcon, "unchanged icon")
  ctx.drawImage(icon, 0, 0, 300, 300)
  const pixels = ctx.getImageData(150, 0, 1, 300).data
  let edge = 0
  while (edge < 300 && pixels[edge * 4] > pixels[edge * 4 + 2]) edge++
  require(Math.abs(edge - 140) <= 2, "red/blue edge " + edge)
  return { edge, size: icon.naturalWidth }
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
  post.querySelector(".diagram-preview").click()
  await until(() => find("dialog.image-viewer[open]"), "diagram viewer")
  const tools = find("dialog.image-viewer .image-tools")
  tools.querySelector("button:nth-child(2)").click()
  await until(() => tools.querySelector(".zoom-level").textContent === "100%", "actual size")
  tools.querySelector("button:last-child").click()
  await until(() => !find("dialog.image-viewer"), "close viewer")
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
  const thumb = find(".timeline .scroll-track.vertical .scroll-thumb")
  const initial = thumb.style.transform
  viewport.scrollTop = 350
  await wait(350)
  const top = viewport.scrollTop
  require(top > 0 && thumb.style.transform !== initial, "scroll thumb")
  const track = thumb.parentElement
  const rect = track.getBoundingClientRect()
  track.dispatchEvent(new PointerEvent("pointerdown", {
    bubbles: true, clientY: rect.top + rect.height / 2
  }))
  await wait(350)
  const ratio = viewport.scrollTop / (viewport.scrollHeight - viewport.clientHeight)
  viewport.scrollTop = top
  await wait(350)
  require(Math.abs(ratio - 0.5) < 0.02, "track seek " + ratio)
  find(articles + " .select-check-box").click()
  await wait(350)
  require(viewport.scrollTop === top, "offset changed")
  find(articles + " .select-check-box").click()
  viewport.scrollTop = 0
  await wait(350)
  return { top, ratio }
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
    const tests = batch.startsWith("check-detail") ? {
      restore, inlineImage, awayPost, crop
    } : {
      compare, scale, search, scroll, markdown, menu, interrupt, subcoto, motion,
      ...(metrics ? { draft, fields } : {}), cancelDraft, confirmed, shortcuts, crop
    }
    if (batch.endsWith("_links")) tests.links = links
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

async function fields(metrics) {
  const result = {}
  async function check(name, selector) {
    await until(() => find(selector), name)
    const field = find(selector)
    require(!field.value, "existing " + name)
    field.focus()
    const before = metrics.publicationCount(name)
    compose(field, "start", "")
    input(field, "にほんご", true)
    await wait(650)
    const during = metrics.publicationCount(name) - before
    input(field, "日本語", true)
    await frame()
    compose(field, "end", "日本語")
    await wait(650)
    result[name] = [during, metrics.publicationCount(name) - before]
    require(field === find(selector) && field.value === "日本語", name + " replaced")
    input(field, "")
    await wait(600)
  }
  await check("summary", ".flow-input input.summary")
  find(".flow-input button.new-cotonoma").click()
  try {
    await check("name", ".flow-input input.cotonoma-name")
  } finally {
    find(".flow-input button.new-coto")?.click()
    await wait(600)
  }
  require(Object.values(result).every(pair => pair.join() === "0,1"), JSON.stringify(result))
  return result
}

async function cancelDraft() {
  const field = find(".flow-input textarea")
  require(!field.value, "existing draft")
  field.focus()
  input(field, "AB")
  await wait(500)
  compose(field, "start", "")
  input(field, "AにほB", true)
  field.setSelectionRange(3, 3)
  key(field, "Backspace", { isComposing: true })
  // Synthetic keys have no IME default action. Supply the resulting edits.
  input(field, "AにB", true)
  field.setSelectionRange(2, 2)
  await frame()
  key(field, "Escape", { isComposing: true })
  input(field, "AB", true)
  field.setSelectionRange(1, 1)
  compose(field, "end", "")
  await wait(600)
  require(document.activeElement === field && field.value === "AB" &&
    field.selectionStart === 1 && field.selectionEnd === 1, "cancel caret")
  input(field, "")
  await wait(500)
}

async function confirmed() {
  const outcomes = []
  for (const delay of [0, 500]) {
    for (const modifier of ["ctrlKey", "metaKey"]) {
      const field = find(".flow-input textarea")
      require(!field.value, "existing draft")
      field.focus()
      const prefix = "Confirmed " + modifier + " " + delay + " "
      input(field, prefix)
      await wait(500)
      compose(field, "start", "")
      input(field, prefix + "に", true)
      await frame()
      input(field, prefix + "日本語", true)
      await frame()
      compose(field, "end", "日本語")
      if (delay) await wait(delay)
      const before = find(articles)
      key(field, "Enter", { [modifier]: true })
      await wait(900)
      const after = find(articles)
      outcomes.push(after === before ? "none" :
        after.textContent.includes(prefix + "日本語") ? "confirmed" : "other")
      if (field.value) {
        input(field, "")
        await wait(500)
      }
    }
  }
  require(outcomes.every(s => s === "confirmed"), outcomes.join())
  return outcomes
}

async function interrupt() {
  const rows = [...document.querySelectorAll(articles)].slice(0, 4)
  const toggle = el => el.querySelector(".select-check-box").click()
  const selector = "dialog.selection [data-flip-id]"
  try {
    for (const el of rows) {
      toggle(el)
      await frame()
    }
    find("button.selected-cotos").click()
    await until(() => document.querySelectorAll(selector).length === 4, "selection list")
    await wait(400)
    const last = [...document.querySelectorAll(selector)].pop()
    const animations = []
    for (let i = 0; i < 2; i++) {
      find(selector + " .deselect").click()
      await until(() => last.getAnimations().some(a => !animations.includes(a)), "new animation")
      animations.push(...last.getAnimations())
    }
    find("dialog.selection button.close").click()
    await until(() => !last.isConnected, "selection unmount")
    await wait(350)
    const states = animations.map(a => a.playState)
    require(states.every(s => s === "idle"), "after unmount " + states)
    return states
  } finally {
    find("dialog.selection button.close")?.click()
    await wait(300)
    for (const el of rows) if (el.classList.contains("selected")) {
      toggle(el)
      await frame()
    }
  }
}

async function subcoto() {
  find(articles + " .add-sub-coto").click()
  const root = ".modeless-subcoto "
  try {
    await until(() => find(root + "input[role=combobox]"), "destination")
    const field = find(root + "input[role=combobox]")
    require(field.readOnly && !find(root + ".select-clear"), "editable destination")
    field.click()
    await until(() => find(root + "[role=option]"), "destinations")
    const count = document.querySelectorAll(root + "[role=option]").length
    for (const name of ["End", "Home", "PageDown", "PageUp", "ArrowDown", "ArrowUp"]) {
      key(field, name)
      await frame()
      await frame()
      const rect = document.getElementById(field.getAttribute("aria-activedescendant")).getBoundingClientRect()
      const menu = find(root + ".select-menu").getBoundingClientRect()
      require(rect.top >= menu.top - 1 && rect.bottom <= menu.bottom + 1 &&
        menu.bottom <= field.getBoundingClientRect().top + 1 && menu.top >= 0, name + " clipped")
    }
    key(field, "Escape")
    await frame()
    require(!find(root + ".select-menu"), "dismiss")
    return count
  } finally {
    find(root + "button.close")?.click()
    await wait(400)
  }
}

async function scale(metrics) {
  const viewport = find(".timeline .scroll-viewport")
  const times = {}
  for (let n = 40; n <= 1000; n += 20) {
    viewport.scrollTop = viewport.scrollHeight
    await until(() => document.querySelectorAll(articles).length === n, "page " + n)
    await wait(300)
    if (n !== 200 && n !== 1000) continue
    viewport.scrollTop = 0
    await wait(1000)
    require([...document.querySelectorAll(articles)].every((el, i) =>
      el.textContent.includes("Post " + String(1000 - i).padStart(4, "0"))), "order " + n)
    times[n] = await compare(metrics)
  }
  return times
}

// Opt in separately because this opens the fixture's public HTTPS URL.
async function links() {
  find(".modeless-node-profile button.close")?.click()
  await wait(350)
  const url = "https://example.com/"
  const link = ' a[href="' + url + '"]'
  find(articles + link).click()
  await until(() => find(".stock .browser-address-input")?.value.includes("example.com"), "article URL")
  find("button.toggle-browser.opened").click()
  await until(() => !find(".stock .browser-shell"), "browser close")
  const field = find(".flow-input textarea")
  require(!field.value, "existing draft")
  field.focus()
  input(field, "[Example](" + url + ")")
  await until(() => find(".flow-input button.preview:enabled"), "preview button")
  find(".flow-input button.preview").click()
  await until(() => find(".flow-input .coto-preview" + link), "preview link")
  find(".flow-input .coto-preview" + link).click()
  find(".flow-input button.preview").click()
  await until(() => find(".flow-input textarea"), "leave preview")
  input(find(".flow-input textarea"), "")
  await wait(600)
  return "preview clicked, verify separate window"
}

async function restore() {
  const selector = ".timeline .scroll-viewport"
  const view = find(selector)
  view.scrollTop = 350
  await wait(500)
  const top = view.scrollTop
  function anchor(viewport) {
    const edge = viewport.getBoundingClientRect().top
    const row = [...viewport.querySelectorAll(".post[data-flip-id]")].find(
      el => el.getBoundingClientRect().bottom > edge)
    require(row, "visible post")
    return { id: row.dataset.flipId, offset: row.getBoundingClientRect().top - edge }
  }
  const before = anchor(view)
  require(top > 0, "initial offset")
  find(articles + " button.open-details").click()
  await until(() => !view.isConnected && find(".focused-coto button.close"), "focus")
  find(".focused-coto button.close").click()
  await until(() => find(selector), "restore")
  await wait(600)
  const restored = find(selector).scrollTop
  const after = anchor(find(selector))
  find('nav.cotonomas a[title="日本語"]').click()
  await until(() => find(".current-cotonoma")?.textContent.trim() === "日本語" &&
    find(articles)?.textContent.includes("Post 0997"), "other room")
  const other = find(selector).scrollTop
  find('nav.cotonomas a[title="Timeline 1000"]').click()
  await until(() => find(articles)?.textContent.includes("Post 1000"), "return")
  await wait(500)
  find(selector).scrollTop = 0
  require(restored === top && other === 0, "offsets " + [top, restored, other])
  require(before.id === after.id && Math.abs(before.offset - after.offset) < 1, "restored anchor")
  return { top, restored, other, anchorOffset: before.offset, restoredOffset: after.offset }
}

async function inlineImage() {
  const selector = ".flow-input input[type=file]"
  const preview = ".flow-input .media-preview"
  const canvas = document.createElement("canvas")
  canvas.width = canvas.height = 64
  const image = new File([await new Promise(resolve => canvas.toBlob(resolve))],
    "same.png", { type: "image/png" })
  for (const mode of ["change", "change", "drop"]) {
    const picker = find(selector)
    require(picker && !find(preview), "initial image")
    if (mode === "change") chooseImage(picker, image)
    else await dropImage(selector, image, preview)
    await until(() => find(preview + " button.delete:enabled"), "media")
    require(document.querySelectorAll(preview + " img").length === 1, "preview count")
    find(preview + " button.delete").click()
    await until(() => !find(preview) && find(selector), "remove")
  }
}

async function awayPost() {
  const field = find(".flow-input textarea")
  const viewport = find(".timeline .scroll-viewport")
  require(!field.value, "existing draft")
  field.focus()
  input(field, "Away check")
  await wait(600)
  viewport.scrollTop = 350
  await wait(500)
  const before = viewport.scrollTop
  find(".flow-input button.post").click()
  await until(() => find(articles)?.textContent.includes("Away check"), "save away")
  await wait(600)
  const after = viewport.scrollTop
  const jump = find(".timeline button.new-message-indicator")
  require(before > 0 && after > 0 && jump, "away offset " + [before, after, !!jump])
  jump.click()
  await until(() => !find(".timeline button.new-message-indicator") &&
    viewport.scrollTop === 0, "latest")
  return { before, after }
}

// Dedicated readiness builds only. Exercise history with the real app listener.
async function footerPath() {
  const selector = "footer > .browser-nav > div.path"
  const slot = find(selector)
  const current = () => location.pathname + location.search + location.hash
  const initial = current()
  async function verify(expected) {
    await until(() => current() === expected && slot.textContent === expected, "footer route")
    require(find(selector) === slot && !slot.children.length, "footer identity")
  }
  await verify(initial)
  const selection = getSelection()
  selection.selectAllChildren(slot)
  require(selection.toString() === initial, "footer selection")
  selection.removeAllRanges()
  find(articles + " .repost-coto").click()
  await until(() => find("dialog.repost button.close"), "footer overlay")
  try {
    const next = new URL(location.href)
    next.searchParams.set("footer", "<日本>&" + "a".repeat(512))
    history.pushState(null, "", next)
    dispatchEvent(new PopStateEvent("popstate"))
    const changed = current()
    await verify(changed)
    require(find("dialog.repost[open]"), "lost overlay")
    require(find("footer .message-peek button")?.getBoundingClientRect().width > 0,
      "missing message on long route")
    history.back()
    await verify(initial)
    history.forward()
    await verify(changed)
    history.back()
    await verify(initial)
  } finally {
    find("dialog.repost button.close")?.click()
  }
  await until(() => !find("dialog.repost"), "close footer overlay")
  await until(() => find(".timeline .scroll-viewport") &&
    find(articles)?.textContent.includes("Post 1000"), "timeline after history")
  return { selection: true, history: true, overlay: true }
}

async function footerMessages() {
  const button = find("footer .message-peek button.open-messages-view.default")
  const panel = () => find("section.system-messages")
  require(button && !panel(), "expected closed message panel")
  for (let visit = 0; visit < 2; visit++) {
    button.click()
    await until(() => panel()?.querySelector(".entry .message"), "open messages")
    require(button.isConnected, "message button replaced")
    if (visit === 0) button.click()
    else panel().querySelector("button.close").click()
    await until(() => !panel(), "close messages")
  }
  return { visits: 2 }
}

// No edits or draft publication. These endpoints measure DOM availability only.
async function repostVisits() {
  const result = {}
  const viewport = find(".timeline .scroll-viewport")
  for (const size of [20, 200]) {
    if (size === 200) {
      for (let n = 40; n <= size; n += 20) {
        viewport.scrollTop = viewport.scrollHeight
        await until(() => document.querySelectorAll(articles).length === n, "page " + n)
        await wait(300)
      }
      viewport.scrollTop = 0
      await wait(1000)
    }
    const rows = [...document.querySelectorAll(articles)]
    require(rows.length === size && rows[3].textContent.includes("Post 0997"), "target " + size)
    const sets = result[size] = []
    for (let set = 0; set < 3; set++) {
      const samples = []
      sets.push(samples)
      await wait(500)
      for (let i = 0; i < 110; i++) {
        require(!document.hidden && rows[3].isConnected, "interrupted " + [size, set, i])
        const trigger = rows[3].querySelector(".repost-coto")
        const start = performance.now()
        trigger.click()
        await until(() => find("dialog.repost .already-posted-in li"), "posted rooms")
        const opened = performance.now()
        await until(() => document.activeElement === find("dialog.repost input[role=combobox]"), "focus")
        const close = find("dialog.repost button.close")
        const closing = performance.now()
        close.click()
        await until(() => !find("dialog.repost"), "repost close")
        samples.push([opened - start, performance.now() - closing])
        close.click()
        await frame()
      }
    }
  }
  return result
}

async function pinLayouts() {
  // A fresh profile starts folded. Opening Stock changes the SplitPane
  // key, so collect the controls only after the old pane is gone.
  const folded = find(".stock.pane.folded")
  if (folded) {
    folded.click()
    await until(() => !folded.isConnected && find(".stock.pane:not(.folded) .pins .layout-switch"),
      "open Stock")
  }
  const selector = ".stock.pane:not(.folded) .pins .layout-switch"
  const group = find(selector)
  require(group, "layout switch")
  const names = ["columns", "masonry", "document"]
  for (const name of names) {
    const button = group.querySelector(".layout-" + name)
    button.click()
    await until(() => button.disabled && button.classList.contains("selected") &&
      find("#pins-body." + name + "-layout"), name)
    require(find(selector) === group && group.querySelectorAll(":disabled").length === 1,
      "layout identity")
  }
  return { openedStock: !!folded, layouts: names }
}
