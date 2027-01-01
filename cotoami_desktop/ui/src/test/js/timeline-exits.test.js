import test from "node:test"
import assert from "node:assert/strict"
import {captureExit, inspectExit} from "./timeline-exits.mjs"

test("exit probe distinguishes disconnected subtrees and cleared React links", () => {
  const button = {}
  const article = {contains: n => n === button, querySelector: () => button}
  const list = {contains: n => n === article}
  const viewport = {contains: n => n === list}
  const instance = {root: {host: list}, get unexpected() { throw Error("getter") }}
  const host = {stateNode: list, return: {stateNode: instance}}
  list.__reactFiber$test = host
  viewport.__reactFiber$test = {stateNode: viewport}
  const previous = globalThis.document
  try {
    globalThis.document = {createElement: () => ({})}
    const refs = captureExit(viewport, list, article)
    assert.equal(article.timelineProbeArticle0, undefined)
    captureExit(viewport, list, article, 0)
    assert.ok(article.timelineProbeArticle0 && host.timelineProbeHost0 && instance.timelineProbeInstance0)
    assert.ok(Object.values(refs).every(r => r instanceof WeakRef))
    assert.deepEqual(inspectExit(refs).edges, ["outer.viewport", "host.list", "host.owner",
      "owner.instance", "instance.*.list", "viewport.list", "list.article", "article.button"])
    host.return = host.stateNode = instance.root = null
    list.contains = () => false
    refs.owner = {deref: () => undefined}
    assert.deepEqual(inspectExit(refs).edges, ["outer.viewport", "viewport.list", "article.button"])
    viewport.isConnected = true
    assert.throws(() => inspectExit(refs), /reconnected/)
    assert.deepEqual(inspectExit({}), {live: [], edges: []})
  } finally {
    if (previous === undefined) delete globalThis.document
    else globalThis.document = previous
  }
})
