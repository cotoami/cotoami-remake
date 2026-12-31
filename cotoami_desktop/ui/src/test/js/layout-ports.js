export function masonry(host) {
  const stats = {reads:0,writes:0,notifications:0}
  let live = true, gutter, observed = new Set()
  function write(el,name,px) {
    const value = px + 'px'
    if (el.style[name] !== value) {
      stats.writes++
      el.style[name] = value
    }
  }
  function layout() {
    if (!live) return
    stats.reads++
    const width = host.getBoundingClientRect().width
    if (!width) return
    const columns = Math.max(1, Math.floor((width + gutter)/(100 + gutter)))
    const unit = (width - (columns-1)*gutter)/columns
    const items = [...host.children]
    for (const item of items) write(item,'width',unit)
    const heights = items.map(el => el.getBoundingClientRect().height)
    stats.reads += items.length
    const ends = Array(columns).fill(0)
    const positions = heights.map(h => {
      const top = Math.min(...ends)
      const column = ends.indexOf(top)
      ends[column] += h + 6
      return [column*(unit+gutter), top]
    })
    items.forEach((el,i) => {
      write(el,'left',positions[i][0])
      write(el,'top',positions[i][1])
    })
    write(host,'height',Math.max(0, Math.max(...ends)-6))
  }
  let resizeFrame
  const notify = () => {
    if (!live) return
    stats.notifications++
    // Writing the observed container height during delivery can trip WebKit's depth limit.
    cancelAnimationFrame(resizeFrame)
    resizeFrame = requestAnimationFrame(layout)
  }
  const observer = new ResizeObserver(notify)
  observer.observe(host)
  function release(item) {
    observer.unobserve(item)
    for (const name of ['width','top','left']) item.style.removeProperty(name)
  }
  return {stats,notify,update(p) {
    gutter = p.gutter
    const next = new Set(host.children)
    for (const item of observed) if (!next.has(item)) release(item)
    for (const item of next) if (!observed.has(item)) observer.observe(item)
    observed = next
    layout()
  },dispose() {
    live = false
    cancelAnimationFrame(resizeFrame)
    observed.forEach(release)
    observer.disconnect()
    host.style.removeProperty('height')
  }}
}

// Use the same stable scroll container before the first root write and
// after the last. A moving list origin masks changes above the list.
export function snapshot(list, viewport = list) {
  const origin = viewport.getBoundingClientRect()
  const left = origin.left - viewport.scrollLeft
  const top = origin.top - viewport.scrollTop
  return new Map(Array.from(list.children, el => {
    const rect = el.getBoundingClientRect()
    return [el.dataset.item, {el,x:rect.left-left,y:rect.top-top}]
  }))
}

export function flip(list, viewport = list) {
  const running = new Set()
  let retained, key, disposed = false
  const connected = () => list.isConnected && viewport.contains(list)
  function capture() {
    if (!disposed && connected()) return snapshot(list, viewport)
  }
  function cancel() {
    running.forEach(animation => animation.cancel())
    running.clear()
  }
  function dispose() {
    disposed = true
    cancel()
    retained = undefined
  }
  function update(p) {
    if (disposed) return
    if (!connected()) {
      cancel()
      retained = undefined
      return
    }
    const skip = p.reduced || p.unsupported || matchMedia('(prefers-reduced-motion: reduce)').matches
    if (p.flip === key && retained && !skip) return
    key = p.flip
    // A retained snapshot may predate local changes or image decoding.
    // Without a fresh caller snapshot there is no safe displacement.
    const before = p.before
    cancel()
    retained = capture()
    if (!before || skip) return
    for (const [id,{el,x,y}] of retained) {
      const old = before.get(id)
      if (old?.el !== el || !el.animate || (x === old.x && y === old.y)) continue
      const animation = el.animate([{transform:`translate(${old.x-x}px,${old.y-y}px)`},
        {transform:'translate(0,0)'}], {duration:250,easing:'ease-out'})
      running.add(animation)
      animation.onfinish = animation.oncancel = () => running.delete(animation)
    }
  }
  return {running, capture, dispose, update, get retained() { return retained }}
}
