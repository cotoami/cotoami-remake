package marubinotto.examples

import marubinotto.vdom.*
import html.*
import org.scalajs.dom
import scala.scalajs.js

object ViewerProbe {
  def run(host: dom.Element, render: VNode => Unit)(done: => Unit): Unit = {
    val q = Driver[String](_ => sys.error("unexpected application event"))
    val viewer = Viewer(q)
    def show(source: String, enabled: Boolean = true) = render(
      div(attr("tabindex") := "-1",className := "fallback")(
        viewer.preview("one","red",true),viewer.preview("two",source,enabled)))
    def el(selector: String) = host.querySelector(selector).asInstanceOf[dom.HTMLElement]
    def click(selector: String): Unit = { el(selector).click(); q.drain() }
    def dialog = el("dialog")
    def ready(next: => Unit): Unit =
      if (el("dialog img").style.transform.nonEmpty) next
      else dom.window.setTimeout(() => ready(next),20)
    // Two persistent native dialogs versus one shared selection.
    def native = Tag("dialog")()("preview")
    render(div()(native,native))
    val second = host.querySelectorAll("dialog")(1).asInstanceOf[dom.HTMLDialogElement]
    second.showModal()
    render(div()(native,native))
    require(second.open)
    second.close()
    var selected = Option.empty[String]
    val model = Driver[String] { id =>
      selected = Option.when(id.nonEmpty)(id)
      render(div()(selected.map(s => Tag("dialog")(attr("open") := "")(s))))
    }
    model.dispatch("two"); model.drain()
    require(dialog.textContent == "two" && host.querySelectorAll("dialog").length == 1)
    model.dispatch(""); model.drain()
    require(dialog == null)
    show("blue")
    val opener = el(".two")
    opener.focus()
    click(".two")
    require(dialog.contains(dom.document.activeElement) && viewer.live == 1)
    ready {
      val first = el("dialog img")
      val fit = first.style.transform
      click(".zoom")
      require(first.style.transform != fit)
      def mouse(target: dom.EventTarget, name: String, x: Int): Unit = {
        val e = js.Dynamic.newInstance(js.Dynamic.global.MouseEvent)(name,js.Dynamic.literal(clientX=x))
        target.dispatchEvent(e.asInstanceOf[dom.Event])
      }
      mouse(first,"mousedown",2)
      mouse(dom.document,"mousemove",15)
      mouse(dom.document,"mouseup",15)
      require(first.style.transform.contains("13px"))
      show("green")
      require(el("dialog img") != first && viewer.live == 1)
      ready {
        require(el("dialog img").style.transform == fit)
        first.dispatchEvent(new dom.Event("load"))
        click(".close")
        require(dialog == null && dom.document.activeElement == opener && viewer.live == 0)
        click(".two")
        ready {
          require(el("dialog img").style.transform == fit)
          show("green",false)
          val nativeDialog = dialog.asInstanceOf[js.Dynamic]
          if (js.typeOf(nativeDialog.requestClose) == "function") nativeDialog.requestClose()
          else dialog.dispatchEvent(new dom.Event("cancel"))
          dialog.dispatchEvent(new dom.Event("cancel"))
          q.drain()
          require(dialog == null && dom.document.activeElement == el(".fallback"))
          click(".one")
          render(VNode.Empty)
          require(viewer.live == 0)
          done
        }
      }
    }
  }
}
