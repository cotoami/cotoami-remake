package marubinotto.components

import org.scalajs.dom
import scala.scalajs.js
import marubinotto.{Action, optionalClasses}
import marubinotto.vdom.{Controller, VNode, html as v}

object SplitView {
  case class Pane(content: VNode, css: String = "", click: Option[() => Unit] = None)
  case class Layout(
      vertical: Boolean,
      initialPrimarySize: Int,
      reverse: Boolean = false,
      resizable: Boolean = true,
      resize: Action[Int] = Action.default,
      css: String = "",
      onResizeStart: () => Unit = () => (),
      onResizing: Int => Unit = _ => (),
      onResizeEnd: () => Unit = () => (),
      onPrimarySizeChanged: Int => Unit = _ => ()
  )

  private val primary = Controller.Part.div()
  private val separator = Controller.Part.div()
  private val behavior = new Controller.Kind[Layout, Unit]((host, parts, _) =>
    new Controller.Instance[Layout] {
      private var layout: Layout = scala.compiletime.uninitialized
      private var size = 0
      private var cursor = Option.empty[Double]
      private val document = host.ownerDocument
      private lazy val bar = parts(separator).get
      private def coordinate(e: dom.MouseEvent): Double =
        if (layout.vertical) e.clientX else e.clientY

      private def paint(): Unit = {
        val style = parts(primary).get.style
        style.width = if (layout.vertical) s"${size}px" else ""
        style.height = if (layout.vertical) "" else s"${size}px"
        host.classList.toggle("being-resized", cursor.isDefined)
        bar.classList.toggle("moving", cursor.isDefined)
      }

      private val start: js.Function1[dom.MouseEvent, Unit] = e =>
        if (layout.resizable && cursor.isEmpty) {
          cursor = Some(coordinate(e))
          document.addEventListener("mousemove", move)
          document.addEventListener("mouseup", stop)
          paint()
          layout.onResizeStart()
        }

      private val move: js.Function1[dom.MouseEvent, Unit] = e =>
        cursor.foreach { previous =>
          val point = coordinate(e)
          val delta = (point - previous).toInt
          val limit = if (layout.vertical) host.clientWidth else host.clientHeight
          cursor = Some(point)
          size = (if (layout.reverse) size - delta else size + delta).max(0).min(limit)
          paint()
          layout.onResizing(size)
        }

      private def release(): Unit = {
        cursor = None
        document.removeEventListener("mousemove", move)
        document.removeEventListener("mouseup", stop)
      }

      private val stop: js.Function1[dom.MouseEvent, Unit] = _ => {
        release()
        paint()
        val current = layout
        current.onPrimarySizeChanged(size)
        current.onResizeEnd()
      }

      def mount(input: Layout): Unit = {
        size = input.initialPrimarySize
        bar.addEventListener("mousedown", start)
        receive(input, true)
      }

      def update(input: Layout): Unit =
        receive(input, input.resize.triggered != layout.resize.triggered)

      private def receive(input: Layout, triggered: Boolean): Unit = {
        layout = input
        val requested = input.resize.parameter.filter(_ => triggered && input.resizable)
        requested.foreach(n => size = n)
        paint()
        requested.foreach(input.onPrimarySizeChanged)
      }

      def dispose(): Unit = {
        release()
        bar.removeEventListener("mousedown", start)
      }
    }
  )

  def apply(layout: Layout, first: Pane, second: Pane): VNode = {
    val (a, b) = if (layout.vertical) ("left", "right") else ("top", "bottom")
    def pane(p: Pane, main: Boolean) = {
      val side = if (main != layout.reverse) a else b
      val role = if (main) "primary" else "secondary"
      v.div(v.when(main)(primary.bind),
        v.className := s"split-pane-$role split-pane-$side ${p.css}".trim,
        v.onClick.optional(p.click.map(action => _ => action())))(p.content)
    }
    v.div(behavior.bind(layout)(_ => ()), v.className := optionalClasses(Seq(
      "split-pane" -> true, "vertical" -> layout.vertical, "horizontal" -> !layout.vertical,
      "reverse" -> layout.reverse, layout.css -> layout.css.nonEmpty
    )))(
      pane(first, true),
      v.div(separator.bind, v.className := (if (layout.resizable) "separator movable" else "separator"))(
        v.div(v.className := "separator-inner")()
      ),
      pane(second, false)
    )
  }
}
