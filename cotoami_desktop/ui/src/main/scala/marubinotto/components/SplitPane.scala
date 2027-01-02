package marubinotto.components

import scala.scalajs.js
import org.scalajs.dom
import org.scalajs.dom.html

import marubinotto.react._
import marubinotto.react.Hooks._
import marubinotto.react.html._
import marubinotto.react.SyntheticMouseEvent

import marubinotto.optionalClasses
import marubinotto.Action

object SplitPane {
  case class Props(
      vertical: Boolean, // true: "vertical", false: "horizontal"
      reverse: Boolean = false,
      initialPrimarySize: Int,
      resizable: Boolean = true,
      resize: Action[Int] = Action.default,
      className: Option[String] = None,
      onResizeStart: Option[() => Unit] = None,
      onResizing: Option[Int => Unit] = None,
      onResizeEnd: Option[() => Unit] = None,
      onPrimarySizeChanged: Option[Int => Unit] = None,
      primary: Primary.Props,
      secondary: Secondary.Props
  )

  def apply(
      vertical: Boolean,
      reverse: Boolean = false,
      initialPrimarySize: Int,
      resizable: Boolean = true,
      resize: Action[Int] = Action.default,
      className: Option[String] = None,
      onResizeStart: Option[() => Unit] = None,
      onResizing: Option[Int => Unit] = None,
      onResizeEnd: Option[() => Unit] = None,
      onPrimarySizeChanged: Option[Int => Unit] = None,
      primary: Primary.Props,
      secondary: Secondary.Props
  ) =
    component(
      Props(
        vertical,
        reverse,
        initialPrimarySize,
        resizable,
        resize,
        className,
        onResizeStart,
        onResizing,
        onResizeEnd,
        onPrimarySizeChanged,
        primary,
        secondary
      )
    )

  val PaneClassPrefix = "split-pane-"

  val component = FunctionalComponent[Props] { props =>
    val (primarySize, setPrimarySize) = useState(props.initialPrimarySize)
    val (moving, setMoving) = useState(false)

    val splitPaneRef = useDomRef[html.Div]()
    val separatorPosRef = useRef(Double.NaN)

    // Several mouse moves can arrive before React commits a new size.
    val primarySizeRef = useRef(primarySize)

    val onMouseDownOnSeparator =
      useCallback(
        (e: SyntheticMouseEvent[dom.HTMLDivElement]) => {
          if (props.resizable) {
            setMoving(true)
            if (props.vertical) {
              separatorPosRef.current = e.clientX
            } else {
              separatorPosRef.current = e.clientY
            }
            props.onResizeStart.map(_())
          }
        },
        Seq(props.resizable, props.vertical, props.onResizeStart)
      )

    // Define the following event listeners as js.Function1 to avoid implicit
    // conversion from scala.Function1 to js.Function1 when passing them to
    // addEventListener and removeEventListener, which won't work as expected
    // because they become different references as a result of conversion.

    val onMouseMove: js.Function1[dom.MouseEvent, Unit] =
      useCallback(
        (e: dom.MouseEvent) => {
          if (!separatorPosRef.current.isNaN()) {
            // calculate the changed primary size from the position of the mouse cursor
            val cursorPos = if (props.vertical) {
              e.clientX
            } else {
              e.clientY
            }

            val moved = (cursorPos - separatorPosRef.current).toInt
            var newSize =
              if (props.reverse)
                primarySizeRef.current - moved
              else
                primarySizeRef.current + moved

            separatorPosRef.current = cursorPos

            // keep it from resizing beyond the borders of the SplitPane
            if (splitPaneRef.value.orNull != null) {
              val splitPaneSize = if (props.vertical) {
                splitPaneRef.value.orNull.clientWidth
              } else {
                splitPaneRef.value.orNull.clientHeight
              }
              newSize = newSize.max(0).min(splitPaneSize)
            }

            primarySizeRef.current = newSize
            setPrimarySize(newSize)
            props.onResizing.foreach(_(newSize))
          }
        },
        Seq(props.vertical, props.reverse, props.onResizing)
      )

    val onMouseUp: js.Function1[dom.MouseEvent, Unit] = useCallback(
      (_: dom.MouseEvent) => {
        setMoving(false)
        if (!separatorPosRef.current.isNaN()) {
          separatorPosRef.current = Double.NaN
          props.onPrimarySizeChanged.map(_(primarySizeRef.current))
          props.onResizeEnd.map(_())
        }
      },
      Seq(props.onPrimarySizeChanged, props.onResizeEnd)
    )

    useLayoutEffect(
      () => {
        dom.document.addEventListener("mousemove", onMouseMove)
        dom.document.addEventListener("mouseup", onMouseUp)

        () => {
          dom.document.removeEventListener("mousemove", onMouseMove)
          dom.document.removeEventListener("mouseup", onMouseUp)
        }
      },
      Seq(onMouseMove, onMouseUp)
    )

    // resize
    useEffect(
      () => {
        if (props.resizable) {
          props.resize.parameter.foreach { newSize =>
            primarySizeRef.current = newSize
            setPrimarySize(newSize)
            props.onPrimarySizeChanged.map(_(newSize))
          }
        }
      },
      Seq(props.resize.triggered)
    )

    div(
      className := optionalClasses(
        Seq(
          ("split-pane", true),
          ("vertical", props.vertical),
          ("horizontal", !props.vertical),
          ("reverse", props.reverse),
          ("being-resized", moving),
          (props.className.getOrElse(""), props.className.nonEmpty)
        )
      ),
      ref := splitPaneRef
    )(
      Primary.render(props.primary, props.vertical, props.reverse, primarySize),
      div(
        className := optionalClasses(
          Seq(
            ("separator", true),
            ("moving", moving),
            ("movable", props.resizable)
          )
        ),
        onMouseDown := (onMouseDownOnSeparator(_))
      )(
        div(className := "separator-inner")
      ),
      Secondary.render(props.secondary, props.vertical, props.reverse)
    )
  }

