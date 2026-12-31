package marubinotto.examples

import org.scalajs.dom
import scala.scalajs.js
import marubinotto.vdom.{BrowserProbe, Root, VNode}
import Widgets.*

object WidgetProbe {
  def main(args: Array[String]): Unit = {
    val host = dom.document.body
    val root = Root(host)
    val baseline = BrowserProbe.run(root,host)
    run(host,root.render,() => root.unmount(),baseline)
  }

  def run(host: dom.Element, render: VNode => Unit, close: () => Unit, label: String): Unit = {
    host.setAttribute("data-stage","presentation")
    PresentationProbe.shared(host,render)
    host.setAttribute("data-stage","viewer")
    ViewerProbe.run(host,render) {
      widgets(host,render,close,label + " disclosure=ok races=ok focus=ok viewer=ok")
    }
  }

  private def widgets(host: dom.Element, render: VNode => Unit,
      close: () => Unit, label: String): Unit = {
    val q = Driver[String](_ => sys.error("unexpected"))
    val sibling = marubinotto.vdom.Local.Kind[Boolean]()(false,q.local) { (b,set) =>
      marubinotto.vdom.html.button(marubinotto.vdom.html.className := "local",
        marubinotto.vdom.html.onClick := (_ => set(!_)))(b.toString)
    }
    def alongside(v: VNode): Unit = render(marubinotto.vdom.html.group()(v,sibling))
    def toggle(): Unit = {
      host.querySelector(".local").asInstanceOf[dom.HTMLElement].click()
      q.drain()
    }
    host.setAttribute("data-stage","scroll")
    alongside(messages("first",1))
    val box = host.querySelector("div[style]").asInstanceOf[dom.HTMLElement]
    require(box.scrollTop > 0)
    box.scrollTop = 4
    toggle()
    require(box.scrollTop == 4)
    alongside(messages("manual",1))
    require(box.scrollTop == 4)
    alongside(messages("again",2))
    require(box.scrollTop > 4)

    def fire(target: dom.EventTarget, name: String, x: Int): Unit = {
      val e = js.Dynamic.newInstance(js.Dynamic.global.MouseEvent)(
        name, js.Dynamic.literal(clientX=x,bubbles=true))
      target.dispatchEvent(e.asInstanceOf[dom.Event])
    }
    host.setAttribute("data-stage","drag")
    var sizes = Vector.empty[Int]
    alongside(pane(Pane(100))(_ => sys.error("stale")))
    fire(host.querySelector("button"),"mousedown",5)
    alongside(pane(Pane(100,reverse=true))(n => sizes :+= n))
    toggle()
    fire(dom.document,"mousemove",15)
    fire(dom.document,"mouseup",15)
    require(sizes == Vector(90))

    host.setAttribute("data-stage","viewport")
    var events = Vector.empty[Reading]
    def show(a: Area): Unit = render(area(a)(e => events :+= e))
    def view = host.querySelector("[data-view]").asInstanceOf[dom.HTMLElement]
    val a = Area("A",30)
    show(a)
    val old = view
    show(a.copy(version=Some("2")))
    require(view != old && view.scrollTop == 30 && view.scrollWidth > view.clientWidth)
    view.scrollTop = 91

    def waitFor(signal: => Boolean)(next: => Unit): Unit =
      dom.window.setTimeout(() => {
        if (signal) next else waitFor(signal)(next)
      },20)

    waitFor(events.exists(_.reason == "resize") && events.exists(_.reason == "scroll")) {
      events = Vector.empty
      view.style.height = "100px"
      waitFor(events.exists(_.reason == "resize")) {
        show(Area("B",17))
        val saved = events.filter(_.reason == "final")
        require(saved.map(e => e.id -> e.top) == Vector("A" -> 91.0))
        require(view.scrollTop == 17)
        show(a.copy(offset=saved.head.top))
        require(view.scrollTop == 91)
        close()
        require(events.filter(_.reason == "final").map(_.top) == Vector(91,17,91))
        dom.document.body.setAttribute("result",label + " requests=ok drag=90 resize=ok final=91/17/91")
      }
    }
  }
}
