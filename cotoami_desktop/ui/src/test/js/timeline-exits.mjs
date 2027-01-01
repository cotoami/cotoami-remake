// Only the isolated readiness app uses React internals. Keep the captured
// objects in a separate synchronous scope from the async navigation driver.
export function captureExit(viewport, list, article, visit) {
  function fiber(node) {
    const key = Object.keys(node).find(k => k.startsWith("__reactFiber$"))
    const f = node[key]
    if (!f || f.stateNode !== node) throw Error("unexpected React host")
    return f
  }
  const host = fiber(list)
  const outer = fiber(viewport)
  const button = article.querySelector(".select-check-box")
  const owner = host.return
  const instance = owner.stateNode
  if (!viewport.contains(list) || !list.contains(article) || !button || !instance)
    throw Error("unexpected list ownership")
  const control = document.createElement("div")
  const targets = {viewport, list, article, button, outer, host, owner, instance, control, object: {}}
  if (visit !== undefined) {
    for (const [key, obj] of Object.entries({Viewport: viewport, List: list, Article: article,
      Button: button, Host: host, Owner: owner, Instance: instance})) {
      obj["timelineProbe" + key + visit] = {}
    }
  }
  return Object.fromEntries(Object.entries(targets).map(([k, obj]) => [k, new WeakRef(obj)]))
}

export function inspectExit(refs) {
  const live = Object.fromEntries(Object.entries(refs).flatMap(([k, ref]) => {
    const value = ref.deref()
    return value ? [[k, value]] : []
  }))
  const {viewport, list, article, button, outer, host, owner, instance} = live
  if ([viewport, list, article, button].some(n => n?.isConnected))
    throw Error("old Timeline reconnected")
  const edges = []
  function edge(from, to, name) {
    if (to && from === to) edges.push(name)
  }
  edge(outer?.stateNode, viewport, "outer.viewport")
  edge(host?.stateNode, list, "host.list")
  edge(host?.return, owner, "host.owner")
  edge(owner?.stateNode, instance, "owner.instance")
  // Scala.js Root stores its host directly. Look at data properties only,
  // without calling getters, following arbitrary graphs or exporting names.
  if (instance && list) {
    const data = obj => Object.values(Object.getOwnPropertyDescriptors(obj)).map(d => d.value)
    if (data(instance).some(x => x && typeof x === "object" && data(x).includes(list)))
      edges.push("instance.*.list")
  }
  if (list && viewport?.contains(list)) edges.push("viewport.list")
  if (article && list?.contains(article)) edges.push("list.article")
  if (button && article?.contains(button)) edges.push("article.button")
  return {live: Object.keys(live), edges}
}
