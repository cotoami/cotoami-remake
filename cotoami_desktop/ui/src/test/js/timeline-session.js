// Only loaded through readiness-check.mjs after checkWebView has verified
// the dedicated app, synthetic database, room, empty editor and fresh session.
import {captureExit, inspectExit} from "./timeline-exits.mjs"

export async function exercise({folder, articles, find, wait, until, input, require},
    {cycles, exits, breakdown, lifetime, inspectEdit, plain, profile, repeat, census, retain, soakPairs}) {
  const visits = []
  function survivors() {
    return visits.flatMap((refs, visit) => {
      const sample = inspectExit(refs)
      return sample.live.length ? [{visit, ...sample}] : []
    })
  }
  const soak = soakPairs > 0
  const result = {profile, repeat, runs: [], width: innerWidth, height: innerHeight}
  const rows = () => [...document.querySelectorAll(articles)]
  const first = () => find(articles)
  const viewport = () => find(".timeline .scroll-viewport")
  const refs = {}, finalized = {}, allocations = {}
  const registry = profile && new FinalizationRegistry(key => finalized[key] = (finalized[key] || 0) + 1)
  let count = 0, elapsed = 0
  function watch(key, obj) {
    ;(refs[key] ??= []).push(new WeakRef(obj))
    registry.register(obj, key)
  }
  const byClass = Object.create(null)
  const constructors = {app: 0, ui: 0, library: 0}
  if (profile) globalThis.timelineTrace = {
    constructed(family, name) {
      constructors[family]++
      byClass[name] = (byClass[name] || 0) + 1
    },
    pass(ms) { count++; elapsed += ms },
    allocate(key, obj) {
      const n = allocations[key] = (allocations[key] || 0) + 1
      if (key === "Model" || key === "Repository" || key === "Batch" || n % (lifetime ? 197 : 200) === 1) watch(key, obj)
    }
  }
  const record = () => ({passes: count, inputMs: elapsed, ...allocations, ...(census ? constructors : {})})
  const offset = (now, prev) => Object.fromEntries(Object.entries(now).map(([k,v]) => [k,v-(prev[k]||0)]))
  function sample() {
    return Object.fromEntries(Object.entries(refs).map(([key, list]) =>
      [key, [list.length, list.filter(ref => ref.deref()).length, finalized[key] || 0]]))
  }
  // Return indices only. Never retain a dereferenced object across jobs.
  function living() {
    return Object.fromEntries(Object.entries(refs).map(([key, list]) =>
      [key, list.flatMap((ref, index) => ref.deref() ? [index] : [])]))
  }
  function guard() {
    require(!document.hidden && sessionStorage.DatabaseFolder === folder &&
      find(".current-cotonoma")?.textContent.includes("Timeline 1000"), "lost session")
  }
  let size
  async function measure(action, button, ready, target) {
    guard()
    require(button && !button.disabled, "missing " + action)
    const start = !plain && record()
    const time = Date.now()
    button.click()
    await until(ready, action)
    const seen = Date.now()
    // Sample overlap only after the persisted post appears. Do not add
    // layout reads to the latency replay or the allocation profile.
    const motion = []
    if (action === "prepend") {
      const stamp = target()
      const row = first()
      for (let i = 0; i < 16; i++) {
        await new Promise(resolve => requestAnimationFrame(resolve))
        const r = stamp.getBoundingClientRect()
        const top = document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2)
        motion.push([Date.now() - time, r.y, row.contains(top),
          document.getAnimations().filter(a => a.effect?.target?.matches(".post")).length])
      }
    }
    await wait(Math.max(0, (profile || plain || inspectEdit ? 100 : 420) - (Date.now() - seen)))
    guard()
    if (plain) {
      result.actions = (result.actions || 0) + 1
      return
    }
    const rect = target().getBoundingClientRect()
    result.runs.push({size, action, time, seen, end: Date.now(),
      rect: [rect.x,rect.y,rect.width,rect.height], ...(motion.length ? {motion} : {}), ...offset(record(), start)})
  }
  async function load() {
    while (rows().length < size) {
      const before = rows().length
      viewport().scrollTop = viewport().scrollHeight
      await until(() => rows().length > before, "next page")
      await wait(300)
    }
    viewport().scrollTop = 0
    await wait(600)
    require(rows().length === size, "size")
  }
  async function edit(i) {
    const post = first()
    const id = post.closest("[data-flip-id]").dataset.flipId
    post.querySelector(".edit-coto").click()
    const selector = ".modeless-edit-coto textarea"
    await until(() => find(selector)?.value, "editor")
    const field = find(selector)
    const text = "Field observation " + i + " revised"
    field.focus()
    input(field, text)
    await wait(profile || plain || inspectEdit ? 350 : 800)
    // The save control may still be disabled after the debounce under load.
    if (retain || soak || inspectEdit || lifetime) await until(() => find(".modeless-edit-coto button.save:enabled"), "save enabled")
    await measure("edit", find(".modeless-edit-coto button.save"),
      () => !find(selector) && post.textContent.includes(text),
      () => post.querySelector(".text-content p"))
    require(first() === post && post.closest("[data-flip-id]").dataset.flipId === id, "edited identity")
  }
  async function prepend(i) {
    const field = find(".flow-input textarea")
    require(field && !field.value, "existing draft")
    const post = first()
    const text = "Desktop performance probe " + i
    field.focus()
    input(field, text)
    await wait(800)
    await measure("prepend", find(".flow-input button.post"),
      () => first() !== post && first()?.textContent.includes(text) && !find(".timeline .waiting-post"),
      () => first().querySelector("time.posted-at"))
    require(rows()[1] === post && rows().length === size + 1, "prepend identity")
  }
  async function interactions() {
    const post = first()
    const box = () => post.querySelector(".select-check-box")
    const source = rows().find(row => row.textContent.includes("Post 0997"))
    for (let i = 0; i < (soak ? 2 : profile ? 12 : 10); i++) {
      for (const selected of [true,false])
        await measure(selected ? "select" : "clear", box(),
          () => post.classList.contains("selected") === selected, box)
      if (profile || plain) continue
      const dialog = () => find("dialog.repost")
      await measure("open", source.querySelector(".repost-coto"),
        () => dialog()?.querySelector(".already-posted-in li"), dialog)
      const region = dialog().getBoundingClientRect()
      require(document.activeElement === dialog().querySelector("input[role=combobox]"), "focus")
      await measure("close", dialog().querySelector("button.close"), () => !dialog(),
        () => ({getBoundingClientRect: () => region}))
    }
  }
  async function pressure() {
    for (let i=0; i<180; i++) {
      const batch = Array.from({length:90000}, (_,index) => ({index}))
      await new Promise(resolve => requestAnimationFrame(resolve))
      require(batch.length === 90000, "allocation")
    }
  }
  async function leave() {
    const old = viewport()
    if (exits || cycles) visits.push(captureExit(old, find(".timeline .posts"), first(), cycles ? visits.length : undefined))
    if (retain) {
      // An outgoing property edge identifies the owner without rooting it.
      const visit = refs.viewport?.length ?? 0
      old["timelineProbeViewport" + visit] = {}
      first()["timelineProbeArticle" + visit] = {}
      // Unrelated detached positive control, with a known retaining path.
      if (!visit) {
        globalThis.timelinePositive = document.createElement("section")
        globalThis.timelinePositive.timelineProbeControl = {}
      }
    }
    if (profile) {
      watch("viewport", old)
      watch("list", find(".timeline .posts"))
      watch("article", first())
      watch("button", first().querySelector(".select-check-box"))
    }
    find('nav.cotonomas a[title="日本語"]').click()
    await until(() => !old.isConnected && find(".current-cotonoma")?.textContent.trim() === "日本語", "leave")
    await wait(600)
  }
  async function back() {
    find('nav.cotonomas a[title="Timeline 1000"]').click()
    await until(() => find(".current-cotonoma")?.textContent.includes("Timeline 1000") &&
      rows().length === 20, "return")
    await wait(600)
  }
  try {
    if (inspectEdit) {
      size = 200
      await load()
      const start = document.body.appendChild(document.createElement("button"))
      start.style.cssText = "position:fixed;top:50px;left:24px;width:180px;z-index:2147483647"
      start.textContent = "Start edits"
      await new Promise(resolve => start.addEventListener("click", resolve, {once:true}))
      start.disabled = true
      start.textContent = "Recording edits"
      // Frame gaps include scheduling and rendering, not just collector activity.
      let frame
      const tick = () => { frame = requestAnimationFrame(tick) }
      tick()
      // A fired timer is a witness that JS could run at this instant.
      // Its lateness is not a measure of stop-the-world time.
      const timer = cycles && setInterval(() => console.timeStamp?.("Timeline tick"), 5)
      try {
        console.timeStamp?.("Edit cycle begin")
        for (let i = 0; i < 20; i++) await edit(i)
        console.timeStamp?.("Edit cycle end")
        start.textContent = "Edits complete"
      } catch (error) {
        start.textContent = "Edits failed"
        throw error
      } finally {
        cancelAnimationFrame(frame)
        if (cycles) clearInterval(timer)
      }
      if (cycles) {
        // Export the first, snapshot-free recording before enabling heap
        // snapshots. Mark only the second run's outgoing nodes.
        start.textContent = "Start exits"
        start.disabled = false
        await new Promise(resolve => start.addEventListener("click", resolve, {once:true}))
        start.disabled = true
        start.textContent = "Recording exits"
        globalThis.timelinePositive = document.createElement("section")
        globalThis.timelinePositive.timelineProbeControl = {}
        try {
          console.timeStamp?.("Timeline detached")
          result.exits = []
          for (let i = 0; i < 3; i++) {
            if (i) {
              size = 20
              await back()
            }
            await leave()
            console.timeStamp?.("Timeline left " + i)
            result.exits.push(survivors())
            await wait(11000)
          }
        } finally {
          delete globalThis.timelinePositive
        }
        start.textContent = "Exits complete"
      }
      return result
    }
    if (census || plain) {
      await wait(12000) // Attach the scoped native recorder before the workload.
      result.started = Date.now()
    }
    // Reference patches for checking the capture's origin and CSS scale.
    if (!profile && !plain) {
      const mark = document.body.appendChild(document.createElement("div"))
      mark.style.cssText = "position:fixed;top:8px;left:140px;width:16px;height:16px;z-index:2147483647;background:#ff00ff"
      await wait(5000)
    }
    // Re-enter the room to reset pagination after each saved prepend.
    const sizes = repeat || soak ? Array(soakPairs || 20).fill([20, 200]).flat() :
      profile ? [20, 200, 200, 200] : [20, 200]
    for (const [index,n] of sizes.entries()) {
      size = n
      if (index) await back()
      await load()
      if (!repeat || index < 2) await interactions()
      const round = lifetime && size === 200 ? {loaded: sample()} : null
      for (let i=0; i<(soak ? 3 : profile && size===200 ? 20 : 1); i++) {
        await edit(20*index + i)
        if (round && !i) round.first = sample()
      }
      if (round) {
        round.edited = sample()
        await pressure()
        guard()
        require(rows().length === size, "lost page under pressure")
        round.mounted = sample()
        ;(result.rounds ??= []).push(round)
      }
      if (!profile && !plain) await prepend(index)
      await leave()
      if (soak) {
        // Compare equal post-exit phases, before inducing any allocation pressure.
        const left = Date.now()
        const detached = exits && survivors()
        await wait(1000)
        if (plain) {
          ;(result.exits ??= []).push({size, left, time: Date.now()})
          if (exits) Object.assign(result.exits.at(-1), {detached, survivors: survivors()})
          continue
        }
        const live = living()
        const dom = Object.fromEntries(["viewport", "list", "article", "button"].map(k => [k, live[k]]))
        ;(result.exits ??= []).push({size, left, time: Date.now(), dom, counts: record()})
      }
      if (round) {
        await pressure()
        round.detached = sample()
      }
      if (profile) (result.visits ??= []).push(sample())
    }
    if (plain) {
      require(result.actions === sizes.length * 7, "incomplete workload")
      await wait(1500)
      result.ended = Date.now()
      await wait(15000)
      result.idleEnd = Date.now()
      await wait(60000)
      result.settled = Date.now()
      if (exits) {
        result.idle = survivors()
        await pressure()
        result.afterPressure = survivors()
        await wait(15000)
        result.final = survivors()
      }
      if (breakdown) installMemoryProbe()
    }
    if (profile) {
      await wait(1500)
      result.natural = sample()
      if (census) {
        result.ended = Date.now()
        result.byClass = byClass
        result.total = record()
        require(constructors.app > 0 && constructors.ui > 0 && constructors.library > 0 &&
          allocations.Model > 0 && allocations.Repository > 0, "missing census")
        // End both measurement windows before the retention controls.
        delete globalThis.timelineTrace
        result.indices = {natural: living()}
        if (retain) {
          // Attach after the workload so Inspector does not hold inspected rows.
          const start = document.body.appendChild(document.createElement("button"))
          start.style.cssText = "position:fixed;top:50px;left:24px;z-index:2147483647"
          start.textContent = "Inspect retention"
          await new Promise(resolve => start.addEventListener("click", resolve, {once:true}))
          start.disabled = true
          start.id = "timeline-sampling"
          start.textContent = "Sampling"
          console.timeStamp?.("Timeline detached")
        }
        await wait(soak ? 15000 : retain ? 12500 : 5000)
        result.indices.idle = living()
        if (soak) result.idleEnd = Date.now()
        else {
          size = 20
          await back()
          await leave()
          result.indices.revisited = living()
        }
      }
      // Separate from the timing and allocation observation windows.
      await pressure()
      result.pressure = sample()
      if (soak) {
        await wait(15000)
        result.settled = Date.now()
        result.indices.settled = living()
      }
      if (retain) {
        console.timeStamp?.("Timeline pressure")
        await wait(12500)
        document.getElementById("timeline-sampling").textContent = "Retention complete"
        delete globalThis.timelinePositive
      }
      if (census && !soak) result.indices.pressure = living()
      if (lifetime) {
        // The final 20-row return is outside constructor tracing. Check its
        // DOM separately after idle, without dereferencing between samples.
        await wait(15000)
        result.indices.afterIdle = living()
      }
      if (!census) result.total = record()
      if (!census) require(count > 0 && allocations.Article > 0 && allocations.Model > 0, "missing instrumentation")
    }
  } finally {
    if (retain) delete globalThis.timelinePositive
    if (profile) delete globalThis.timelineTrace
  }
  return result
}

// Install only after plain80. Keep the driver, rows and application model
// out of the callback. Pair Inspector time with the native sampler clock.
function installMemoryProbe() {
  const button = document.body.appendChild(document.createElement("button"))
  button.style.cssText = "position:fixed;top:50px;left:24px;width:180px;z-index:2147483647"
  button.textContent = "Mark memory"
  button.onclick = () => console.timeStamp?.("Footprint " + Date.now())
}
