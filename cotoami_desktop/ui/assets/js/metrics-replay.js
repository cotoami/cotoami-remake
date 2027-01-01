// Diagnostic Desktop only. Replay never submits or edits a post.
export function replayInput(win, field, value) {
  const setter = Object.getOwnPropertyDescriptor(win.HTMLTextAreaElement.prototype, "value").set
  setter.call(field, value)
  if (field.value !== value) throw new Error("Draft mismatch before input dispatch")
  field.dispatchEvent(new win.Event("input", { bubbles: true }))
  if (field.value !== value) throw new Error("Draft mismatch during input dispatch")
}

export function installReplay(win, metrics, save) {
  const doc = win.document
  const find = selector => doc.querySelector(selector)
  const posts = ".timeline .posts [data-flip-id]"
  const articles = () => [...doc.querySelectorAll(posts + " article.coto")]
  const wait = ms => new Promise(resolve => win.setTimeout(resolve, ms))
  const frame = () => new Promise(resolve => win.requestAnimationFrame(resolve))
  let running = false, cancelled = false

  function check(condition, message) {
    if (!condition) throw new Error(message)
    if (cancelled || doc.hidden) throw new Error("Interrupted")
  }

  async function until(test, message) {
    const start = win.performance.now()
    while (!test()) {
      check(win.performance.now() - start < 15000, message)
      await frame()
    }
  }

  const input = (field, value) => replayInput(win, field, value)

  async function perform(action, trigger) {
    const previous = metrics.last
    trigger()
    await until(() => metrics.last !== previous && !metrics.busy &&
      metrics.last.action === action, action + " missing")
    check(["ok", "batched"].includes(metrics.last.status), action + ": " + metrics.last.status)
  }

  async function run(short, sets = 3, burstsOnly = false) {
    if (running || metrics.recording) return
    running = true
    cancelled = false
    const run = new Date().toISOString()
    const count = short ? 2 : 100
    let set, size, phase, field
    const output = async (error = null) => {
      const result = metrics.stop()
      await save({ run, short, set, size, phase, error, ...result })
    }
    try {
      check(find("nav.cotonomas .current-cotonoma")?.textContent.includes("Timeline 1000") &&
        doc.body.textContent.includes("Desktop fixture v1") && metrics.loaded === 20 &&
        articles()[0]?.textContent.includes("Post 1000") &&
        !find("dialog[open], .timeline article.selected"), "Open clean Timeline 1000 first")
      field = find(".flow-input textarea")
      check(field && !field.value, "Expected an empty inline draft")
      for (size of short ? [20] : burstsOnly ? [20, 200] : [20, 200, 1000]) {
        phase = "load"
        metrics.start()
        await wait(5200)
        while (metrics.loaded < size) {
          await perform("page", () => metrics.nextPage())
        }
        await output()
        const list = articles()
        check(list.length === size && list.every((el, i) =>
          el.textContent.includes("Post " + String(1000 - i).padStart(4, "0"))), "Unexpected order")
        const button = (n, cls) => list[n].querySelector("button." + cls)
        for (set = 1; set <= (short ? 1 : sets); set++) {
          for (phase of ["warmup", "measure"]) {
            const trials = phase === "warmup" ? (short ? 1 : 10) : count
            if (!burstsOnly) {
              metrics.start()
              await wait(5200)
              for (let i = 0; i < trials; ++i) {
                for (const n of [0, 1]) {
                  await perform("select", () => button(n, "select-check-box").click())
                  await perform("deselect", () => button(n, "select-check-box").click())
                }
                await perform("open", () => button(3, "repost-coto").click())
                await perform("close", () => find("dialog.repost button.close").click())
                await perform("noop", () => metrics.dispatchNoop())
              }
              await output()
            }
            phase += burstsOnly ? "-bursts" : "-typing"
            field = find(".flow-input textarea")
            check(field && !field.value, "Draft changed")
            field.focus()
            metrics.start()
            await wait(5200)
            for (let i = 0; i < trials; ++i) {
              const value = i % 2 ? "ABCDEFGHIJKLMNOPQRST" : "abcdefghijklmnopqrst"
              // Five complete bursts give 100 edits. Other trials isolate publication.
              if (burstsOnly || i < (short ? 1 : 5)) {
                for (let j = 1; j < value.length; ++j) {
                  input(field, value.slice(0, j))
                  await wait(100)
                }
              }
              try {
                await perform("sync", () => input(field, value))
              } catch (error) {
                // Keep fixture text out of reports, including on a lost publication.
                throw new Error(`${error.message ?? error} at edit ${i + 1}, connected=${field.isConnected}, ` +
                  `current=${field === find(".flow-input textarea")}, focused=${doc.activeElement === field}, ` +
                  `matches=${field.value === value}, busy=${metrics.busy}, last=${metrics.last?.action}`)
              }
              check(field.value === value, "Draft did not settle")
            }
            await output()
            input(field, "")
            await wait(650)
            field.blur()
            await wait(500)
          }
        }
      }
      await save({ run, short, complete: true })
    } catch (error) {
      await output(String(error))
    } finally {
      running = false
    }
  }

  doc.addEventListener("keydown", event => {
    if (!event.ctrlKey || !event.shiftKey || event.repeat) return
    if (event.code === "KeyB") {
      event.preventDefault()
      if (running) cancelled = true
      else run(event.altKey)
    }
  }, true)
  return run
}
