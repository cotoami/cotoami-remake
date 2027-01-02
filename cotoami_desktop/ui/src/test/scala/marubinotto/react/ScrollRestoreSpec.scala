package marubinotto.react

import marubinotto.components.ScrollArea
import scala.scalajs.js

private class RestoreObserver extends js.Object {
  def observe(el: js.Any): Unit = ()
  def disconnect(): Unit = ()
}

class ScrollRestoreSpec extends ReactMount {
  Seq("React", "VDOM").foreach { renderer =>
    test(s"$renderer: removing a dragged scrollbar releases its pointer while connected") {
      mounted { (root, host) =>
        val g = js.Dynamic.global.globalThis
        val resize = g.ResizeObserver
        val mutation = g.MutationObserver
        g.ResizeObserver = js.constructorOf[RestoreObserver]
        g.MutationObserver = g.window.MutationObserver
        g.window.cancelAnimationFrame = ((_: Int) => ()): js.Function1[Int, Unit]
        try {
          def show(label: String): Unit = Flush(() => root.render(
            if (renderer == "VDOM") VDomHost("fixture", ScrollArea.view(marubinotto.vdom.VNode.Text(label)))
            else ScrollArea()(html.div()(label))
          ))
          show("rows")
          val track = host.querySelector(".scroll-track.vertical")
          val node = track.asInstanceOf[js.Dynamic]
          var captured = Option.empty[Double]
          var released = 0
          node.setPointerCapture = ((id: Double) => captured = Some(id)): js.Function1[Double, Unit]
          node.hasPointerCapture = ((id: Double) => captured.contains(id)): js.Function1[Double, Boolean]
          node.releasePointerCapture = ((id: Double) => {
            assert(host.contains(track) && captured.contains(id))
            released += 1
            captured = None
          }): js.Function1[Double, Unit]
          val down = js.Dynamic.newInstance(g.window.PointerEvent)(
            "pointerdown", js.Dynamic.literal(bubbles = true, pointerId = 7, button = 0)
          )
          node.firstElementChild.dispatchEvent(down)
          assert(captured.contains(7.0))
          show("updated")
          assert(track == host.querySelector(".scroll-track.vertical"))
          assert(captured.contains(7.0))
          Flush(() => root.render(html.div()()))
          assert(captured.isEmpty && released == 1)
          node.firstElementChild.dispatchEvent(down)
          assert(captured.isEmpty)
        } finally {
          g.ResizeObserver = resize
          g.MutationObserver = mutation
        }
      }
    }
  }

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
