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

  case class Area(id: String, offset: Double, threshold: Int = 0,
      version: Option[String] = Some("1"))
  case class Reading(id: String, top: Double, bottom: Boolean, reason: String)

  private val viewport = Part.div()
  private val content = Part.div()
  private val horizontal = Part.div()
  private val vertical = Part.div()

  def area(a: Area)(receive: Reading => Unit) =
    div(key := a.id, attr("data-room") := a.id, scrolling.bind(a)(receive))(
      a.version.map(v => div(key := v, viewport.bind, attr("data-view") := v,
        style("overflow") := "auto", style("width") := "120px", style("height") := "80px")(
        div(content.bind, style("width") := "300px", style("height") := "500px")(a.id))),
      div(horizontal.bind)(), div(vertical.bind)())

  private val scrolling = Kind[Area,Reading] { (_, parts, send) =>
    new Instance[Area] {
      private var current = Option.empty[Area]
      private var active = Option.empty[Watch]

      private def measure(v: dom.html.Div, reason: String): Unit = {
        val a = current.get
        def track(part: Part[dom.html.Div], visible: Double, total: Double): Unit =
          parts(part).foreach(_.style.display = if (visible < total) "block" else "none")
        track(horizontal,v.clientWidth,v.scrollWidth)
        track(vertical,v.clientHeight,v.scrollHeight)
        send(Reading(a.id,v.scrollTop,v.scrollHeight - v.clientHeight - v.scrollTop <= a.threshold,reason))
      }

      private class Watch(val view: dom.html.Div, val body: dom.html.Div) {
        private def notifyIfCurrent(reason: String): Unit =
          if (active.contains(this)) measure(view,reason)
        private val scroll: js.Function1[dom.Event,Unit] = _ => notifyIfCurrent("scroll")
        private val resize: js.Function0[Unit] = () => notifyIfCurrent("resize")
        private val observer = js.Dynamic.newInstance(js.Dynamic.global.window.ResizeObserver)(resize)
        def start(): Unit = {
          view.addEventListener("scroll",scroll)
          observer.observe(view)
          observer.observe(body)
          ()
        }
        def stop(): Unit = {
          view.removeEventListener("scroll",scroll)
          observer.disconnect()
          ()
        }
      }
      private def disconnect(): Unit = {
        val old = active
        active = None
        old.foreach(_.stop())
      }
      def mount(a: Area) = update(a)
      def update(a: Area): Unit = {
        val restore = !current.exists(_.offset == a.offset)
        current = Some(a)
        parts(viewport) match {
          case None =>
            disconnect()
            List(horizontal,vertical).foreach(p => parts(p).foreach(_.style.display = "none"))
          case Some(view) =>
            val body = parts(content).get
            val replace = !active.exists(w => w.view == view && w.body == body)
            if (replace) {
              disconnect()
              active = Some(new Watch(view,body))
              active.foreach(_.start())
            }
            if (replace || restore) view.scrollTop = a.offset
            if (replace || restore) measure(view,"restore")
        }
      }
      def dispose(): Unit = {
        disconnect()
        parts(viewport).foreach(measure(_,"final"))
        List(horizontal,vertical).foreach(p => parts(p).foreach(_.style.display = ""))
      }
    }
  }
}
