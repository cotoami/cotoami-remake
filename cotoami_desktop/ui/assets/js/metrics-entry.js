import { getIdentifier } from "@tauri-apps/api/app"
import { checkWebView } from "../../src/test/js/webview-checks.js"
import { writeReplay } from "../../src/test/js/write-replay.js"
import { emit } from "@tauri-apps/api/event"
import { installMetrics } from "./render-metrics.js"
import { installReplay } from "./metrics-replay.js"

if (import.meta.env.VITE_RENDER_METRICS === "1") {
  const save = result => emit("render-metrics", result)
  window.cotoamiMetrics = installMetrics(window, save)
  const replay = installReplay(window, window.cotoamiMetrics, save)
  const folder = import.meta.env.VITE_REPLAY_FIXTURE
  if (folder && /\/desktop-webview-v1\/replay-[0-9]+$/.test(folder) &&
      !sessionStorage.DatabaseFolder && !import.meta.env.VITE_WRITE_FIXTURES) {
    sessionStorage.DatabaseFolder = folder
    const timer = setInterval(async () => {
      const link = document.querySelector('nav.cotonomas a[title="Timeline 1000"]')
      if (!link || !document.body.textContent.includes("Desktop fixture v1")) return
      clearInterval(timer)
      if (await getIdentifier() !== "app.cotoami.webviewreplay") return
      link.click()
      setTimeout(() => replay(false, 1, import.meta.env.VITE_P7_BURSTS === "1"), 2500)
    }, 250)
  }
  if (import.meta.env.VITE_WRITE_FIXTURES) {
    writeReplay(import.meta.env.VITE_WRITE_FIXTURES, window.cotoamiMetrics, save)
  }
}

if (import.meta.env.VITE_CHECK_FIXTURE) {
  checkWebView(import.meta.env.VITE_CHECK_FIXTURE, window.cotoamiMetrics)
}
