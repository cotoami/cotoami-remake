package marubinotto.react

import marubinotto.components.SplitView
import marubinotto.components.SplitView.*
import marubinotto.vdom
import org.scalajs.dom
import scala.scalajs.js

class SplitViewSpec extends ReactMount {
  test("reverse drag survives redraw, clamps, and releases document listeners on disposal") {
    mounted { (_, container) =>
      val host = dom.document.createElement("div")
      container.appendChild(host)
      val root = new vdom.Root(host)
      var sizes = Vector.empty[Int]
      val initial = Layout(false, 80, reverse = true,
        onPrimarySizeChanged = _ => fail("stale callback"))
      def render(layout: Layout): Unit = {
        val pane = Pane(vdom.html.div()())
        root.render(SplitView(layout, pane, pane))
      }
      def mouse(target: dom.EventTarget, name: String, y: Int): Unit = {
        target.dispatchEvent(js.Dynamic.newInstance(js.Dynamic.global.window.MouseEvent)(
          name, js.Dynamic.literal(clientY = y)).asInstanceOf[dom.Event])
        ()
      }
      render(initial)
      val bar = host.querySelector(".separator")
      val main = host.querySelector(".split-pane-bottom").asInstanceOf[dom.HTMLElement]
      js.Dynamic.global.Object.defineProperty(host.firstChild, "clientHeight", js.Dynamic.literal(value = 100))
      mouse(bar, "mousedown", 50)
      mouse(dom.document, "mousemove", 40)
      val updated = initial.copy(onPrimarySizeChanged = n => sizes :+= n)
      render(updated)
      assert(main.style.height == "90px" && bar.classList.contains("moving"))
      mouse(dom.document, "mousemove", 10)
      mouse(dom.document, "mouseup", 10)
      assert(sizes == Vector(100))
      val resized = updated.copy(resize = updated.resize.trigger(30))
      render(resized)
      render(resized)
      mouse(bar, "mousedown", 0)
      root.close()
      mouse(dom.document, "mouseup", 0)
      mouse(bar, "mousedown", 0)
      mouse(dom.document, "mouseup", 0)
      assert(sizes == Vector(100, 30))
    }
  }
}
