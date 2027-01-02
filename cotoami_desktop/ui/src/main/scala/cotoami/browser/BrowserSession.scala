package cotoami.browser

import scala.concurrent.Future
import scala.scalajs.js
import scala.scalajs.js.Dynamic.{literal => jso}
import scala.scalajs.js.JSConverters.*
import scala.util.{Failure, Success}
import org.scalajs.dom
import org.scalajs.macrotaskexecutor.MacrotaskExecutor.Implicits.*
import marubinotto.libs.tauri
import BrowserShell.*
import VBrowserShell.{update, Msg, State}
import Msg.*

private object BrowserSession {
  // The Rust registry keys children by label, even across React mounts.
  // A new attach must wait for the previous close, including a late attach.
  private var tails = Map.empty[String, Future[Unit]]
  def serialize(label: String)(task: => Future[Unit]): Unit = {
    val next = tails.get(label).fold(task)(_.transformWith(_ => task))
    tails += label -> next
    next.onComplete(_ => if (tails.get(label).contains(next)) tails -= label)
  }
}

private[browser] final class BrowserSession(
    initial: Inputs[?],
    start: State,
    publish: State => Unit
) {
  private val label = initial.contentLabel
  private var props: Inputs[?] = initial
  private var state = start
  private var title = windowTitle(start.actualUrl, initial.title)
  private var disposed = false
  private var subscribed = false
  private var wanted = !initial.nativeSuppressed
  private var generation = 0
  private var attached = false
  private var resizing = false
  private var dirty = false
  private var unlisten = List.empty[js.Function0[Unit]]
  private var restore = Option.empty[(String, Double, Double)]
  private var queuedUrl = Option.empty[String]
  private var inset = 0.0
  private var slot = Option.empty[dom.Element]
  private var frame = Option.empty[Int]
  private var restoreFrame = Option.empty[Int]
  private var settle = Option.empty[Int]
  private val observer = new dom.ResizeObserver((_, _) => afterLayout())

  private def theme = props.app.uiState.map(_.theme).getOrElse("dark")
  private def live(id: Int) = !disposed && wanted && generation == id
  private def invoke[A](name: String, args: js.Object = jso()) =
    tauri.core.invoke[A](
      name,
      js.Object.assign(jso(contentLabel = label), args)
    ).toFuture

  def send(msg: Msg): Unit = if (!disposed) msg match {
    case Submit =>
      resolveAddressBarInput(state.draftUrl) match {
        case Some(url) => navigate(url)
        case None      => send(Failed(props.text.BrowserShell_invalidUrl))
      }
    case _ =>
      val next = update(state, msg)
      if (next != state) {
        val blank = next.actualUrl.isBlank && !state.actualUrl.isBlank
        state = next
        publish(next)
        if (blank) blankTheme()
      }
  }

  private def fail(context: String, e: Throwable): Unit =
    send(
      Failed(
        Option(e.getMessage).filter(_.trim.nonEmpty)
          .fold(context)(message => s"$context: $message")
      )
    )

  private def blankTheme(): Unit =
    if (attached && state.actualUrl.isBlank)
      invoke[Unit]("browser_set_blank_theme", jso(theme = theme))

  private def overlay(rect: Option[SelectionRectJson] = None): Unit = if (
    attached
  ) {
    val id = generation
    invoke[Unit](
      "browser_set_selection_clip_overlay",
      jso(
        visible = rect.isDefined,
        clipLabel = props.text.BrowserShell_clipSelection,
        postLabel = props.text.Post,
        rect = rect.orUndefined
      )
    ).failed.foreach(e =>
      if (live(id)) fail("Couldn't update the browser clip button", e)
    )
  }

  private def snapshot(s: BrowserViewStateJson): Unit = {
    val url = applyStateUrl(s.url)
    val pageTitle = optionString(s.title)
    send(Snapshot(url, s.is_loading, s.can_go_back, s.can_go_forward))
    val next = windowTitle(url, pageTitle)
    if (props.mode == Mode.Standalone && next != title) {
      title = next
      tauri.window.getCurrentWindow().setTitle(next)
    }
    props.onStateChange(url, pageTitle)
    restore.foreach { case (target, x, y) =>
      if (!s.is_loading && target == url) {
        restore = None
        val id = generation
        cancelRestore()
        restoreFrame = Some(dom.window.requestAnimationFrame(_ => {
          restoreFrame = Some(dom.window.requestAnimationFrame(_ => {
            restoreFrame = None
            if (live(id) && state.actualUrl == target)
              invoke[Unit](
                "browser_restore_scroll",
                jso(x = x, y = y)
              ).failed.foreach(e =>
                if (live(id))
                  fail("Couldn't restore the browser scroll position", e)
              )
          }))
        }))
      }
    }
  }

  def command(name: String, args: js.Object = jso()): Unit = if (attached) {
    val id = generation
    invoke[BrowserViewStateJson](name, args).onComplete {
      case _ if !live(id) => ()
      case Success(s)     => snapshot(s)
      case Failure(e)     => fail("Browser command failed", e)
    }
  }

  def trail(request: BrowserTrail.NavigationRequest): Unit = {
    navigate(request.url)
    restore = Some((request.url, request.scrollX, request.scrollY))
  }

  private def cancelRestore(): Unit = {
    restoreFrame.foreach(dom.window.cancelAnimationFrame)
    restoreFrame = None
    restore = None
  }

  private def navigate(url: String): Unit = {
    cancelRestore()
    overlay()
    send(Navigate(url))
    if (attached) command("browser_navigate", jso(url = url))
    else queuedUrl = Some(url)
  }

  private def refresh(id: Int)(done: => Unit): Unit = {
    val w = tauri.webviewWindow.getCurrentWebviewWindow()
    w.scaleFactor().toFuture.flatMap(scale =>
      w.innerSize().toFuture.map(_.toLogical(scale).height)
    ).onComplete { result =>
      if (live(id)) {
        result.foreach(h => inset = (h - dom.window.innerHeight).max(0))
        done
      }
    }
  }

  private def bounds = {
    val b = slot.get.getBoundingClientRect()
    jso(x = b.left, y = b.top + inset, width = b.width, height = b.height)
  }

  def observe(node: dom.Element): () => Unit = {
    slot = Some(node)
    observer.observe(node)
    () => {
      observer.unobserve(node)
      if (slot.contains(node)) slot = None
    }
  }

  def afterLayout(): Unit = if (!disposed && frame.isEmpty)
    frame = Some(dom.window.requestAnimationFrame(_ => {
      frame = Some(dom.window.requestAnimationFrame(_ => {
        frame = None
        resize()
      }))
    }))

  def resize(): Unit = if (attached && slot.isDefined) {
    if (resizing) dirty = true
    else {
      resizing = true
      val id = generation
      invoke[BrowserViewStateJson]("browser_resize", bounds).onComplete {
        result =>
          if (live(id)) {
            resizing = false
            result.fold(
              e => fail("Couldn't resize the browser view", e),
              snapshot
            )
            if (dirty) {
              dirty = false
              resize()
            }
          }
      }
    }
  }

  private def close(): Future[Unit] =
    // Rust treats an absent child as closed. Retry inside the label queue
    // so a transient failure cannot leave a child over the next mount.
    invoke[Unit]("browser_close").recoverWith { case _ =>
      invoke[Unit]("browser_close")
    }.recover { case e =>
      if (!disposed) fail("Couldn't close the browser view", e)
    }

  private def detach(): Unit = {
    generation += 1
    wanted = false
    cancelRestore()
    settle.foreach(dom.window.clearTimeout)
    settle = None
    resizing = false
    dirty = false
    if (attached) {
      attached = false
      BrowserSession.serialize(label)(close())
    }
  }

  private def attach(): Unit = {
    val id = generation
    refresh(id) {
      BrowserSession.serialize(label) {
        if (!live(id) || slot.isEmpty) Future.unit
        else {
          val initialUrl = props.initialUrl
          invoke[BrowserViewStateJson](
            "browser_attach",
            js.Object.assign(
              bounds,
              jso(initialUrl = initialUrl.orUndefined, theme = theme)
            )
          ).transformWith {
            case Success(_) if !live(id) => close()
            case Success(s)              =>
              attached = true
              if (initialUrl.contains(applyStateUrl(s.url)))
                props.initialScrollPosition.foreach(pos =>
                  restore = Some((s.url, pos.x, pos.y))
                )
              snapshot(s)
              blankTheme()
              queuedUrl.foreach(navigate)
              queuedUrl = None
              resize()
              Future.unit
            case Failure(e) =>
              if (live(id)) {
                wanted = false
                fail("Couldn't open the browser view", e)
              }
              Future.unit
          }
        }
      }
    }
  }

  private def listen[A](name: String)(handle: A => Unit): Unit =
    tauri.event.listen[A](
      name,
      event => if (!disposed && attached) Option(event.payload).foreach(handle)
    ).toFuture.onComplete {
      case Success(stop) if disposed => stop()
      case Success(stop)             =>
        unlisten ::= stop
        if (name == "browser-state") {
          subscribed = true
          if (wanted) attach()
        }
      case Failure(e) => if (!disposed) fail(s"Couldn't subscribe to $name", e)
    }

  private val onResize: js.Function1[dom.Event, Unit] = _ => {
    overlay()
    afterLayout()
    settle.foreach(dom.window.clearTimeout)
    settle = Some(
      dom.window.setTimeout(() => refresh(generation)(resize()), 50)
    )
  }
  private val unload: js.Function1[dom.Event, Unit] = _ => dispose()

  def mount(toolbar: dom.Element): Unit = {
    observer.observe(toolbar)
    dom.window.addEventListener("resize", onResize)
    dom.window.addEventListener("beforeunload", unload)
    dom.window.addEventListener("pagehide", unload)
    listen[BrowserStateEventJson]("browser-state") { s =>
      if (s.content_label == label) {
        overlay()
        snapshot(s)
      }
    }
    listen[ScrollStateEventJson]("browser-scroll-state") { s =>
      if (s.content_label == label && s.url == state.actualUrl)
        props.onScrollPositionChange(s.url, s.x, s.y)
    }
    listen[SelectionStateEventJson]("browser-selection-state") { s =>
      if (s.content_label == label)
        overlay(
          s.rect.toOption.filter(_ =>
            props.canClipSelection &&
              s.has_selection && s.url == state.actualUrl
          )
        )
    }
    listen[SelectionCaptureEventJson]("browser-selection-capture") { s =>
      if (s.content_label == label) {
        overlay()
        if (
          props.canClipSelection && s.has_selection && s.url == state.actualUrl &&
          s.selected_text.trim.nonEmpty
        ) {
          val capture = SelectionCapture(
            s.url,
            optionString(s.title),
            s.selected_text,
            s.selected_html,
            s.action.toOption.getOrElse("clip")
          )
          if (capture.action == "post") props.onPostSelection(capture)
          else props.onClipSelection(capture)
        }
      }
    }
    requests(None)
  }

  private def requests(old: Option[Inputs[?]]): Unit = {
    if (!props.downloadsVisible && state.downloadsOpen)
      send(Panel(false, false))
    if (
      props.downloadsVisible && props.downloadsOpenRequest > 0 &&
      old.forall(p =>
        !p.downloadsVisible || p.downloadsOpenRequest != props.downloadsOpenRequest
      )
    )
      send(Panel(false, true))
    if (
      props.navigationRequest > 0 && old.forall(
        _.navigationRequest != props.navigationRequest
      )
    )
      props.initialUrl.filter(tauri.isSupportedBrowserUrl).foreach(navigate)
  }

  def receive(next: Inputs[?]): Unit = if (!disposed) {
    val old = props
    val previousTheme = theme
    props = next
    if (
      next.nativeDetachRequest != old.nativeDetachRequest ||
      (next.nativeSuppressed && !old.nativeSuppressed)
    ) detach()
    if (
      !next.nativeSuppressed && !wanted &&
      (old.nativeSuppressed || next.nativeAttachRequest != old.nativeAttachRequest)
    ) {
      wanted = true
      if (subscribed) attach()
    }
    if (previousTheme != theme) blankTheme()
    if (old.layoutKey != next.layoutKey) afterLayout()
    requests(Some(old))
  }

  def dispose(): Unit = if (!disposed) {
    disposed = true
    detach()
    observer.disconnect()
    frame.foreach(dom.window.cancelAnimationFrame)
    dom.window.removeEventListener("resize", onResize)
    dom.window.removeEventListener("beforeunload", unload)
    dom.window.removeEventListener("pagehide", unload)
    unlisten.foreach(_())
    unlisten = Nil
  }
}
