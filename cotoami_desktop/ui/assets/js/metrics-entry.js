import { checkWebView } from "../../src/test/js/webview-checks.js"
import { writeReplay } from "../../src/test/js/write-replay.js"
import { emit } from "@tauri-apps/api/event"
import { installMetrics } from "./render-metrics.js"
import { installReplay } from "./metrics-replay.js"

if (import.meta.env.VITE_RENDER_METRICS === "1") {
  const save = result => emit("render-metrics", result)
  window.cotoamiMetrics = installMetrics(window, save)
  installReplay(window, window.cotoamiMetrics, save)
  if (import.meta.env.VITE_WRITE_FIXTURES) {
    writeReplay(import.meta.env.VITE_WRITE_FIXTURES, window.cotoamiMetrics, save)
  }
}

if (import.meta.env.VITE_CHECK_FIXTURE) {
  checkWebView(import.meta.env.VITE_CHECK_FIXTURE, window.cotoamiMetrics)
}
