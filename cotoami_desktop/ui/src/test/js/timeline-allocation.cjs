// Use with node --expose-gc --trace-gc-nvp and the linked TimelineHeapProbe.
// Keep explicit boundary collections out of the pause distribution.
const { JSDOM } = require("jsdom")
const { writeSync } = require("node:fs")
const assert = require("node:assert/strict")
const { window } = new JSDOM("<body></body>")
Object.assign(globalThis, { window, document: window.document, watch() {} })
require(process.argv[2])

const variant = process.argv[3]
assert.ok(["react", "timeline"].includes(variant))

async function cycle() {
  allocationVisit(variant === "react")
  assert.equal(document.querySelectorAll(".posts > .post").length, 200)
  assert.match(document.querySelectorAll(".post")[1].textContent, /edit 20/)
  releaseVisit()
  delete globalThis.releaseVisit
  assert.equal(drain(), 0)
  await new Promise(resolve => setImmediate(resolve))
}

async function run() {
  for (let n = 0; n < 3; n++) await cycle()
  global.gc()
  writeSync(1, "BEGIN\n")
  for (let n = 0; n < 20; n++) await cycle()
  writeSync(1, "BOUNDARY\n")
  global.gc()
  writeSync(1, "END\n")
  window.close()
}
run().catch(error => { console.error(error); process.exitCode = 1 })
