package marubinotto.components

import scala.scalajs.js
import org.scalajs.dom
import org.scalajs.dom.html.Div

import marubinotto.vdom.{Controller, VNode, html as v}
import marubinotto.react._
import marubinotto.react.html.*
import marubinotto.react.Hooks._

object ScrollArea {
  case class Props(
      className: Option[String] = None,
      scrollableElementId: Option[String] = None,
      scrollableClassName: Option[String] = None,
      scrollToRightWhen: Option[String] = None,
      scrollToTopWhen: Option[String] = None,
      autoHide: Boolean = true,
      bottomThreshold: Option[Int] = None,
      onScrollToBottom: Option[() => Unit] = None,
      onScrollTopChange: Option[Double => Unit] = None,

      // Notify when being unmounted with the scroll position (scrollTop).
      onUnmounted: Option[Double => Unit] = None,

      // scrollTop will be set to the given value during init and when the value has changed
      setScrollTop: Option[Double] = None,
      contentRef: Option[DomRef[Div]] = None
  )(children: ReactNode*) {
    // Keep children separate so optional props retain their default arguments.
    def getChildren: Seq[ReactNode] = children
  }

  def apply(
      className: Option[String] = None,
      scrollableElementId: Option[String] = None,
      scrollableClassName: Option[String] = None,
      scrollToRightWhen: Option[String] = None,
      scrollToTopWhen: Option[String] = None,
      autoHide: Boolean = true,
      bottomThreshold: Option[Int] = None,
      onScrollToBottom: Option[() => Unit] = None,
      onScrollTopChange: Option[Double => Unit] = None,
      onUnmounted: Option[Double => Unit] = None,
      setScrollTop: Option[Double] = None
  )(children: ReactNode*) =
    component(
      Props(
        className,
        scrollableElementId,
        scrollableClassName,
        scrollToRightWhen,
        scrollToTopWhen,
        autoHide,
        bottomThreshold,
        onScrollToBottom,
        onScrollTopChange,
        onUnmounted,
        setScrollTop
      )(children*)
    )

  val DefaultClassName = "scroll-area"
  val DefaultBottomThreshold = 1
  val DefaultScrollToRightMaxFrames = 30

