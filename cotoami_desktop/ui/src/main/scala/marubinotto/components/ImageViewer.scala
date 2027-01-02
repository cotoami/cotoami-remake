package marubinotto.components

import org.scalajs.dom
import scala.scalajs.js.Dynamic.{literal => jso}
import marubinotto.react._
import marubinotto.react.Hooks._
import marubinotto.react.html._

object ImageViewer {
  case class Labels(
      fit: String = "Fit",
      fitHint: String = "Fit the entire image to the window",
      actualSize: String = "Actual size",
      actualSizeHint: String = "Show the image at its original size",
      zoomOut: String = "Zoom out",
      zoomIn: String = "Zoom in",
      close: String = "Close"
  )
  lazy val labels = React.createContext(Labels())

  // None tracks the viewport. A fixed scale is relative to the original image.
  private[components] case class View(
      x: Double = 0,
      y: Double = 0,
      scale: Option[Double] = None
  ) {
    def zoom(factor: Double, fit: Double): View = {
      val current = scale.getOrElse(fit)
      val min = math.min(1, fit) * 0.25
      val max = math.max(1, fit) * 16
      val next = math.min(max, math.max(min, current * factor))
      View(x * next / current, y * next / current, Some(next))
    }
  }

  private def useFitScale(
      viewport: DomRef[dom.html.Div],
      image: DomRef[dom.html.Image]
  ): Double = {
    val (fit, setFit) = useState(0.0)
    useEffect(
      () => {
        val observer = new dom.ResizeObserver((_, _) => {
          for {
            area <- viewport.value
            img <- image.value
            if img.naturalWidth > 0 && img.naturalHeight > 0
          } setFit(
            math.min(
              area.clientWidth.toDouble / img.naturalWidth,
              area.clientHeight.toDouble / img.naturalHeight
            )
          )
        })
        viewport.value.foreach(observer.observe(_))
        image.value.foreach(observer.observe(_))
        () => observer.disconnect()
      },
      Seq.empty
    )
    fit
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

  private lazy val preview = FunctionalComponent[Preview] { props =>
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

  private lazy val component = FunctionalComponent[Props] { props =>
    val text = useContext(labels)
    val drag = useRef(Option.empty[(Double, Double)])
    val (view, set) = useState(View())
    val viewport = useDomRef[dom.html.Div]()
    val image = useDomRef[dom.html.Image]()
    val fit = useFitScale(viewport, image)
    val scale = view.scale.getOrElse(fit)
    def zoom(factor: Double): Unit =
      if (fit > 0) set.update(_.zoom(factor, fit))

    def mode(label: String, hint: String, target: Option[Double]): ReactNode =
      button(
        `type` := "button",
        title := hint,
        (aria - "pressed") := (view.scale == target).toString,
        onClick := (_ => set(View(scale = target)))
      )(label)

    def startDrag(e: SyntheticPointerEvent[dom.html.Div]): Unit = {
      e.currentTarget.setPointerCapture(e.pointerId)
      drag.current = Some((e.clientX - view.x, e.clientY - view.y))
    }
    def move(e: SyntheticPointerEvent[dom.html.Div]): Unit =
      drag.current.foreach { (x, y) =>
        set(view.copy(x = e.clientX - x, y = e.clientY - y))
      }

    val transform = s"translate(${view.x}px,${view.y}px) scale($scale)"
    dialog(
      ref.cleanup(showDialog),
      className := "image-viewer",
      onCancel := props.close,
      // Tauri handles drag-region mousedown events at the document level.
      onMouseDown := (e =>
        e.target match {
          case el: dom.Element if el.hasAttribute("data-tauri-drag-region") =>
            ()
          case _ => e.stopPropagation()
        }
      ),
      onPointerDown := (_.stopPropagation()),
      onClick := (_.stopPropagation()),
      onDoubleClick := (_.stopPropagation()),
      onKeyDown := (_.stopPropagation()),
      (aria - "label") := props.alt
    )(
      div(
        className := "image-tools",
        data - "tauri-drag-region" := "true"
      )(
        mode(text.fit, text.fitHint, None),
        mode(text.actualSize, text.actualSizeHint, Some(1.0)),
        control("−", text.zoomOut) { zoom(0.8) },
        span(className := "zoom-level")(
          if (scale <= 0) "…"
          else if (scale < 0.01) "<1%"
          else s"${math.round(scale * 100)}%"
        ),
        control("+", text.zoomIn) { zoom(1.25) },
        control("×", text.close) { props.close() }
      ),
      div(
        ref := viewport,
        className := "image-pan",
        onWheel := (e => zoom(if (e.deltaY < 0) 1.1 else 1 / 1.1)),
        onPointerDown := startDrag,
        onPointerMove := move,
        onLostPointerCapture := (() => drag.current = None)
      )(
        img(
          ref := image,
          src := props.url,
          alt := props.alt,
          draggable := false,
          style := jso(transform = transform)
        )()
      )
    )
  }
}
