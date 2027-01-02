package cotoami.subparts.modeless

import scala.scalajs.js
import org.scalajs.dom
import org.scalajs.dom.html

import marubinotto.react._
import marubinotto.react.{Fragment, ReactNode, DomRef}
import marubinotto.react.Hooks._
import marubinotto.react.SyntheticMouseEvent
import marubinotto.react.html._

import marubinotto.optionalClasses

import cotoami.Context
import cotoami.subparts.PaneStock

object ModelessDialogFrame {

  object Defaults {
    val Left = 24.0
    val Top = 24.0
    val Width = "min(720px, calc(100vw - 32px))"
    val Height = "min(760px, calc(100vh - 48px))"
  }

  private case class Position(left: Double, top: Double)
  private case class MinimumSize(width: Double, height: Double)
  private case class DragState(
      mouseX: Double,
      mouseY: Double,
      left: Double,
      top: Double
  )
  private enum ResizeCorner {
    case TopLeft, TopRight, BottomLeft, BottomRight
  }
  private case class ResizeState(
      corner: ResizeCorner,
      mouseX: Double,
      mouseY: Double,
      left: Double,
      top: Double,
      width: Double,
      height: Double,
      minWidth: Double,
      minHeight: Double
  )
  private case class PanelBounds(width: Double, height: Double)
  case class PlacementBounds(left: Double, top: Double, width: Double, height: Double) {
    def right: Double = left + width
    def bottom: Double = top + height
  }

  private def viewportBounds: PlacementBounds =
    PlacementBounds(
      left = 0.0,
      top = 0.0,
      width = dom.window.innerWidth.toDouble,
      height = dom.window.innerHeight.toDouble
    )

  def activePlacementBounds(using context: Context): PlacementBounds =
    context.uiState match {
      case Some(uiState)
          if context.stockBrowser.opened &&
            uiState.paneOpened(PaneStock.PaneName) =>
        dom.document.getElementById(PaneStock.PaneId) match {
          case stock: dom.Element =>
            val stockRect = stock.getBoundingClientRect()
            val viewport = viewportBounds
            val measured =
              if (uiState.reverseMainPanes)
                PlacementBounds(
                  left = stockRect.right,
                  top = viewport.top,
                  width = viewport.right - stockRect.right,
                  height = viewport.height
                )
              else
                PlacementBounds(
                  left = viewport.left,
                  top = viewport.top,
                  width = stockRect.left - viewport.left,
                  height = viewport.height
                )
            if (measured.width > 0.0 && measured.height > 0.0) measured
            else viewport
          case null => viewportBounds
        }
      case _ => viewportBounds
    }

  private def panelBoundsOf(panelRef: DomRef[html.Div]): PanelBounds =
    PanelBounds(
      width = Option(panelRef.value.orNull).map(_.offsetWidth.toDouble).getOrElse(0.0),
      height = Option(panelRef.value.orNull).map(_.offsetHeight.toDouble).getOrElse(0.0)
    )

  private def clampPosition(
      position: Position,
      bounds: PanelBounds,
      placement: PlacementBounds
  ): Position = {
    val maxLeft = (placement.right - bounds.width).max(placement.left)
    val maxTop = (placement.bottom - bounds.height).max(placement.top)
    Position(
      position.left.max(placement.left).min(maxLeft),
      position.top.max(placement.top).min(maxTop)
    )
  }

  private def minimumSizeOf(panelRef: DomRef[html.Div]): MinimumSize =
    Option(panelRef.value.orNull).map { panel =>
      val style = dom.window.getComputedStyle(panel)
      MinimumSize(
        width = style.minWidth.stripSuffix("px").toDoubleOption.getOrElse(0.0),
        height = style.minHeight.stripSuffix("px").toDoubleOption.getOrElse(0.0)
      )
    }.getOrElse(MinimumSize(0.0, 0.0))

  private def clampSize(
      position: Position,
      bounds: PanelBounds,
      minimum: MinimumSize,
      placement: PlacementBounds
  ): PanelBounds = {
    val maxWidth = (placement.right - position.left).max(0.0)
    val maxHeight = (placement.bottom - position.top).max(0.0)
    PanelBounds(
      width = bounds.width.max(minimum.width.min(maxWidth)).min(maxWidth),
      height = bounds.height.max(minimum.height.min(maxHeight)).min(maxHeight)
    )
  }

