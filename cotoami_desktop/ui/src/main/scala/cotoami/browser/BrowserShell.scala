package cotoami.browser

import scala.scalajs.js
import scala.scalajs.js.URIUtils

import org.scalajs.dom
import org.scalajs.dom.html

import marubinotto.react._
import marubinotto.react.Hooks._
import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.optionalClasses
import marubinotto.components.{
  materialSymbol,
  paneToggle,
  CollapseDirection,
  SplitPane
}
import marubinotto.libs.tauri

import cotoami.i18n.Text

object BrowserShell {

  enum Mode {
    case Standalone, Embedded
  }

  final val TimelinePaneName = "BrowserTimeline"
  final val DefaultTimelineWidth = 380
  private[browser] val DefaultTrailWidth = 340

  private val ExplicitSchemePattern = "^[A-Za-z][A-Za-z0-9+.-]*:.*$".r
  private val Ipv4AddressPattern = raw"^\d{1,3}(?:\.\d{1,3}){3}$$".r

  @js.native
  trait BrowserViewStateJson extends js.Object {
    val url: String = js.native
    val title: js.UndefOr[String] = js.native
    val is_loading: Boolean = js.native
    val can_go_back: Boolean = js.native
    val can_go_forward: Boolean = js.native
  }

  @js.native
  trait BrowserStateEventJson extends BrowserViewStateJson {
    val content_label: String = js.native
  }

  @js.native
  trait SelectionRectJson extends js.Object {
    val x: Double = js.native
    val y: Double = js.native
    val width: Double = js.native
    val height: Double = js.native
  }

  @js.native
  trait SelectionStateEventJson extends js.Object {
    val content_label: String = js.native
    val url: String = js.native
    val has_selection: Boolean = js.native
    val rect: js.UndefOr[SelectionRectJson] = js.native
  }

  @js.native
  trait ScrollStateEventJson extends js.Object {
    val content_label: String = js.native
    val url: String = js.native
    val x: Double = js.native
    val y: Double = js.native
  }

  @js.native
  trait SelectionCaptureEventJson extends js.Object {
    val content_label: String = js.native
    val request_id: js.UndefOr[String] = js.native
    val action: js.UndefOr[String] = js.native
    val url: String = js.native
    val title: js.UndefOr[String] = js.native
    val selected_text: String = js.native
    val selected_html: String = js.native
    val has_selection: Boolean = js.native
    val rect: js.UndefOr[SelectionRectJson] = js.native
  }

  case class SelectionCapture(
      url: String,
      title: Option[String],
      selectedText: String,
      selectedHtml: String,
      action: String
  )
  case class InitialScrollPosition(x: Double, y: Double)

  type Props = Inputs[ReactNode]
  val Props = Inputs
  type ViewProps = Inputs[marubinotto.vdom.VNode]

  case class Inputs[+A](
      contentLabel: String,
      initialUrl: Option[String],
      app: cotoami.Model,
      title: Option[String],
      mode: Mode,
      layoutKey: String,
      text: Text,
      timeline: Option[A],
      cotonomaSelect: Option[A],
      trail: (
          String,
          () => Unit,
          BrowserTrail.NavigationRequest => Unit
      ) => A,
      downloads: (() => Unit) => A,
      downloadsVisible: Boolean,
      downloadsBusy: Boolean,
      downloadsOpenRequest: Int,
      navigationRequest: Int,
      nativeDetachRequest: Int,
      nativeAttachRequest: Int,
      nativeSuppressed: Boolean,
      initialScrollPosition: Option[InitialScrollPosition],
      timelineOpened: Boolean,
      timelineWidth: Int,
      onTimelineOpenChange: Boolean => Unit,
      onTimelineWidthChange: Int => Unit,
      onStateChange: (String, Option[String]) => Unit,
      onScrollPositionChange: (String, Double, Double) => Unit,
      canClipSelection: Boolean,
      onClipSelection: SelectionCapture => Unit,
      onPostSelection: SelectionCapture => Unit,
      onOpenAsWindow: Option[() => Unit],
      onClose: Option[() => Unit]
  )

