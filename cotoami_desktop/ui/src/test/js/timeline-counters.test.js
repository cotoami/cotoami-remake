import test from "node:test"
import assert from "node:assert/strict"
import {runInNewContext} from "node:vm"
import {profileTimeline} from "./timeline-counters.mjs"

test("Desktop census groups Scala.js constructor calls and preserves sampled objects", () => {
  const file = "cotoami-opt/cotoami.-Model.js"
  const model = "function $c_Lcotoami_Model() {\n this.ok = true;\n}"
  const other = "function $c_Lmarubinotto_Node() {\n}\nfunction $c_O() {\n}"
  assert.equal(profileTimeline(model, "test/" + file.split("/")[1], true), undefined)
  assert.equal(profileTimeline(other, "cotoami-opt/internal.js"), undefined)
  assert.throws(() => profileTimeline("unknown", file, true), /constructor changed/)
  const counts = []
  let sampled
  const code = [profileTimeline(model, file, true),
    profileTimeline(other, "cotoami-opt/internal.js", true),
    "new $c_O(); new $c_Lmarubinotto_Node(); new $c_Lcotoami_Model()"].join("\n")
  const result = runInNewContext(code, {timelineTrace: {
    constructed: group => counts.push(group),
    allocate: (name, obj) => { assert.equal(name, "Model"); sampled = obj }
  }})
  assert.equal(result, sampled)
  assert.equal(result.ok, true)
  assert.deepEqual(counts, ["library", "ui", "app"])
  assert.equal(runInNewContext(code).ok, true)
})

test("lifetime probes observe generated VDOM objects only in the dedicated run", () => {
  const file = "cotoami-opt/internal.js"
  const source = "function $c_Lmarubinotto_vdom_Root$Mounted() {\n}\nnew $c_Lmarubinotto_vdom_Root$Mounted()"
  const objects = []
  const context = {timelineTrace: {allocate: (key, obj) => objects.push([key, obj])}}
  runInNewContext(profileTimeline(source, file, true), context)
  assert.equal(objects.length, 0)
  const mounted = runInNewContext(profileTimeline(source, file, true, true), context)
  assert.deepEqual(objects, [["Mounted", mounted]])
})
