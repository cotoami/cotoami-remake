package marubinotto.react

import marubinotto.examples.{Driver,Presentation,PresentationProbe}
import org.scalajs.dom
import scala.scalajs.js

class PresentationSpec extends ReactMount {
  test("React refresh, local commits, source races and host removal") {
    mounted { (root,host) =>
      var key = "a"
      var renders = 0
      def show(v: marubinotto.vdom.VNode): Unit = {
        renders += 1
        Flush(() => root.render(Bridge(v).withKey(key)))
      }
      PresentationProbe.shared(host, show)
      val q = Driver[String](_ => fail())
      val p = Presentation(q)
      var selected = ""
      def row(label: String, opened: Boolean) =
        p.disclosure(opened,label)(() => selected = label)(p.diagram("A",false))
      show(row("old",false))
      def click() = host.querySelector("button").asInstanceOf[dom.HTMLElement].click()
      val before = renders
      click(); q.drain()
      assert(renders == before && host.querySelector("[data-diagram]") != null)
      show(row("new",false))
      host.querySelector("article").asInstanceOf[dom.HTMLElement].click()
      assert(selected == "new")
      click()
      key = "b"
      show(row("new",true)); q.drain()
      assert(host.querySelector("[data-diagram]") != null)
      click()
      Flush(() => root.render(html.div()()))
      show(row("back",false)); q.drain()
      assert(p.active == 0 && host.querySelector("[data-diagram]") == null)
      val button = host.querySelector("button")
      def press(k: String) = {
        val e = js.Dynamic.newInstance(js.Dynamic.global.window.KeyboardEvent)(
          "keydown",js.Dynamic.literal(key=k,cancelable=true,bubbles=true))
        button.dispatchEvent(e.asInstanceOf[dom.Event])
      }
      assert(press("Escape") && !press("ArrowRight"))
      q.drain()
      assert(button.getAttribute("aria-expanded") == "true")
      assert(selected == "new")
    }
  }
}