  private def normalizeUrl(input: String): Option[String] = {
    val trimmed = input.trim
    if (trimmed.isEmpty()) None
    else {
      val candidate =
        if (ExplicitSchemePattern.matches(trimmed)) trimmed
        else s"https://${trimmed}"
      try {
        val normalized = new dom.URL(candidate).href
        Option.when(tauri.isSupportedBrowserUrl(normalized))(normalized)
      } catch {
        case _: Throwable => None
      }
    }
  }

  private def duckDuckGoSearchUrl(query: String): String =
    s"https://duckduckgo.com/?q=${URIUtils.encodeURIComponent(query)}"

  private def looksLikeUrlHost(hostname: String): Boolean = {
    val trimmed = hostname.trim
    trimmed.equalsIgnoreCase("localhost") ||
    trimmed.contains(".") ||
    trimmed.contains(":") ||
    Ipv4AddressPattern.matches(trimmed)
  }

  private[browser] def isSecureUrl(url: String): Boolean =
    try {
      new dom.URL(url).protocol == "https:"
    } catch {
      case _: Throwable => false
    }

  private[browser] def resolveAddressBarInput(input: String): Option[String] = {
    val trimmed = input.trim
    if (trimmed.isEmpty()) None
    else if (ExplicitSchemePattern.matches(trimmed))
      normalizeUrl(trimmed)
    else if (trimmed.exists(_.isWhitespace))
      Some(duckDuckGoSearchUrl(trimmed))
    else
      normalizeUrl(trimmed)
        .filter(url =>
          try {
            looksLikeUrlHost(new dom.URL(url).hostname)
          } catch {
            case _: Throwable => false
          }
        )
        .orElse(Some(duckDuckGoSearchUrl(trimmed)))
  }

  private[browser] def optionString(value: js.UndefOr[String]): Option[String] =
    value.toOption.flatMap(Option(_))

  private[browser] def windowTitle(
      url: String,
      pageTitle: Option[String]
  ): String =
    if (url.isBlank())
      "Browser"
    else
      pageTitle
        .map(_.trim)
        .filter(_.nonEmpty)
        .orElse {
          try {
            Option(new dom.URL(url).host).filter(_.nonEmpty)
          } catch {
            case _: Throwable => None
          }
        }
        .getOrElse(url)

  private[browser] def applyStateUrl(url: String): String =
    if (url == "about:blank" || url.endsWith("/browser-blank.html")) ""
    else url

  private[browser] def surface(
      props: Props,
      browserWebviewSlot: ReactNode,
      actualUrl: String,
      trailOpen: Boolean,
      downloadsOpen: Boolean,
      setTrailOpen: Boolean => Unit,
      setDownloadsOpen: Boolean => Unit,
      navigateToTrail: BrowserTrail.NavigationRequest => Unit,
      resizeBrowserViewAfterLayout: () => Unit,
      resizeBrowserView: () => Unit
  ): ReactNode = {
    val browserContent =
      props.timeline.map(timeline =>
        SplitPane(
          vertical = true,
          reverse = true,
          initialPrimarySize = props.timelineWidth,
          resizable = props.timelineOpened,
          className = Some("browser-main"),
          onResizing = Some(_ => resizeBrowserViewAfterLayout()),
          onResizeEnd = Some(() => resizeBrowserView()),
          onPrimarySizeChanged = Some(props.onTimelineWidthChange),
          primary = SplitPane.Primary.Props(
            className = Some(
              optionalClasses(
                Seq(
                  ("browser-timeline", true),
                  ("pane", true),
                  ("folded", !props.timelineOpened)
                )
              )
            ),
            onClick = Option.when(!props.timelineOpened) { () =>
              props.onTimelineOpenChange(true)
            }
          )(
            paneToggle(
              onFoldClick = () => props.onTimelineOpenChange(false),
              onUnfoldClick = () => props.onTimelineOpenChange(true),
              direction = CollapseDirection.ToRight
            ),
            props.cotonomaSelect.map(select =>
              div(className := "browser-timeline-focus")(select)
            ),
            timeline
          ),
          secondary = SplitPane.Secondary.Props(
            className = Some("browser-content")
          )(
            browserWebviewSlot
          )
        ).withKey(s"${props.timelineOpened}-${props.timelineWidth}")
      ).getOrElse(browserWebviewSlot)

    val browserSurfaceContent =
      if (trailOpen || downloadsOpen)
        SplitPane(
          vertical = true,
          initialPrimarySize = DefaultTrailWidth,
          resizable = true,
          className = Some("browser-with-trail"),
          onResizing = Some(_ => resizeBrowserViewAfterLayout()),
          onResizeEnd = Some(() => resizeBrowserView()),
          primary = SplitPane.Primary.Props(
            className = Some("browser-trail-sidebar")
          )(
            if (downloadsOpen)
              props.downloads(() => setDownloadsOpen(false))
            else
              props.trail(actualUrl, () => setTrailOpen(false), navigateToTrail)
          ),
          secondary = SplitPane.Secondary.Props(
            className = Some("browser-trail-secondary")
          )(browserContent)
        ).withKey("trail-open")
      else
        browserContent

    browserSurfaceContent
  }

