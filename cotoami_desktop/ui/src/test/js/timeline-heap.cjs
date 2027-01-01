const {JSDOM} = require("jsdom")
const assert = require("node:assert/strict")
const {window} = new JSDOM("<body></body>")
Object.assign(globalThis, {window, document: window.document})
const refs = {}
globalThis.watch = (name, obj) => (refs[name] ??= []).push(new WeakRef(obj))
require(process.argv[2])
async function live() {
  for (let i = 0; i < 5; i++) {
    await new Promise(resolve => setImmediate(resolve))
    global.gc()
  }
  return Object.fromEntries(Object.entries(refs).map(([key, values]) =>
    [key, values.filter(ref => ref.deref()).length]))
}
async function run() {
  for (let round = 1; round <= 3; round++) {
    visit()
    const mounted = await live()
    releaseVisit()
    delete globalThis.releaseVisit
    const pending = await live()
    assert.equal(drain(), 1)
    const released = await live()
    console.log({round, mounted, pending, released})
    assert.equal(mounted.row, 1)
    assert.ok(mounted.edit >= 1 && mounted.edit <= 2) // React current and alternate
    assert.equal(mounted.graph + mounted.model + mounted.repository + mounted.unrelated, 0)
    for (const state of [pending, released]) assert.ok(Object.values(state).every(n => !n))
  }
  window.close()
}
run().catch(error => { console.error(error); process.exitCode = 1 })
