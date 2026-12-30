// Only installed in a metrics build. The Scala probes identify the exact
// queued message and stamp the tree with its render request number.
export function installMetrics(win) {
  const doc = win.document
  const now = () => win.performance.now()
  const frame = cb => win.requestAnimationFrame(cb)
  const rows = []
  const inputs = new Map()
  let active, revision = 0, recording = false
  let lastFrame, idle = [], frameMs
  const articles = ".timeline .posts [data-flip-id] article.coto"
  const dialog = "dialog.repost"

  function tick(time) {
    if (!recording) return
    if (lastFrame !== undefined) {
      const delta = time - lastFrame
      if (active) active.row.frameIntervalsMs.push(delta)
      else if (!frameMs) {
        idle.push(delta)
        if (time - idleStart >= 5000) {
          idle.sort((a, b) => a - b)
          frameMs = idle[Math.floor(idle.length / 2)]
        }
      }
    }
    lastFrame = time
    frameId = frame(tick)
  }

  let frameId, idleStart
  function start() {
    if (recording) return
    rows.length = 0
    idle = []
    lastFrame = frameMs = undefined
    idleStart = now()
    recording = true
    frameId = frame(tick)
  }

  function finish(status, end = now()) {
    const { row, timeout } = active
    win.clearTimeout(timeout)
    active = undefined
    row.status = status
    row.endMs = end
    row.durationMs = end - row.startMs
    row.mounted = doc.querySelectorAll(articles).length
    if (frameMs) {
      row.missedFrames = row.frameIntervalsMs.reduce(
        (n, dt) => n + Math.max(0, Math.round(dt / frameMs) - 1), 0)
    }
    rows.push(row)
  }

  function begin(action, startMs, details) {
    if (active) finish("overlap")
    const row = {
      index: rows.length + 1, action, startMs, frameIntervalsMs: [],
      messages: 0, requests: 0, commits: 0, articles: 0, markdown: 0,
      updateMs: 0, viewMs: 0, ...details
    }
    active = { row, timeout: win.setTimeout(() => finish("timeout"), 5000) }
    return active
  }

  doc.addEventListener("click", event => {
    if (!recording) return
    const start = now()
    const button = event.target.closest?.("button")
    const post = button?.closest(".timeline .posts [data-flip-id]")
    let action
    if (post && button.matches(".select-check-box")) {
      action = button.closest("article.selected") ? "deselect" : "select"
    } else if (post && button.matches(".repost-coto")) action = "open"
    else if (button?.matches("dialog.repost button.close")) action = "close"
    if (!action) return
    const click = begin(action, start, {
      scenario: post && action !== "open" ? "P5" : "P8",
      source: event.isTrusted ? "trusted-click" : "synthetic-click",
      target: post?.getAttribute("data-flip-id"),
      endpoint: "second-frame-proxy"
    })
    click.post = post
  }, true)

  doc.addEventListener("input", event => {
    if (!recording || !event.target.matches?.("textarea")) return
    const time = now()
    const field = event.target
    const editor = field.closest(".modeless-new-coto") ? "new" :
      field.closest(".flow-input") ? "flow" : null
    if (editor) inputs.set(editor, { time, field, trusted: event.isTrusted })
  }, true)

  function visibleResult(sample) {
    const { action } = sample.row
    if (action === "open") return doc.activeElement?.matches(dialog + " .repost-form input")
    if (action === "close") return !doc.querySelector(dialog)
    const article = sample.post.querySelector("article.coto")
    return sample.post.isConnected && article &&
      article.classList.contains("selected") === (action === "select")
  }

  function stop() {
    if (active) finish("stopped")
    recording = false
    inputs.clear()
    win.cancelAnimationFrame(frameId)
    return { schema: 1, frameMs, summary: summarize(rows), samples: rows.slice() }
  }

  // Release WebViews need no inspector or filesystem permissions for export.
  doc.addEventListener("keydown", event => {
    if (!event.ctrlKey || !event.shiftKey || event.code !== "KeyM" || event.repeat) return
    event.preventDefault()
    event.stopPropagation()
    if (!recording) {
      start()
      return
    }
    const result = stop()
    const panel = doc.createElement("dialog")
    const text = doc.createElement("textarea")
    text.readOnly = true
    text.style.cssText = "width:70vw;height:50vh"
    text.value = JSON.stringify(result, null, 2)
    const close = doc.createElement("button")
    close.textContent = "Close"
    close.onclick = () => panel.close()
    panel.append("Render metrics (" + rows.length + " samples). Copy JSON before closing.", text, close)
    panel.onclose = () => panel.remove()
    doc.body.append(panel)
    panel.showModal()
    text.select()
  }, true)

  return {
    start, stop,
    clicked(message, action, id) {
      if (!active || active.row.scenario === "P7" || active.message) return
      if (active.row.action !== action || (id && active.row.target !== id)) {
        finish("target-mismatch")
      } else {
        active.message = message
        active.dispatched = now()
      }
    },
    publish(message, editor, content) {
      if (!recording) return
      const start = now()
      const input = inputs.get(editor)
      inputs.delete(editor)
      const sample = begin("sync", start, {
        scenario: "P7", editor, endpoint: "layout-effect",
        source: input ? (input.trusted ? "trusted-input" : "synthetic-input") : "unmatched",
        debounceMs: input && start - input.time
      })
      sample.message = message
      sample.dispatched = start
      if (!input?.field.isConnected || input.field.value !== content) finish("input-mismatch")
    },
    update(message) {
      if (!active) return
      active.updateStart = now()
      active.row.messages++
      active.match = message === active.message
      if (active.match) {
        active.row.queueMs = active.updateStart - active.dispatched
        active.row.revision = revision + 1
      }
    },
    updated(valid, loaded) {
      if (!active) return
      active.viewStart = now()
      active.row.updateMs += active.viewStart - active.updateStart
      if (active.match) {
        active.row.loaded = loaded
        if (!valid) finish("model-mismatch")
      }
    },
    request() {
      if (active) {
        active.row.requests++
        active.row.viewMs += now() - active.viewStart
      }
      return ++revision
    },
    article() { if (active) active.row.articles++ },
    markdown() { if (active) active.row.markdown++ },
    commit(committed) {
      if (!active) return
      const time = now()
      const sample = active
      const row = sample.row
      row.commits++
      if (!row.revision || committed < row.revision || row.commitMs !== undefined) return
      row.commitMs = time - row.startMs
      row.committedRevision = committed
      if (row.scenario === "P7") {
        finish(committed === row.revision ? "ok" : "batched", time)
        return
      }
      frame(() => {
        if (active !== sample) return
        frame(() => {
          if (active !== sample) return
          const end = now()
          finish(visibleResult(sample) ? "ok" : "dom-mismatch", end)
        })
      })
    }
  }
}

// Keep source, direction and size separate. Raw samples include every failure.
export function summarize(rows) {
  const groups = new Map()
  for (const row of rows) {
    const { scenario, action, editor, source, endpoint, loaded, mounted } = row
    const fields = { scenario, action, editor, source, endpoint, loaded, mounted }
    const key = JSON.stringify(fields)
    if (!groups.has(key)) groups.set(key, { ...fields, excluded: 0, durations: [] })
    const group = groups.get(key)
    if (row.status === "ok") group.durations.push(row.durationMs)
    else group.excluded++
  }
  return Array.from(groups.values(), ({ durations, ...fields }) => {
    durations.sort((a, b) => a - b)
    const n = durations.length
    const mid = Math.floor(n / 2)
    return {
      ...fields, count: n,
      medianMs: !n ? null : n % 2 ? durations[mid] : (durations[mid - 1] + durations[mid]) / 2,
      p95Ms: durations[Math.ceil(n * 0.95) - 1] ?? null,
      maxMs: durations[n - 1] ?? null
    }
  })
}
