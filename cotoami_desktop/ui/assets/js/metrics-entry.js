import { installMetrics } from "./render-metrics.js"

if (import.meta.env.VITE_RENDER_METRICS === "1") {
  window.cotoamiMetrics = installMetrics(window)
}
