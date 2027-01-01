package marubinotto.components

import marubinotto.vdom.*
import html.*
import org.scalajs.dom
import scala.scalajs.js

/** A dialog owns its observer and pointer capture only while expanded. */
final class VImageViewer(enqueue: Local.Work => Unit) {
  private val expansion = Local.Kind[Boolean]()
  private case class State(view: ImageViewer.View = ImageViewer.View(), fit: Double = 0)
  private val state = Local.Kind[State]()
  private val modal = Controller.Kind[Unit, Option[Double]] { (el, _, send) =>
    new Controller.Instance[Unit] {
      private val dialog = el.asInstanceOf[dom.HTMLDialogElement]
      private val image = el.querySelector("img").asInstanceOf[dom.html.Image]
      private val area = el.querySelector(".image-pan").asInstanceOf[dom.HTMLElement]
      private val cancel: js.Function1[dom.Event, Unit] = e => { e.preventDefault(); send(None) }
      private val observer = new dom.ResizeObserver((_, _) => measure())
      private val load: js.Function1[dom.Event, Unit] = _ => measure()
      private def measure(): Unit =
        if (image.naturalWidth > 0 && image.naturalHeight > 0)
          send(Some(math.min(area.clientWidth.toDouble / image.naturalWidth,
            area.clientHeight.toDouble / image.naturalHeight)))
      def mount(input: Unit): Unit = {
        dialog.addEventListener("cancel", cancel)
        image.addEventListener("load", load)
        dialog.showModal()
        observer.observe(area)
        observer.observe(image)
        measure()
      }
      def update(input: Unit): Unit = ()
      def dispose(): Unit = {
        observer.disconnect()
        image.removeEventListener("load", load)
        dialog.removeEventListener("cancel", cancel)
        dialog.close()
      }
    }
  }

  def preview(url: String, text: ImageViewer.Labels): VNode =
    expansion(false, enqueue, Some(url)) { (open, set) =>
      group()(
        button(attr("type") := "button", className := "zoomable-image",
          attr("aria-haspopup") := "dialog", onMouseDown := (_.stopPropagation()),
          onPointerDown := (_.stopPropagation()), onDoubleClick := (_.stopPropagation()),
          onClick := (e => { e.stopPropagation(); set(_ => true) }))(
          Tag("img")(className := "media-image", attr("src") := url,
            attr("alt") := "Image content", attr("draggable") := "false")()),
        Option.when(open)(dialog(url, "Image content", text, () => set(_ => false)))
      )
    }

  def dialog(url: String, alt: String, text: ImageViewer.Labels, close: () => Unit): VNode =
    state(State(), enqueue, Some(url)) { (s, set) =>
      val scale = s.view.scale.getOrElse(s.fit)
      def zoom(factor: Double): Unit = set(old =>
        if (old.fit > 0) old.copy(view = old.view.zoom(factor, old.fit)) else old)
      def mode(label: String, hint: String, target: Option[Double]) =
        button(attr("type") := "button", attr("title") := hint,
          attr("aria-pressed") := (s.view.scale == target).toString,
          onClick := (_ => set(_.copy(view = ImageViewer.View(scale = target)))))(label)
      def control(label: String, hint: String)(action: => Unit) =
        button(attr("type") := "button", attr("title") := hint, attr("aria-label") := hint,
          onClick := (_ => action))(label)
      Tag("dialog")(className := "image-viewer", attr("aria-label") := alt,
        modal.bind(()) {
          case None => close()
          case Some(fit) => set(_.copy(fit = fit))
        },
        onMouseDown := (e => e.target match {
          case el: dom.Element if el.hasAttribute("data-tauri-drag-region") => ()
          case _ => e.stopPropagation()
        }),
        onPointerDown := (_.stopPropagation()), onClick := (_.stopPropagation()),
        onDoubleClick := (_.stopPropagation()), onKeyDown := (_.stopPropagation()))(
        div(className := "image-tools", attr("data-tauri-drag-region") := "true")(
          mode(text.fit, text.fitHint, None), mode(text.actualSize, text.actualSizeHint, Some(1.0)),
          control("−", text.zoomOut)(zoom(0.8)),
          span(className := "zoom-level")(
            if (scale <= 0) "…" else if (scale < 0.01) "<1%" else s"${math.round(scale * 100)}%"),
          control("+", text.zoomIn)(zoom(1.25)), control("×", text.close)(close())
        ),
        div(className := "image-pan", pan.bind(()) { case (dx, dy) =>
          set(old => old.copy(view = old.view.copy(x = old.view.x + dx, y = old.view.y + dy)))
        }, onWheel := (e => zoom(if (e.asInstanceOf[dom.WheelEvent].deltaY < 0) 1.1 else 1 / 1.1)))(
          Tag("img")(attr("src") := url, attr("alt") := alt, attr("draggable") := "false",
            style("transform") := s"translate(${s.view.x}px,${s.view.y}px) scale($scale)")()
        )
      )
    }

  private val pan = Controller.Kind[Unit, (Double, Double)] { (el, _, send) =>
    new Controller.Instance[Unit] {
      private var drag = Option.empty[(Double, Double, Double)]
      private val down: js.Function1[dom.PointerEvent, Unit] = e => {
        el.setPointerCapture(e.pointerId)
        drag = Some((e.pointerId, e.clientX, e.clientY))
      }
      private val move: js.Function1[dom.PointerEvent, Unit] = e =>
        drag.filter(_._1 == e.pointerId).foreach { (_, x, y) =>
          send((e.clientX - x, e.clientY - y))
          drag = Some((e.pointerId, e.clientX, e.clientY))
        }
      private val lost: js.Function1[dom.PointerEvent, Unit] = e =>
        drag = drag.filterNot(_._1 == e.pointerId)
      def mount(input: Unit): Unit = {
        el.addEventListener("pointerdown", down)
        el.addEventListener("pointermove", move)
        el.addEventListener("lostpointercapture", lost)
      }
      def update(input: Unit): Unit = ()
      def dispose(): Unit = {
        el.removeEventListener("pointerdown", down)
        el.removeEventListener("pointermove", move)
        el.removeEventListener("lostpointercapture", lost)
        drag.foreach { (id, _, _) => if (el.hasPointerCapture(id)) el.releasePointerCapture(id) }
        drag = None
      }
    }
  }
}
