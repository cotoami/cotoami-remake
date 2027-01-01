async function test() {
  const check = (ok, label) => { if (!ok) throw Error(label) }
  const row = id => document.querySelector('[data-flip-id="' + id + '"]')
  const css = document.createElement("style")
  css.textContent = ".header{height:60px}.scroll-viewport{height:80px;overflow:auto}"
  document.head.appendChild(css)
  window.matchMedia = () => ({matches:false})
  showPosts("ab", 0)
  const b = row("b")
  const box = document.querySelector(".expand")
  const folded = b.getBoundingClientRect().top
  box.click()
  flushPosts()
  const image = box.firstElementChild
  image.src = "data:image/svg+xml," + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="40" height="50"/>')
  await image.decode()
  const top = b.getBoundingClientRect().top
  check(top - folded === 50, "decoded local expansion")
  showPosts("cab", 60)
  const motion = b.getAnimations()[0]
  check(motion && Math.abs(b.getBoundingClientRect().top - top) < 1, "sibling + prepend")
  check(motion.effect.getKeyframes()[0].transform.includes("-100"), "viewport coordinates")
  showPosts("ca", 60)
  check(!b.isConnected && motion.playState === "idle", "delete interrupts")
  showPosts("cab", 60)
  check(row("b") !== b && !row("b").getAnimations().length, "id reuse")
  showPosts("abc", 60)
  const move = row("b").getAnimations()[0]
  check(move, "reorder")
  stopPosts()
  check(move.playState === "idle", "dispose")
  return "events=timeline-motion"
}
test().then(result => document.body.setAttribute("result", result),
  error => document.body.setAttribute("result", String(error)))
