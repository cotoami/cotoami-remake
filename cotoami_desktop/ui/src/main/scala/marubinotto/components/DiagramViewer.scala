package marubinotto.components

import scala.scalajs.js
import scala.scalajs.js.Dynamic.{literal => jso}
import marubinotto.react._
import marubinotto.react.Hooks._
import marubinotto.react.html._

object DiagramViewer {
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

  def apply(url: String, close: js.Function0[Unit]): ReactNode =
    React.createElement(component, jso(url = url, close = close))

  private val component = React.component[js.Dynamic] { props =>
    val dialogRef = useRef[js.Dynamic](null)
    val drag = useRef(Option.empty[(Double, Double)])
    val (view, set) = useState(View())
    def zoom(factor: Double): Unit = set.update(_.zoom(factor))
    useEffect(
      () => {
        val element = dialogRef.current
        element.showModal()
        () => { element.close(); () }
      },
      Seq.empty
    )
    val down: js.Function1[js.Dynamic, Unit] = e => {
      e.currentTarget.setPointerCapture(e.pointerId)
      drag.current = Some(
        (
          e.clientX.asInstanceOf[Double] - view.x,
          e.clientY.asInstanceOf[Double] - view.y
        )
      )
    }
    val move: js.Function1[js.Dynamic, Unit] = e =>
      drag.current.foreach { (x, y) =>
        set(
          view.copy(
            x = e.clientX.asInstanceOf[Double] - x,
            y = e.clientY.asInstanceOf[Double] - y
          )
        )
      }
    val transform = s"translate(${view.x}px,${view.y}px) scale(${view.scale})"
    React.createElement(
      "dialog",
      jso(
        ref = dialogRef,
        className = "diagram-viewer",
        onCancel = props.close,
        onKeyDown = ((e: js.Dynamic) => e.stopPropagation()): js.Function1[
          js.Dynamic,
          js.Dynamic
        ],
        `aria-label` = "Mermaid"
      ),
      div(className := "diagram-tools")(
        control("−", "Zoom out") { zoom(0.8) },
        control(s"${math.round(view.scale * 100)}%", "Fit") { set(View()) },
        control("+", "Zoom in") { zoom(1.25) },
        control("×", "Close") { props.close() }
      ),
      React.createElement(
        "div",
        jso(
          className = "diagram-pan",
          onWheel = (
              (e: js.Dynamic) =>
                zoom(if (e.deltaY.asInstanceOf[Double] < 0) 1.1 else 1 / 1.1)
          ): js.Function1[js.Dynamic, Unit],
          onPointerDown = down,
          onPointerMove = move,
          onLostPointerCapture = (() => drag.current = None): js.Function0[Unit]
        ),
        React.createElement(
          "img",
          jso(
            src = props.url,
            alt = "Mermaid diagram",
            draggable = false,
            style = jso(transform = transform)
          )
        )
      )
    )
  }
}