  private def resizedRect(
      state: ResizeState,
      mouseX: Double,
      mouseY: Double,
      placement: PlacementBounds
  ): (
      Position,
      PanelBounds
  ) = {
    val dx = mouseX - state.mouseX
    val dy = mouseY - state.mouseY
    val right = state.left + state.width
    val bottom = state.top + state.height
    state.corner match {
      case ResizeCorner.TopLeft =>
        val left =
          (state.left + dx).max(placement.left).min(right - state.minWidth)
        val top =
          (state.top + dy).max(placement.top).min(bottom - state.minHeight)
        (Position(left, top), PanelBounds(right - left, bottom - top))
      case ResizeCorner.TopRight =>
        val newRight = (right + dx)
          .max(state.left + state.minWidth)
          .min(placement.right)
        val top =
          (state.top + dy).max(placement.top).min(bottom - state.minHeight)
        (Position(state.left, top), PanelBounds(newRight - state.left, bottom - top))
      case ResizeCorner.BottomLeft =>
        val left =
          (state.left + dx).max(placement.left).min(right - state.minWidth)
        val newBottom = (bottom + dy)
          .max(state.top + state.minHeight)
          .min(placement.bottom)
        (Position(left, state.top), PanelBounds(right - left, newBottom - state.top))
      case ResizeCorner.BottomRight =>
        val newRight = (right + dx)
          .max(state.left + state.minWidth)
          .min(placement.right)
        val newBottom = (bottom + dy)
          .max(state.top + state.minHeight)
          .min(placement.bottom)
        (
          Position(state.left, state.top),
          PanelBounds(newRight - state.left, newBottom - state.top)
        )
    }
  }

  private def centerPosition(
      bounds: PanelBounds,
      placement: PlacementBounds
  ): Position =
    clampPosition(
      Position(
        left = placement.left + (placement.width - bounds.width) / 2.0,
        top = placement.top + (placement.height - bounds.height) / 2.0
      ),
      bounds,
      placement
    )

  case class Props(
      dialogClasses: Seq[(String, Boolean)],
      title: ReactNode,
      onClose: () => Unit,
      onFocus: () => Unit,
      zIndex: Int,
      resizable: Boolean = true,
      lockMeasuredSize: Boolean = true,
      initialWidth: String = Defaults.Width,
      initialHeight: String = Defaults.Height,
      placementBounds: () => PlacementBounds = () => viewportBounds,
      error: Option[String] = None,
      titleView: Option[marubinotto.vdom.VNode] = None
  )(children: ReactNode*) {
    def body: Seq[ReactNode] = children
  }

  def apply(
      dialogClasses: Seq[(String, Boolean)],
      title: ReactNode,
      onClose: () => Unit,
      onFocus: () => Unit,
      zIndex: Int,
      resizable: Boolean = true,
      lockMeasuredSize: Boolean = true,
      initialWidth: String = Defaults.Width,
      initialHeight: String = Defaults.Height,
      error: Option[String] = None,
      titleView: Option[marubinotto.vdom.VNode] = None
  )(children: ReactNode*)(using context: Context): ReactNode =
    component(
      Props(
        dialogClasses,
        title,
        onClose,
        onFocus,
        zIndex,
        resizable,
        lockMeasuredSize,
        initialWidth,
        initialHeight,
        () => activePlacementBounds,
        error,
        titleView
      )(children*)
    )

  private lazy val heading = FunctionalComponent[marubinotto.vdom.VNode] { view =>
    h1(ref := VDomHost.useHost[dom.html.Element](view))()
  }