  def view(props: ViewProps): marubinotto.vdom.VNode = VBrowserShell.view(props)

  def component(props: Props): ComponentElement =
    if (cotoami.subparts.PanelBuild.browser)
      VBrowserShell.component(props).withKey(props.contentLabel)
    else reactShell(props).withKey(props.contentLabel)

  private lazy val reactSlot = FunctionalComponent[(BrowserSession, String)] {
    case (session, text) =>
      val slot = useDomRef[html.Element]()
      useLayoutEffect(() => session.observe(slot.value.get), Seq.empty)
      div(className := "browser-webview-slot", ref := slot)(
        div(className := "browser-webview-placeholder")(text)
      )
  }

  private lazy val reactShell = FunctionalComponent[Props] { props =>
    import VBrowserShell.Msg.*
    val url = props.initialUrl.getOrElse("")
    val (state, publish) =
      useState(VBrowserShell.State(url, url, props.initialUrl.nonEmpty))
    val (session, _) = useState(BrowserSession(props, state, s => publish(s)))
    val toolbarRef = useDomRef[html.Element]()
    useLayoutEffect(
      () => {
        session.mount(toolbarRef.value.get)
        () => session.dispose()
      },
      Seq.empty
    )
    useLayoutEffect(() => session.receive(props))
    import state.*
    def setTrailOpen(open: Boolean): Unit = session.send(Panel(open, false))
    def setDownloadsOpen(open: Boolean): Unit = session.send(Panel(false, open))
    val browserWebviewSlot = reactSlot(
      (
        session,
        if (loading) props.text.BrowserShell_loadingPage
        else props.text.BrowserShell_pageReady
      )
    )
    val displayedUrl = if (editing) draftUrl else actualUrl
    val secure = isSecureUrl(displayedUrl)
    val addressIcon = if (secure) "lock" else "language"

    div(className := "browser-shell")(
      header(className := "browser-toolbar", ref := toolbarRef)(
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
                  setTrailOpen(!trailOpen)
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
                  setDownloadsOpen(!downloadsOpen)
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
              session.send(Submit)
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
              onFocus := (_ => session.send(Focus)),
              onBlur := (_ => {
                session.send(Blur)
              }),
              onChange := (e => session.send(Edit(e.currentTarget.value)))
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
              )
            )
          }
        ),
        error.map(message => div(className := "browser-error")(message))
      ),
      main(className := "browser-surface")(
        surface(
          props,
          browserWebviewSlot,
          actualUrl,
          trailOpen,
          downloadsOpen,
          setTrailOpen,
          setDownloadsOpen,
          session.trail,
          () => session.afterLayout(),
          () => session.resize()
        )
      )
    )
  }
}
