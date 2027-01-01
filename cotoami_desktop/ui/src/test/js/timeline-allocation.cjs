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

const selection = process.argv[4] === "selection"
async function cycle() {
  if (selection) {
    for (const active of [true, false]) {
      toggleSelection(active)
      assert.equal(document.getElementsByClassName("new-ito").length, active ? 199 : 0)
    }
    await new Promise(resolve => setImmediate(resolve))
    return
  }
  allocationVisit(variant === "react")
  assert.equal(document.querySelectorAll(".posts > .post").length, 200)
  assert.match(document.querySelectorAll(".post")[1].textContent, /edit 20/)
  releaseVisit()
  delete globalThis.releaseVisit
  assert.equal(drain(), 0)
  await new Promise(resolve => setImmediate(resolve))
}

async function run() {
  if (selection) {
    selectionVisit(variant === "react")
    toggleSelection(false)
    assert.equal(document.querySelectorAll(".posts > .post").length, 200)
  }
  for (let n = 0; n < (selection ? 10 : 3); n++) await cycle()
  global.gc()
  writeSync(1, "BEGIN\n")
  for (let n = 0; n < (selection ? 100 : 20); n++) await cycle()
  writeSync(1, "BOUNDARY\n")
  global.gc()
  writeSync(1, "END\n")
  if (selection) {
    releaseVisit()
    delete globalThis.toggleSelection
    delete globalThis.releaseVisit
    assert.equal(drain(), 0)
  }
  window.close()
}
run().catch(error => { console.error(error); process.exitCode = 1 })
