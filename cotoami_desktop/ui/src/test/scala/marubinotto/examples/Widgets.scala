package marubinotto.examples

import marubinotto.vdom.Controller.*
import marubinotto.vdom.html.*
import org.scalajs.dom

object Widgets {
  def messages(text: String, request: Int) =
    div(style("height") := "60px", style("overflow") := "auto")(
      div(style("min-height") := "200px")(text),
      div(key := "bottom", bottom.bind(request)(_ => ()))())

  private val bottom = Kind[Int,Unit] { (marker, _, _) =>
    new Instance[Int] {
      private var last = Option.empty[Int]
      def mount(id: Int) = update(id)
      def update(id: Int): Unit = if (!last.contains(id)) {
        marker.scrollIntoView(false)
        last = Some(id)
      }
      def dispose() = ()
    }
  }

  import scala.scalajs.js

  case class Pane(size: Int, vertical: Boolean = false, reverse: Boolean = false,
      enabled: Boolean = true)

  def pane(p: Pane)(receive: Int => Unit) = {
    val axis = if (p.vertical) "column" else "row"
    val direction = if (p.reverse) axis + "-reverse" else axis
    div(key := "split", style("display") := "flex", style("flex-direction") := direction)(
      div(style("color") := "red", drag.bind(p)(receive))(
        button(disabled := !p.enabled)("Resize")),
      div(style("flex") := "1")("Secondary"))
  }

  private val drag = Kind[Pane,Int] { (el, _, send) =>
    new Instance[Pane] {
      private val doc = el.ownerDocument
      private var config = Pane(0)
      private var size = 0
      private var previous = Option.empty[dom.MouseEvent]
      private def paint(): Unit = {
        el.style.width = if (config.vertical) "" else s"${size}px"
        el.style.height = if (config.vertical) s"${size}px" else ""
      }
      private val move: js.Function1[dom.MouseEvent,Unit] = e => previous.foreach { from =>
        val delta = if (config.vertical) e.clientY - from.clientY else e.clientX - from.clientX
        previous = Some(e)
        size = (size + (if (config.reverse) -delta else delta)).max(0).toInt
        paint()
        send(size)
      }
      private val up: js.Function1[dom.MouseEvent,Unit] = _ => stop()
      private def stop(): Unit = if (previous.nonEmpty) {
        previous = None
        doc.removeEventListener("mousemove",move)
        doc.removeEventListener("mouseup",up)
        el.style.setProperty("user-select","","")
      }
      private val down: js.Function1[dom.MouseEvent,Unit] = e =>
        if (config.enabled && previous.isEmpty && e.target == el.firstChild) {
          previous = Some(e)
          el.style.setProperty("user-select","none","")
          doc.addEventListener("mousemove",move)
          doc.addEventListener("mouseup",up)
        }
      def mount(p: Pane): Unit = {
        el.addEventListener("mousedown",down)
        update(p)
      }
      def update(p: Pane): Unit = {
        if (!p.enabled) stop()
        if (p.size != config.size) size = p.size
        config = p
        paint()
      }
      def dispose(): Unit = {
        config = config.copy(enabled = false)
        stop()
        el.removeEventListener("mousedown",down)
        el.style.width = ""
        el.style.height = ""
      }
    }
  }
}
