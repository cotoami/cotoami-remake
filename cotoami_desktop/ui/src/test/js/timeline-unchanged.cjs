// Same mounted 200-row input through React flushSync. No paint or editor.
const {JSDOM} = require("jsdom")
const {window} = new JSDOM("<body></body>")
Object.assign(globalThis, {window, document: window.document})
require(process.argv[2])
for (let round = 1; round <= 3; round++) {
  selectionVisit(false)
  for (let i = 0; i < 20; i++) toggleSelection(false)
  const row = document.querySelector(".post")
  const samples = []
  for (let i = 0; i < 100; i++) {
    const start = performance.now()
    toggleSelection(false)
    samples.push(performance.now() - start)
  }
  if (!row || document.querySelector(".post") !== row ||
      document.querySelectorAll(".post").length !== 200) throw Error("rows changed")
  releaseVisit()
  samples.sort((a, b) => a - b)
  console.log(JSON.stringify({round, medianMs: samples[49], p95Ms: samples[94], samples}))
}