  object Primary {
    case class Props(
        className: Option[String] = None,
        onClick: Option[() => Unit] = None
    )(children: ReactNode*) {
      def getChildren: Seq[ReactNode] = children
    }

    def render(props: Props, vertical: Boolean, reverse: Boolean, primarySize: Int): ReactNode =
      div(
        className := optionalClasses(
          Seq(
            (s"${PaneClassPrefix}primary", true),
            (positionalClass(vertical, reverse), true),
            (props.className.getOrElse(""), props.className.nonEmpty)
          )
        ),
        onClick := props.onClick,
        style := (if (vertical) js.Dynamic.literal(width = s"${primarySize}px")
                  else js.Dynamic.literal(height = s"${primarySize}px"))
      )(
        props.getChildren*
      )

    private def positionalClass(
        vertical: Boolean,
        reverse: Boolean
    ): String =
      (vertical, reverse) match {
        case (true, false)  => s"${PaneClassPrefix}left"
        case (true, true)   => s"${PaneClassPrefix}right"
        case (false, false) => s"${PaneClassPrefix}top"
        case (false, true)  => s"${PaneClassPrefix}bottom"
      }
  }

  object Secondary {
    case class Props(
        className: Option[String] = None,
        onClick: Option[() => Unit] = None
    )(children: ReactNode*) {
      def getChildren: Seq[ReactNode] = children
    }

    def render(props: Props, vertical: Boolean, reverse: Boolean): ReactNode =
      div(
        className := optionalClasses(
          Seq(
            (s"${PaneClassPrefix}secondary", true),
            (positionalClass(vertical, reverse), true),
            (props.className.getOrElse(""), props.className.nonEmpty)
          )
        ),
        onClick := props.onClick
      )(props.getChildren*)

    private def positionalClass(
        vertical: Boolean,
        reverse: Boolean
    ): String =
      (vertical, reverse) match {
        case (true, false)  => s"${PaneClassPrefix}right"
        case (true, true)   => s"${PaneClassPrefix}left"
        case (false, false) => s"${PaneClassPrefix}bottom"
        case (false, true)  => s"${PaneClassPrefix}top"
      }
  }
}