  lazy val component = FunctionalComponent[Props] { props =>
    val scrollableNodeRef = useDomRef[Div]()
    val bottomThreshold =
      props.bottomThreshold.getOrElse(DefaultBottomThreshold)

    val onScroll: js.Function1[dom.Event, Unit] = useCallback(
      (e: dom.Event) => {
        // cf. https://developer.mozilla.org/en-US/docs/Web/API/Element/scrollHeight
        val target = e.target.asInstanceOf[dom.Element]
        val scrollHeight = target.scrollHeight
        val scrollTop = target.scrollTop.toFloat.round
        val clientHeight = target.clientHeight
        props.onScrollTopChange.map(_(scrollTop))
        val isBottomReached =
          (scrollHeight - clientHeight - scrollTop).abs <= bottomThreshold
        if (isBottomReached) {
          props.onScrollToBottom.map(_())
        }
      },
      Seq(props.onScrollToBottom, props.onScrollTopChange, bottomThreshold)
    )

    // Restore the connected viewport before paint.
    useLayoutEffect(
      () => {
        props.setScrollTop.foreach { scrollTop =>
          scrollableNodeRef.value.orNull.scrollTop = scrollTop
          props.onScrollTopChange.map(_(scrollTop))
        }
      },
      Seq(props.setScrollTop.getOrElse(-1))
    )

    // Remounting with a saved offset must not replay a previous jump.
    val previousJump = useRef(
      if (props.setScrollTop.isDefined) props.scrollToTopWhen else None
    )
    useEffect(
      () => {
        val changed = previousJump.current != props.scrollToTopWhen
        previousJump.current = props.scrollToTopWhen
        props.scrollToTopWhen.filter(_ => changed).foreach { _ =>
          val scrollable = scrollableNodeRef.value.orNull
          scrollable
            .asInstanceOf[js.Dynamic]
            .scrollTo(
              js.Dynamic.literal(top = 0, behavior = "smooth")
            )
          props.onScrollTopChange.map(_(0))
        }
      },
      Seq(props.scrollToTopWhen.getOrElse(""))
    )

    // scroll to right end after the content width has settled.
    useEffect(
      () => {
        props.scrollToRightWhen.fold[() => Unit](() => ())(_ =>
          revealRight(scrollableNodeRef.value.orNull))
      },
      Seq(props.scrollToRightWhen.getOrElse(""))
    )

    // Register onScroll
    useEffect(
      () => {
        val scrollable = scrollableNodeRef.value.orNull
        scrollable.addEventListener("scroll", onScroll)
        () => {
          scrollable.removeEventListener("scroll", onScroll)
        }
      },
      Seq(onScroll)
    )

    // Passive cleanup runs after removal, when WebKit reports scrollTop = 0.
    useLayoutEffect(
      () => {
        // A completed layout cleanup can remain reachable in WebKit.
        // Snapshot the offset while connected, then drop the viewport.
        val save = props.onUnmounted
        var viewport = scrollableNodeRef.value
        () => {
          try save.foreach(callback => viewport.foreach(el => callback(el.scrollTop)))
          finally viewport = None
        }
      },
      Seq.empty
    )

    val area = useDomRef[Div]()
    val ownContent = useDomRef[Div]()
    val content = props.contentRef.getOrElse(ownContent)
    val vertical = useDomRef[Div]()
    val horizontal = useDomRef[Div]()
    val drag = useRef(Option.empty[Drag])

    useLayoutEffect(
      () => {
        val root = area.value.get
        val viewport = scrollableNodeRef.value.get
        val inner = content.value.get
        observe(root, viewport, inner, vertical.value.get, horizontal.value.get,
          props.autoHide, () => {
            val active = drag.current
            drag.current = None
            active
          })
      },
      Seq(props.autoHide, content)
    )

    def finish(e: SyntheticPointerEvent[Div]): Unit =
      drag.current.filter(_.id == e.pointerId).foreach { _ =>
        drag.current = None
        area.value.get.classList.remove("scroll-dragging")
      }

    def track(node: DomRef[Div], isVertical: Boolean) = {
      val axis = if (isVertical) "vertical" else "horizontal"
      def coordinate(e: SyntheticPointerEvent[Div]) =
        if (isVertical) e.clientY else e.clientX

      div(
        ref := node,
        className := s"scroll-track $axis",
        aria - "hidden" := "true",
        onPointerDown := (e =>
          if (e.button == 0 && drag.current.isEmpty) {
            e.preventDefault()
            val bar = new Bar(
              e.currentTarget,
              scrollableNodeRef.value.get,
              isVertical
            )
            val point = coordinate(e)
            if (e.target == bar.thumb) {
              e.currentTarget.setPointerCapture(e.pointerId)
              area.value.get.classList.add("scroll-dragging")
              drag.current = Some(Drag(e.pointerId, bar, point - bar.thumbStart))
            } else bar.seek(point - bar.geometry.thumbSize / 2)
          }
        ),
        onPointerMove := (e =>
          drag.current.filter(_.id == e.pointerId).foreach { d =>
            d.bar.seek(coordinate(e) - d.offset)
          }
        ),
        onPointerUp := finish,
        onPointerCancel := finish,
        onLostPointerCapture := finish
      )(div(className := "scroll-thumb")())
    }

    val mode = if (props.autoHide) " auto-hide" else ""
    div(
      ref := area,
      className := s"$DefaultClassName$mode ${props.className.getOrElse("")}".trim
    )(
      div(
        ref := scrollableNodeRef,
        id := props.scrollableElementId,
        className := s"scroll-viewport ${props.scrollableClassName.getOrElse("")}".trim,
        tabIndex := 0
      )(div(ref := content, className := "scroll-content")(props.getChildren*)),
      track(vertical, true),
      track(horizontal, false)
    )
  }

  private def observe(root: Div, viewport: Div, inner: Div, vertical: Div,
      horizontal: Div, autoHide: Boolean, takeDrag: () => Option[Drag]): () => Unit = {
    val bars = Seq(
      new Bar(vertical, viewport, true),
      new Bar(horizontal, viewport, false)
    )
    def refresh(): Unit = bars.foreach(_.refresh())
    var timer = 0
    // Entry and scrolling share a timer so a pending hide cannot
    // interrupt a scroll that started just after the mouse entered.
    def reveal(): Unit =
      if (autoHide) {
        root.classList.add("scroll-active")
        dom.window.clearTimeout(timer)
        timer = dom.window.setTimeout(
          () => root.classList.remove("scroll-active"),
          175
        )
      }
    val enter: js.Function1[dom.Event, Unit] = _ => reveal()
    val update: js.Function1[dom.Event, Unit] = _ => {
      bars.foreach(_.position())
      reveal()
    }
    val resize = new dom.ResizeObserver((_, _) => refresh())
    resize.observe(viewport)
    resize.observe(inner)
    // Flex columns can change scrollWidth without resizing their wrapper.
    val changes = new dom.MutationObserver((_, _) => refresh())
    changes.observe(inner, new dom.MutationObserverInit {
      childList = true
      subtree = true
    })
    refresh()
    root.addEventListener("mouseenter", enter)
    viewport.addEventListener("scroll", update)
    () => {
      takeDrag().foreach { d =>
        root.classList.remove("scroll-dragging")
        if (d.bar.track.hasPointerCapture(d.id))
          d.bar.track.releasePointerCapture(d.id)
      }
      resize.disconnect()
      changes.disconnect()
      root.removeEventListener("mouseenter", enter)
      viewport.removeEventListener("scroll", update)
      dom.window.clearTimeout(timer)
      root.classList.remove("scroll-active")
    }
  }

