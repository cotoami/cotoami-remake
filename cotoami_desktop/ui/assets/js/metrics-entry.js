import { emit } from "@tauri-apps/api/event"
import { installMetrics } from "./render-metrics.js"
import { installReplay } from "./metrics-replay.js"

if (import.meta.env.VITE_RENDER_METRICS === "1") {
  const save = result => emit("render-metrics", result)
  window.cotoamiMetrics = installMetrics(window, save)
  installReplay(window, window.cotoamiMetrics, save)
}