  private val component = FunctionalComponent[Props] { props =>
    val panelRef = useDomRef[html.Div]()
    val dragRef = useRef(Option.empty[DragState])
    val resizeRef = useRef(Option.empty[ResizeState])
    val (position, setPosition) =
      useState(Option.empty[Position])
    val (size, setSize) =
      useState(Option.empty[PanelBounds])

    val currentPlacementBounds: PlacementBounds =
      props.placementBounds()

    val onMouseMove: js.Function1[dom.MouseEvent, Unit] = useCallback(
      (e: dom.MouseEvent) => {
        resizeRef.current.foreach { resize =>
          val (newPosition, newSize) =
            resizedRect(resize, e.clientX, e.clientY, currentPlacementBounds)
          setPosition.update(_ => Some(newPosition))
          setSize.update(_ => Some(newSize))
        }
        Option.when(resizeRef.current.isEmpty) {
          dragRef.current.foreach { drag =>
            setPosition.update(
              _.map(_ =>
                clampPosition(
                  Position(
                    drag.left + e.clientX - drag.mouseX,
                    drag.top + e.clientY - drag.mouseY
                  ),
                  size.getOrElse(panelBoundsOf(panelRef)),
                  currentPlacementBounds
                )
              )
            )
          }
        }
      },
      Seq(
        size.map(_.width).getOrElse(0.0),
        size.map(_.height).getOrElse(0.0),
        currentPlacementBounds.left,
        currentPlacementBounds.top,
        currentPlacementBounds.width,
        currentPlacementBounds.height
      )
    )

    val onMouseUp: js.Function1[dom.MouseEvent, Unit] = useCallback(
      (_: dom.MouseEvent) => {
        dragRef.current = None
        resizeRef.current = None
      },
      Seq()
    )

    useEffect(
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

    useEffect(
      () => {
        if (position.isEmpty) {
          val bounds = panelBoundsOf(panelRef)
          if (bounds.width > 0.0 && bounds.height > 0.0) {
            setPosition.update(_ => Some(centerPosition(bounds, props.placementBounds())))
            Option.when(props.lockMeasuredSize) {
              setSize.update(_ => Some(bounds))
            }
          }
        }
      },
      Seq(position.isEmpty, props.lockMeasuredSize)
    )

    useEffect(
      () => {
        val clampToViewport: js.Function1[dom.Event, Unit] =
          (_: dom.Event) => {
            val minimum = minimumSizeOf(panelRef)
            val currentSize = size.getOrElse(panelBoundsOf(panelRef))
            if (currentSize.width > 0.0 && currentSize.height > 0.0) {
              val placement = props.placementBounds()
              Option.when(props.lockMeasuredSize) {
                setSize.update(_ => Some(currentSize))
              }
              position.foreach { currentPosition =>
                val clampedPosition =
                  clampPosition(currentPosition, currentSize, placement)
                val clampedSize =
                  if (props.resizable)
                    clampSize(clampedPosition, currentSize, minimum, placement)
                  else currentSize
                setPosition.update(_ =>
                  Some(clampPosition(clampedPosition, clampedSize, placement))
                )
                Option.when(props.lockMeasuredSize) {
                  setSize.update(_ => Some(clampedSize))
                }
              }
            }
          }

        clampToViewport(new dom.Event("resize"))
        dom.window.addEventListener("resize", clampToViewport)

        () => dom.window.removeEventListener("resize", clampToViewport)
      },
      Seq(
        position.map(_.left).getOrElse(0.0),
        position.map(_.top).getOrElse(0.0),
        size.map(_.width).getOrElse(0.0),
        size.map(_.height).getOrElse(0.0),
        currentPlacementBounds.left,
        currentPlacementBounds.top,
        currentPlacementBounds.width,
        currentPlacementBounds.height,
        props.resizable
      )
    )

    val startDragging = useCallback(
      (e: SyntheticMouseEvent[dom.Element]) => {
        if (e.button == 0) {
          position.foreach { current =>
            dragRef.current = Some(
              DragState(
                mouseX = e.clientX,
                mouseY = e.clientY,
                left = current.left,
                top = current.top
              )
            )
          }
          e.preventDefault()
        }
      },
      Seq(position.map(_.left).getOrElse(0.0), position.map(_.top).getOrElse(0.0))
    )

    val startResizing = useCallback(
      (
          corner: ResizeCorner,
          e: SyntheticMouseEvent[dom.Element]
      ) => {
        if (e.button == 0) {
          val bounds = panelBoundsOf(panelRef)
          val minimum = minimumSizeOf(panelRef)
          position.foreach { current =>
            resizeRef.current = Some(
              ResizeState(
                corner = corner,
                mouseX = e.clientX,
                mouseY = e.clientY,
                left = current.left,
                top = current.top,
                width = size.getOrElse(bounds).width,
                height = size.getOrElse(bounds).height,
                minWidth = minimum.width,
                minHeight = minimum.height
              )
            )
          }
          props.onFocus()
          e.stopPropagation()
          e.preventDefault()
        }
      },
      Seq(
        props.onFocus,
        position.map(_.left).getOrElse(0.0),
        position.map(_.top).getOrElse(0.0),
        size.map(_.width).getOrElse(0.0),
        size.map(_.height).getOrElse(0.0)
      )
    )

    val displayPosition = position.getOrElse(Position(0.0, 0.0))
    val displaySize = size.getOrElse(panelBoundsOf(panelRef))
    val visible = position.isDefined

    div(
      className := "modeless-dialog-layer",
      style := js.Dynamic.literal(
        zIndex = props.zIndex
      )
    )(
      div(
        className := optionalClasses(
          ("modeless-dialog", true) +:
            ("size-locked", props.lockMeasuredSize && size.isDefined) +:
            props.dialogClasses
        ),
        ref := panelRef,
        onMouseDown := (_ => props.onFocus()),
        style := js.Dynamic.literal(
          left = s"${displayPosition.left}px",
          top = s"${displayPosition.top}px",
          width =
            if (props.lockMeasuredSize && size.isDefined) s"${displaySize.width}px"
            else props.initialWidth,
          height =
            if (props.lockMeasuredSize && size.isDefined) s"${displaySize.height}px"
            else props.initialHeight,
          visibility = if (visible) "visible" else "hidden"
        )
      )(
        Option.when(props.resizable) {
          Fragment(
            div(
              className := "resize-handle top-left",
              onMouseDown := (e => startResizing(ResizeCorner.TopLeft, e))
            ),
            div(
              className := "resize-handle top-right",
              onMouseDown := (e => startResizing(ResizeCorner.TopRight, e))
            ),
            div(
              className := "resize-handle bottom-left",
              onMouseDown := (e => startResizing(ResizeCorner.BottomLeft, e))
            ),
            div(
              className := "resize-handle bottom-right",
              onMouseDown := (e => startResizing(ResizeCorner.BottomRight, e))
            )
          )
        },
        article()(
          header(
            className := "drag-handle",
            onMouseDown := (startDragging(_))
          )(
            props.titleView.fold[ReactNode](h1()(props.title))(view => heading(view)),
            button(
              `type` := "button",
              className := "close default",
              onMouseDown := (e => e.stopPropagation()),
              onClick := (e => {
                e.stopPropagation()
                props.onClose()
              })
            )
          ),
          props.error.map(e => section(className := "error")(e)),
          div(className := "dialog-body")(props.body*)
        )
      )
    )
  }
}
