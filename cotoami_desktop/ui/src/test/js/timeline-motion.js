async function test() {
  const check = (ok, label) => { if (!ok) throw Error(label) }
  const row = id => document.querySelector('[data-flip-id="' + id + '"]')
  const css = document.createElement("style")
  css.textContent = ".header{height:60px}.scroll-viewport{height:80px;overflow:auto}"
  document.head.appendChild(css)
  window.matchMedia = () => ({matches:false})
  showPosts("_ab", 0)
  showPosts("_cab", 0)
  const saved = row("c")
  showPosts("cab", 0)
  check(row("c") === saved && !saved.getAnimations().length, "saved row behind pending post")
  check(row("a").getAnimations().length, "siblings still move")
  showReactPosts("xy")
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
  const detached = animation => !animation.onfinish && !animation.oncancel && !animation.timeline
  showReactPosts("ab")
  check(move.playState === "idle" && detached(move) && detached(motion), "dispose")
  css.textContent += ".react-post{height:40px}"
  showReactPosts("cab")
  const react = row("b").getAnimations()[0]
  check(react && react.onfinish && react.oncancel, "React prepend")
  showReactPosts("bca")
  check(react.playState === "idle" && detached(react), "React interrupt")
  const final = row("b").getAnimations()[0]
  stopPosts()
  check(final.playState === "idle" && detached(final), "React dispose")
  return "events=timeline-motion"
}
test().then(result => document.body.setAttribute("result", result),
  error => document.body.setAttribute("result", String(error)))
