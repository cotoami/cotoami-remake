package marubinotto.react

import marubinotto.components.ScrollArea
import scala.scalajs.js

private class RestoreObserver extends js.Object {
  def observe(el: js.Any): Unit = ()
  def disconnect(): Unit = ()
}

class ScrollRestoreSpec extends ReactMount {
  test("read the connected viewport on removal and restore before a new jump") {
    mounted { (root, host) =>
      val g = js.Dynamic.global.globalThis
      val resize = g.ResizeObserver
      val mutation = g.MutationObserver
      g.ResizeObserver = js.constructorOf[RestoreObserver]
      g.MutationObserver = g.window.MutationObserver
      g.window.cancelAnimationFrame = ((_: Int) => ()): js.Function1[Int, Unit]
      var saved = Option.empty[Double]
      var jumps = 0
      g.window.HTMLElement.prototype.scrollTo = ((_: js.Dynamic) => {
        jumps += 1
      }): js.Function1[js.Dynamic, Unit]
      def show(key: String) = Flush(() => root.render(
        ScrollArea(setScrollTop = saved, scrollToTopWhen = Some(key),
          onUnmounted = Some(y => saved = Some(y)))(html.div()("rows"))
      ))
      def viewport = host.querySelector(".scroll-viewport")
      try {
        show("1")
        val first = viewport
        // WebKit reports zero for detached scroll containers.
        val offset: js.Function0[Double] = () => if (host.contains(first)) 350.5 else 0
        js.Dynamic.global.Object.defineProperty(first, "scrollTop", js.Dynamic.literal(get = offset))
        Flush(() => root.render(html.div()("details")))
        assert(saved.contains(350.5))
        show("1")
        assert(viewport.scrollTop == 350.5 && jumps == 1)
        show("2")
        assert(jumps == 2)
        viewport.scrollTop = 82.5
        Flush(() => root.render(html.div()("details again")))
        assert(saved.contains(82.5))
        show("2")
        assert(viewport.scrollTop == 82.5 && jumps == 2)
      } finally {
        Flush(() => root.render(html.div()()))
        g.ResizeObserver = resize
        g.MutationObserver = mutation
      }
    }
  }
}