  private val port = Controller.Part.div()
  private val body = Controller.Part.div()
  private val yTrack = Controller.Part.div()
  private val xTrack = Controller.Part.div()
  private def revealRight(scrollable: Div): () => Unit = {
    var frame = 0
    var frameCount = 0
    var stableFrames = 0
    var lastTarget = -1.0

    def targetLeft: Double =
      (scrollable.scrollWidth - scrollable.clientWidth).max(0).toDouble

    def loop(): Unit =
      frame = dom.window.requestAnimationFrame { _ =>
        val nextTarget = targetLeft
        val targetChanged = (nextTarget - lastTarget).abs > 1
        if (targetChanged) {
          stableFrames = 0
          scrollable
            .asInstanceOf[js.Dynamic]
            .scrollTo(
              js.Dynamic.literal(left = nextTarget, behavior = "smooth")
            )
        } else {
          stableFrames = stableFrames + 1
        }

        lastTarget = nextTarget
        frameCount = frameCount + 1
        if (stableFrames < 2 && frameCount < DefaultScrollToRightMaxFrames)
          loop()
      }

    loop()
    () => dom.window.cancelAnimationFrame(frame)
  }

  case class Position(saved: Option[Double], jump: Option[Int],
      changed: Double => Unit, leaving: Double => Unit)

  private case class Settings(follow: Boolean, position: Option[Position], right: Option[String])
  private val behavior = new Controller.Kind[Settings, Unit]((host, parts, _) =>
    new Controller.Instance[Settings] {
      private var previous = Option.empty[Position]
      private var right = Option.empty[String]
      private var cancelReveal: () => Unit = () => ()
      private var drag = Option.empty[Drag]
      private var cleanup: () => Unit = () => ()
      private var listeners = List.empty[() => Unit]

      private def track(node: Div, viewport: Div, vertical: Boolean): Unit = {
        def listen(name: String)(handle: dom.PointerEvent => Unit): Unit = {
          val listener: js.Function1[dom.PointerEvent, Unit] = e => handle(e)
          node.addEventListener(name, listener)
          listeners ::= (() => node.removeEventListener(name, listener))
        }
        def coordinate(e: dom.PointerEvent) = if (vertical) e.clientY else e.clientX
        listen("pointerdown") { e =>
          if (e.button == 0 && drag.isEmpty) {
            e.preventDefault()
            val bar = new Bar(node, viewport, vertical)
            if (e.target == bar.thumb) {
              node.setPointerCapture(e.pointerId)
              host.classList.add("scroll-dragging")
              drag = Some(Drag(e.pointerId, bar, coordinate(e) - bar.thumbStart))
            } else bar.seek(coordinate(e) - bar.geometry.thumbSize / 2)
          }
        }
        listen("pointermove") { e =>
          drag.filter(_.id == e.pointerId).foreach(d => d.bar.seek(coordinate(e) - d.offset))
        }
        Seq("pointerup", "pointercancel", "lostpointercapture").foreach { event =>
          listen(event) { e =>
            if (drag.exists(_.id == e.pointerId)) {
              drag = None
              host.classList.remove("scroll-dragging")
            }
          }
        }
      }

      def mount(settings: Settings): Unit = {
        val viewport = parts(port).get
        val vertical = parts(yTrack).get
        val horizontal = parts(xTrack).get
        cleanup = observe(host.asInstanceOf[Div], viewport, parts(body).get,
          vertical, horizontal, true, () => drag)
        track(vertical, viewport, true)
        track(horizontal, viewport, false)
        update(settings)
      }
      def update(settings: Settings): Unit = {
        settings.position.foreach { position =>
          val viewport = parts(port).get
          if (previous.flatMap(_.saved) != position.saved) position.saved.foreach { y =>
            viewport.scrollTop = y
            position.changed(y)
          }
          val oldJump = previous.fold(if (position.saved.isDefined) position.jump else None)(_.jump)
          if (position.jump.nonEmpty && oldJump != position.jump) {
            viewport.asInstanceOf[js.Dynamic].scrollTo(js.Dynamic.literal(top = 0, behavior = "smooth"))
            position.changed(0)
          }
        }
        if (right != settings.right) {
          cancelReveal()
          right = settings.right
          cancelReveal = right.fold[() => Unit](() => ())(_ => revealRight(parts(port).get))
        }
        previous = settings.position
        if (settings.follow) Option(parts(body).get.lastElementChild).foreach(_.scrollIntoView(false))

      }

      def dispose(): Unit = {
        cancelReveal()
        val offset = parts(port).map(_.scrollTop)
        listeners.foreach(_())
        listeners = Nil
        try cleanup()
        finally {
          drag = None
          previous.foreach(p => offset.foreach(p.leaving))
          previous = None
        }
      }
    })

