package marubinotto.components

import org.scalajs.dom
import scala.scalajs.js.Dynamic.{literal => jso}
import marubinotto.react._
import marubinotto.react.Hooks._
import marubinotto.react.html._

object ImageViewer {
  private case class View(x: Double = 0, y: Double = 0, scale: Double = 1) {
    def zoom(factor: Double): View = {
      val next = math.min(16, math.max(0.25, scale * factor))
      View(x * next / scale, y * next / scale, next)
    }
  }

  private[components] def control(label: String, hint: String = "")(
      action: => Unit
  ): ReactNode = {
    val description = if (hint.isEmpty) label else hint
    button(
      `type` := "button",
      title := description,
      (aria - "label") := description,
      onClick := (_ => action)
    )(label)
  }

  private case class Preview(url: String, alt: String, className: String)

  def zoomable(url: String, alt: String, className: String): ReactNode =
    preview(Preview(url, alt, className)).withKey(url)

  private val preview = FunctionalComponent[Preview] { props =>
    val (expanded, expand) = useState(false)
    Fragment(
      button(
        `type` := "button",
        className := "zoomable-image",
        (aria - "haspopup") := "dialog",
        onMouseDown := (_.stopPropagation()),
        onPointerDown := (_.stopPropagation()),
        onDoubleClick := (_.stopPropagation()),
        onClick := (e => {
          e.stopPropagation()
          expand(true)
        })
      )(
        img(
          className := props.className,
          src := props.url,
          alt := props.alt,
          draggable := false
        )()
      ),
      Option.when(expanded)(
        ImageViewer(props.url, props.alt, () => expand(false))
      )
    )
  }

  private case class Props(url: String, alt: String, close: () => Unit)

  def apply(url: String, alt: String, close: () => Unit): ReactNode =
    component(Props(url, alt, close))

  private val showDialog: dom.HTMLDialogElement => (() => Unit) = element => {
    element.showModal()
    () => element.close()
  }

  private val component = FunctionalComponent[Props] { props =>
    val drag = useRef(Option.empty[(Double, Double)])
    val (view, set) = useState(View())
    def zoom(factor: Double): Unit = set.update(_.zoom(factor))

    def startDrag(e: SyntheticPointerEvent[dom.html.Div]): Unit = {
      e.currentTarget.setPointerCapture(e.pointerId)
      drag.current = Some((e.clientX - view.x, e.clientY - view.y))
    }
    def move(e: SyntheticPointerEvent[dom.html.Div]): Unit =
      drag.current.foreach { (x, y) =>
        set(view.copy(x = e.clientX - x, y = e.clientY - y))
      }

    val transform = s"translate(${view.x}px,${view.y}px) scale(${view.scale})"
    dialog(
      ref.cleanup(showDialog),
      className := "image-viewer",
      onCancel := props.close,
      onMouseDown := (_.stopPropagation()),
      onPointerDown := (_.stopPropagation()),
      onClick := (_.stopPropagation()),
      onDoubleClick := (_.stopPropagation()),
      onKeyDown := (_.stopPropagation()),
      (aria - "label") := props.alt
    )(
      div(className := "image-tools")(
        control("−", "Zoom out") { zoom(0.8) },
        control(s"${math.round(view.scale * 100)}%", "Fit") { set(View()) },
        control("+", "Zoom in") { zoom(1.25) },
        control("×", "Close") { props.close() }
      ),
      div(
        className := "image-pan",
        onWheel := (e => zoom(if (e.deltaY < 0) 1.1 else 1 / 1.1)),
        onPointerDown := startDrag,
        onPointerMove := move,
        onLostPointerCapture := (() => drag.current = None)
      )(
        img(
          src := props.url,
          alt := props.alt,
          draggable := false,
          style := jso(transform = transform)
        )()
      )
    )
  }
}
