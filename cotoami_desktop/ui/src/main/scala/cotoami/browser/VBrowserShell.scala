package cotoami.browser

import org.scalajs.dom
import marubinotto.optionalClasses
import marubinotto.react.{html as r, FunctionalComponent, VDomHost}
import marubinotto.react.Hooks.*
import marubinotto.vdom.{html as v, VNode}
import BrowserShell.*

private[browser] object VBrowserShell {
  case class State(
      actualUrl: String,
      draftUrl: String,
      loading: Boolean,
      editing: Boolean = false,
      canGoBack: Boolean = false,
      canGoForward: Boolean = false,
      error: Option[String] = None,
      trailOpen: Boolean = false,
      downloadsOpen: Boolean = false
  )

  enum Msg {
    case Focus, Blur, Submit
    case Edit(value: String)
    case Panel(trail: Boolean, downloads: Boolean)
    case Navigate(url: String)
    case Failed(message: String)
    case Snapshot(url: String, busy: Boolean, back: Boolean, forward: Boolean)
  }
  import Msg.*

  def update(s: State, msg: Msg): State = msg match {
    case Focus       => s.copy(editing = true)
    case Blur        => s.copy(editing = false, draftUrl = s.actualUrl)
    case Edit(value) => s.copy(draftUrl = value)
    case Panel(trail, downloads) =>
      s.copy(trailOpen = trail, downloadsOpen = downloads)
    case Navigate(url) =>
      s.copy(actualUrl = url, draftUrl = url, loading = true, error = None)
    case Failed(message) => s.copy(loading = false, error = Some(message))
    case Snapshot(url, busy, back, forward) =>
      s.copy(
        actualUrl = url,
        draftUrl = if (s.editing) s.draftUrl else url,
        loading = busy,
        canGoBack = back,
        canGoForward = forward,
        error = None
      )
    case Submit => s
  }

  // SplitPane reparents the slot by remounting it. Keep its nested root
  // local to that mount, while the native child belongs to the whole visit.
  private lazy val slot = FunctionalComponent[(BrowserSession, String)] {
    case (session, text) =>
      val ref = VDomHost.useHost[dom.html.Div](
        v.div(v.className := "browser-webview-placeholder")(text)
      )
      useLayoutEffect(() => session.observe(ref.value.get), Seq.empty)
      r.div(r.className := "browser-webview-slot", r.ref := ref)()
  }

  lazy val component = FunctionalComponent[Props] { props =>
    val url = props.initialUrl.getOrElse("")
    val (state, publish) = useState(State(url, url, props.initialUrl.nonEmpty))
    val (session, _) = useState(BrowserSession(props, state, s => publish(s)))
    val toolbarRef =
      VDomHost.useHost[dom.html.Element](toolbar(props, state, session))
    useLayoutEffect(
      () => {
        session.mount(toolbarRef.value.get)
        () => session.dispose()
      },
      Seq.empty
    )
    useLayoutEffect(() => session.receive(props))
    r.div(r.className := "browser-shell")(
      r.header(r.className := "browser-toolbar", r.ref := toolbarRef)(),
      r.main(r.className := "browser-surface")(
        BrowserShell.surface(
          props,
          slot(
            (
              session,
              if (state.loading) props.text.BrowserShell_loadingPage
              else props.text.BrowserShell_pageReady
            )
          ),
          state.actualUrl,
          state.trailOpen,
          state.downloadsOpen,
          open => session.send(Panel(open, false)),
          open => session.send(Panel(false, open)),
          session.trail,
          () => session.afterLayout(),
          () => session.resize()
        )
      )
    )
  }

  private val watch = new marubinotto.vdom.Controller.Kind[BrowserSession, Unit]((slot, _, _) =>
    new marubinotto.vdom.Controller.Instance[BrowserSession] {
      private var stop: () => Unit = () => ()
      def mount(session: BrowserSession): Unit = stop = session.observe(slot)
      def update(session: BrowserSession): Unit = ()
      def dispose(): Unit = stop()
    })

  private[browser] def surface(p: ViewProps, state: State, session: BrowserSession): VNode = {
    import marubinotto.components.SplitView
    import SplitView.{Layout, Pane}
    import v.{p as _, *}
    val slot = div(className := "browser-webview-slot", watch.bind(session)(_ => ()))(
      div(className := "browser-webview-placeholder")(
        if (state.loading) p.text.BrowserShell_loadingPage else p.text.BrowserShell_pageReady))
    def layout(width: Int, css: String) = Layout(true, width, css = css,
      onResizing = _ => session.afterLayout(), onResizeEnd = () => session.resize())
    val content = p.timeline.fold(slot) { timeline =>
      def toggle(css: String, label: String, icon: String, open: Boolean) =
        button(className := s"$css default", title := label, onClick := (_ => p.onTimelineOpenChange(open)))(
          span(className := "material-symbols")(icon))
      group(Some(s"${p.timelineOpened}-${p.timelineWidth}"))(
        SplitView(layout(p.timelineWidth, "browser-main").copy(reverse = true,
          resizable = p.timelineOpened, onPrimarySizeChanged = p.onTimelineWidthChange),
          Pane(group()(
            div(className := "pane-toggle")(
              toggle("fold", "Fold", "arrow_right", false), toggle("unfold", "Unfold", "arrow_left", true)),
            p.cotonomaSelect.map(select => div(className := "browser-timeline-focus")(select)),
            timeline), if (p.timelineOpened) "browser-timeline pane" else "browser-timeline pane folded",
            Option.when(!p.timelineOpened)(() => p.onTimelineOpenChange(true))),
          Pane(slot, "browser-content")))
    }
    def close(): Unit = session.send(Panel(false, false))
    if (state.trailOpen || state.downloadsOpen)
      group(Some("trail-open"))(SplitView(layout(DefaultTrailWidth, "browser-with-trail"),
        Pane(if (state.downloadsOpen) p.downloads(close) else p.trail(state.actualUrl, close, session.trail),
          "browser-trail-sidebar"), Pane(content, "browser-trail-secondary")))
    else content
  }

  // State changes can be emitted synchronously while receiving new native
  // requests. Finish the current patch before rendering a later snapshot.
  private val visit = new marubinotto.vdom.Controller.Kind[ViewProps, Unit]((host, _, _) =>
    new marubinotto.vdom.Controller.Instance[ViewProps] {
      private val root = new marubinotto.vdom.Root(host)
      private var props: ViewProps = scala.compiletime.uninitialized
      private var state: State = scala.compiletime.uninitialized
      private var session: BrowserSession = scala.compiletime.uninitialized
      private var busy = false
      private var dirty = false
      private var disposed = false

      private def paint(): Unit = {
        dirty = true
        if (!busy && !disposed) {
          busy = true
          try while (dirty && !disposed) {
            dirty = false
            root.render(v.group()(
              v.header(v.className := "browser-toolbar")(toolbar(props, state, session)),
              v.main(v.className := "browser-surface")(surface(props, state, session))))
          } finally busy = false
        }
      }
      def mount(p: ViewProps): Unit = {
        props = p
        val url = p.initialUrl.getOrElse("")
        state = State(url, url, p.initialUrl.nonEmpty)
        session = BrowserSession(p, state, next => {
          state = next
          paint()
        })
        paint()
        session.mount(host.querySelector(".browser-toolbar"))
      }
      def update(p: ViewProps): Unit = {
        props = p
        busy = true
        try session.receive(p)
        finally busy = false
        paint()
      }
      def dispose(): Unit = {
        disposed = true
        try root.unmount()
        finally if (session != null) session.dispose()
      }
    })

  def view(props: ViewProps): VNode =
    v.div(v.key := props.contentLabel, v.className := "browser-shell", visit.bind(props)(_ => ()))()

  private def toolbar(
      props: Inputs[?],
      state: State,
      session: BrowserSession
  ): VNode = {
    import v.*
    import state.*
    def send(msg: Msg): Unit = session.send(msg)
    def materialSymbol(name: String, css: String = "") =
      span(className := s"material-symbols $css")(name)
    val secure = isSecureUrl(if (editing) draftUrl else actualUrl)
    val addressIcon = if (secure) "lock" else "language"
    group()(
      div(className := "browser-toolbar-main")(
        div(className := "browser-actions")(
          button(
            className := "browser-action",
            `type` := "button",
            title := props.text.Back,
            disabled := !canGoBack,
            onClick := (_ => {
              session.command("browser_go_back")
            })
          )(materialSymbol("arrow_back")),
          button(
            className := "browser-action",
            `type` := "button",
            title := props.text.BrowserShell_forward,
            disabled := !canGoForward,
            onClick := (_ => {
              session.command("browser_go_forward")
            })
          )(materialSymbol("arrow_forward")),
          button(
            className := "browser-action",
            `type` := "button",
            title := props.text.BrowserShell_reload,
            onClick := (_ => {
              session.command("browser_reload")
            })
          )(
            materialSymbol(
              if (loading) "progress_activity" else "refresh",
              if (loading) "loading" else ""
            )
          ),
          div(
            className := "browser-trail-tool"
          )(
            button(
              className := optionalClasses(
                Seq(
                  ("browser-action", true),
                  ("active", trailOpen)
                )
              ),
              `type` := "button",
              title := props.text.BrowserShell_trail,
              onClick := (_ => {
                send(Panel(!trailOpen, false))
              })
            )(materialSymbol("route"))
          ),
          Option.when(props.downloadsVisible) {
            button(
              className := optionalClasses(
                Seq(
                  ("browser-action", true),
                  ("browser-downloads-button", true),
                  ("active", downloadsOpen),
                  ("busy", props.downloadsBusy)
                )
              ),
              `type` := "button",
              title := props.text.BrowserShell_downloads,
              onClick := (_ => {
                send(Panel(false, !downloadsOpen))
              })
            )(
              materialSymbol(
                if (props.downloadsBusy) "progress_activity" else "download",
                if (props.downloadsBusy) "loading" else ""
              )
            )
          }
        ),
        form(
          className := "browser-address-bar",
          onSubmit := (e => {
            e.preventDefault()
            send(Submit)
          })
        )(
          span(className := s"address-status ${
              if (secure) "secure" else "insecure"
            }")(
            materialSymbol(addressIcon)
          ),
          input(
            className := "browser-address-input",
            `type` := "text",
            value := draftUrl,
            placeholder := props.text.BrowserShell_addressPlaceholder,
            spellCheck := false,
            onFocus := (_ => send(Focus)),
            onBlur := (_ => {
              send(Blur)
            }),
            onInput := (e =>
              send(Edit(e.currentTarget.asInstanceOf[dom.html.Input].value))
            )
          ),
          button(
            className := "browser-action go",
            `type` := "submit",
            title := props.text.BrowserShell_go,
            onMouseDown := (e => e.preventDefault())
          )(materialSymbol("arrow_outward"))
        ),
        Option
          .when(props.onOpenAsWindow.nonEmpty || props.onClose.nonEmpty) {
            div(className := "browser-actions browser-window-actions")(
              props.onOpenAsWindow.map(open =>
                button(
                  className := "browser-action open-as-window",
                  `type` := "button",
                  title := props.text.BrowserShell_openInWindow,
                  disabled := actualUrl.isBlank(),
                  onClick := (_ => open())
                )(materialSymbol("open_in_new"))
              ),
              props.onClose.map(close =>
                button(
                  className := "browser-action close-browser",
                  `type` := "button",
                  title := props.text.BrowserShell_close,
                  onClick := (_ => {
                    session.dispose()
                    close()
                  })
                )(materialSymbol("close"))
              )
            )
          },
        Option.when(props.timeline.nonEmpty && !props.timelineOpened) {
          button(
            className := "browser-action cotoami-timeline-toggle",
            `type` := "button",
            title := "Cotoami timeline",
            onClick := (_ => props.onTimelineOpenChange(true))
          )(
            img(
              alt := "",
              src := "/images/logo/logomark.svg"
            )()
          )
        }
      ),
      error.map(message => div(className := "browser-error")(message))
    )
  }
}