  def view(children: VNode, fetch: Option[() => Unit] = None, follow: Boolean = false,
      className: String = "", position: Option[Position] = None,
      viewportClass: String = "", viewportId: Option[String] = None,
      right: Option[String] = None): VNode = {
    def track(vertical: Boolean) = {
      val axis = if (vertical) "vertical" else "horizontal"
      v.div((if (vertical) yTrack else xTrack).bind,
        v.className := s"scroll-track $axis", v.attr("aria-hidden") := "true"
      )(v.div(v.className := "scroll-thumb")())
    }
    v.div(v.className := s"scroll-area auto-hide $className".trim, behavior.bind(Settings(follow, position, right))(_ => ()))(
      v.div(port.bind, v.id.optional(viewportId), v.className := s"scroll-viewport $viewportClass".trim, v.tabIndex := 0,
        v.onScroll := (e => {
          val node = e.currentTarget.asInstanceOf[Div]
          position.foreach(_.changed(node.scrollTop.toFloat.round.toDouble))
          if ((node.scrollHeight - node.clientHeight - node.scrollTop.toFloat.round).abs <= DefaultBottomThreshold)
            fetch.foreach(_())
        }))(v.div(body.bind, v.className := "scroll-content")(children)),
      track(true), track(false))
  }

  private case class Drag(id: Double, bar: Bar, offset: Double)

  private class Bar(val track: Div, viewport: Div, vertical: Boolean) {
    val thumb = track.firstElementChild.asInstanceOf[Div]
    private def length(node: Div): Double =
      if (vertical) node.clientHeight else node.clientWidth
    private def start(node: Div): Double = {
      val rect = node.getBoundingClientRect()
      if (vertical) rect.top else rect.left
    }
    private def extent: Double =
      if (vertical) viewport.scrollHeight else viewport.scrollWidth
    def geometry = Geometry(length(viewport), extent, length(track))
    def thumbStart = start(thumb)

    def refresh(): Unit = {
      val style = dom.window.getComputedStyle(viewport)
      val overflow = if (vertical) style.overflowY else style.overflowX
      if (extent <= length(viewport) || overflow == "hidden")
        track.style.display = "none"
      else {
        track.style.display = ""
        val size = s"${geometry.thumbSize}px"
        if (vertical) thumb.style.height = size
        else thumb.style.width = size
        position()
      }
    }

    def position(): Unit =
      if (track.style.display != "none") {
        val offset = if (vertical) viewport.scrollTop else viewport.scrollLeft
        val axis = if (vertical) "Y" else "X"
        thumb.style.transform = s"translate$axis(${geometry.thumbOffset(offset)}px)"
      }

    def seek(point: Double): Unit = {
      val offset = geometry.scrollOffset(point - start(track))
      if (vertical) viewport.scrollTop = offset
      else viewport.scrollLeft = offset
    }
  }

  private[components] case class Geometry(
      viewport: Double,
      content: Double,
      track: Double
  ) {
    // Leave room for dragging even in a viewport shorter than the minimum thumb.
    private val minimum = 24.0.min(track / 2)
    val thumbSize =
      if (content <= viewport) track
      else (track * viewport / content).max(minimum)
    private val travel = track - thumbSize
    private val range = content - viewport

    private def fraction(value: Double, total: Double): Double =
      if (total <= 0) 0 else (value / total).max(0).min(1)

    def thumbOffset(scroll: Double): Double = travel * fraction(scroll, range)
    def scrollOffset(point: Double): Double = range * fraction(point, travel)
  }
}
