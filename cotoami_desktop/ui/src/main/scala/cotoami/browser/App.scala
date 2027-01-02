package cotoami.browser

import scala.scalajs.js
import scala.scalajs.js.JSConverters._
import scala.util.chaining._

import marubinotto.components.ImageViewer
import marubinotto.fui.toCmd
import cats.effect.IO

import org.scalajs.dom
import org.scalajs.dom.URL

import marubinotto.react.ReactNode
import marubinotto.vdom.{VNode, html as v}

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto._
import io.circe.parser.decode
import io.circe.syntax._

import marubinotto.fui.{Browser, Cmd, Program, Sub}
import marubinotto.libs.tauri

import cotoami.{Context, Into, Model => CotoamiModel, Msg => AppMsg}
import cotoami.backend.{ChangelogEntry, DatabaseInfo, ErrorJson, SystemInfoJson}
import cotoami.models.{Cotonoma, I18n, Id, Node, UiState}
import cotoami.repository.Root
import cotoami.subparts.EditorCoto.CotoForm
import cotoami.subparts.{SectionFlowInput, SectionGeomap, SectionTimeline}
import cotoami.updates.{Changelog, DatabaseFocus}

object App {

  private val DatabaseFocusEvent = "browser-database-focus"
  private val ThemeEvent = "browser-theme"
  private val InitialStateStorageKeyPrefix = "browser-initial-state"

  case class BrowserInitialState(trail: BrowserTrail.Model)

  implicit val browserInitialStateEncoder: Encoder[BrowserInitialState] =
    deriveEncoder
  implicit val browserInitialStateDecoder: Decoder[BrowserInitialState] =
    deriveDecoder

  case class BrowserDatabaseFocus(
      databaseFolder: String,
      focusedNodeId: Option[Id[Node]],
      focusedCotonomaId: Option[Id[Cotonoma]]
  )

  @js.native
  trait BrowserThemeJson extends js.Object {
    val theme: String = js.native
  }

  case class Model(
      contentLabel: String,
      url: String,
      title: Option[String],
      databaseFolder: Option[String],
      initialTheme: Option[String],
      app: CotoamiModel,
      cotonomaSelect: CotonomaSelect.Model,
      trail: BrowserTrail.Model,
      downloads: BrowserDownloads.Model,
      downloadsOpenRequest: Int,
      pendingFocus: Option[BrowserDatabaseFocus],
      currentFocus: Option[BrowserDatabaseFocus]
  )

  sealed trait Msg

  object Msg {
    case class BrowserStateChanged(url: String, title: Option[String])
        extends Msg
    case class BrowserScrollPositionChanged(url: String, x: Double, y: Double)
        extends Msg
    case class BrowserSelectionClipped(capture: BrowserShell.SelectionCapture)
        extends Msg
    case class BrowserSelectionPosted(capture: BrowserShell.SelectionCapture)
        extends Msg
    case class BrowserTrailMsg(msg: BrowserTrail.Msg) extends Msg
    case class BrowserDownloadsMsg(msg: BrowserDownloads.Msg) extends Msg
    case class SystemInfoFetched(result: Either[Unit, SystemInfoJson])
        extends Msg
    case class UiStateRestored(uiState: Option[UiState]) extends Msg
    case class DatabaseOpened(result: Either[ErrorJson, DatabaseInfo])
        extends Msg
    case class ThemeChanged(theme: String) extends Msg
    case class BackendChange(result: Either[Throwable, ChangelogEntry])
        extends Msg
    case class AppMsg(msg: cotoami.Msg) extends Msg
    case class CotonomaSelectMsg(msg: CotonomaSelect.Msg) extends Msg
  }

  private case class Props(
      contentLabel: String,
      initialUrl: Option[String],
      locale: Option[String],
      databaseFolder: Option[String],
      focusedNodeId: Option[String],
      focusedCotonomaId: Option[String],
      theme: Option[String],
      initialStateKey: Option[String]
  ) {
    def initialFocus: Option[BrowserDatabaseFocus] =
      databaseFolder.map(folder =>
        BrowserDatabaseFocus(
          folder,
          focusedNodeId.map(Id[Node](_)),
          focusedCotonomaId.map(Id[Cotonoma](_))
        )
      )
  }

  def isCurrentWindow(url: URL): Boolean =
    propsFromUrl(url).nonEmpty

  private[browser] def runCandidate(container: dom.Element): IO[Unit] =
    propsFromUrl(new URL(dom.window.location.href)).map { props =>
      Browser.runWith[Model, Msg, VNode](container, marubinotto.fui.Renderer.vdom) { enqueue =>
        val timeline = new cotoami.subparts.TimelineView(enqueue)
        marubinotto.fui.ViewProgram[Model, Msg, VNode](init(props),
          (model, dispatch) => tree(props, model, dispatch, timeline), update, subscriptions)
      }
    }.getOrElse(IO(renderEmpty(container)))

  def run(container: dom.Element): IO[Unit] =
    if (cotoami.subparts.PanelBuild.browserRoot) runCandidate(container)
    else runReact(container)

  private def runReact(container: dom.Element): IO[Unit] =
    propsFromUrl(new URL(dom.window.location.href))
      .map(props =>
        Browser.runWith[Model, Msg, ReactNode](container, marubinotto.fui.Renderer.react) { enqueue =>
          val timeline = Option.when(cotoami.subparts.PanelBuild.timeline)(
            new cotoami.subparts.TimelineView(enqueue))

          Program(
            init(props),
            (model: Model, dispatch: Msg => Unit) =>
              view(props, model, dispatch, timeline),
            update,
            subscriptions
          )
        }
      )
      .getOrElse(IO(renderEmpty(container)))

  private[browser] def renderEmpty(container: dom.Element): Unit = {
    container.textContent = ""
    container.appendChild(container.ownerDocument.createElement("div"))
    ()
  }

  def emitDatabaseFocus(model: CotoamiModel): Cmd.One[AppMsg] =
    Cmd(IO {
      model.databaseFolder.foreach(folder =>
        tauri.event.emit(
          DatabaseFocusEvent,
          js.Dynamic.literal(
            databaseFolder = folder,
            focusedNodeId = model.repo.nodes.focusedId.map(_.uuid).orUndefined,
            focusedCotonomaId =
              model.repo.cotonomas.focusedId.map(_.uuid).orUndefined
          )
        )
      )
      None
    })

  def emitTheme(theme: String): Cmd.One[AppMsg] =
    Cmd(IO {
      tauri.event.emit(
        ThemeEvent,
        js.Dynamic.literal(theme = theme)
      )
      None
    })

  def storeInitialState(trail: BrowserTrail.Model): Option[String] =
    try {
      val nonce = (js.Math.random() * 1000000000).toInt
      val key =
        s"$InitialStateStorageKeyPrefix-${js.Date.now()}-${nonce}"
      dom.window.localStorage.setItem(
        key,
        BrowserInitialState(trail).asJson.noSpaces
      )
      Some(key)
    } catch {
      case error: Throwable =>
        println(s"Couldn't store browser initial state: ${error.toString()}")
        None
    }

  private def restoreInitialState(key: String): Option[BrowserInitialState] =
    try {
      val storage = dom.window.localStorage
      val value = Option(storage.getItem(key))
      storage.removeItem(key)
      value.flatMap(json =>
        decode[BrowserInitialState](json) match {
          case Right(state) => Some(state)
          case Left(error)  =>
            println(s"Invalid browser initial state: ${error.toString()}")
            None
        }
      )
    } catch {
      case error: Throwable =>
        println(s"Couldn't restore browser initial state: ${error.toString()}")
        None
    }

  private def init(props: Props)(url: URL): (Model, Cmd[Msg]) = {
    val i18n = props.locale.map(I18n.fromBcp47).getOrElse(I18n())
    val initialTheme = props.theme.getOrElse(UiState.DefaultTheme)
    val initialState =
      props.initialStateKey.flatMap(restoreInitialState)
    val (flowInput, flowInputCmd) =
      SectionFlowInput.init(persistDraft = false)
    val app = CotoamiModel(
      url = url,
      i18n = i18n,
      databaseFolder = props.databaseFolder,
      uiState = Some(UiState(theme = initialTheme)),
      flowInput = flowInput,
      geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)
    )
    (
      Model(
        contentLabel = props.contentLabel,
        url = props.initialUrl.getOrElse(""),
        title = None,
        databaseFolder = props.databaseFolder,
        initialTheme = props.theme,
        app = app,
        cotonomaSelect = CotonomaSelect.Model(),
        trail = initialState.map(_.trail).getOrElse(BrowserTrail.Model()),
        downloads = BrowserDownloads.Model(),
        downloadsOpenRequest = 0,
        pendingFocus = props.initialFocus,
        currentFocus = None
      ),
      UiState.restore.map(Msg.UiStateRestored.apply) ++
        SystemInfoJson.fetch().toCmd.map(Msg.SystemInfoFetched.apply) ++
        props.databaseFolder
          .map(
            DatabaseInfo.openDatabase(_).map(Msg.DatabaseOpened.apply).toCmd
          )
          .getOrElse(Cmd.none) ++
        flowInputCmd.map(Msg.AppMsg.apply)
    )
  }

  private def update(msg: Msg, model: Model): (Model, Cmd[Msg]) =
    msg match {
      case Msg.BrowserStateChanged(url, title) =>
        (
          model.copy(
            url = url,
            title = title,
            trail = model.trail.remember(url, title)
          ),
          Cmd.none
        )

      case Msg.BrowserScrollPositionChanged(url, x, y) =>
        (
          model.copy(trail = model.trail.saveScrollPosition(url, x, y)),
          Cmd.none
        )

      case Msg.BrowserSelectionClipped(capture) =>
        clipSelectionToDraft(capture, model)

      case Msg.BrowserSelectionPosted(capture) =>
        postSelection(capture, model)

      case Msg.BrowserTrailMsg(msg) =>
        val (trail, cmd) = BrowserTrail.update(msg, model.trail)
        (model.copy(trail = trail), cmd.map(Msg.BrowserTrailMsg.apply))

      case Msg.BrowserDownloadsMsg(msg) =>
        val (downloads, cmd) = BrowserDownloads.update(msg, model.downloads)
        val downloadsOpenRequest =
          msg match {
            case _: BrowserDownloads.Msg.DownloadStarted =>
              model.downloadsOpenRequest + 1
            case _ =>
              model.downloadsOpenRequest
          }
        (
          model.copy(
            downloads = downloads,
            downloadsOpenRequest = downloadsOpenRequest
          ),
          cmd.map(Msg.BrowserDownloadsMsg.apply)
        )

      case Msg.SystemInfoFetched(Right(info)) =>
        (model.copy(app = model.app.setSystemInfo(info)), Cmd.none)

      case Msg.SystemInfoFetched(Left(_)) =>
        (model, Cmd.none)

      case Msg.UiStateRestored(uiState) => {
        val restored = model.initialTheme
          .map(theme => uiState.getOrElse(UiState()).copy(theme = theme))
          .getOrElse(uiState.getOrElse(UiState()))
        (
          model.copy(app = model.app.copy(uiState = Some(restored))),
          Cmd.exec(Browser.setHtmlTheme(restored.theme))
        )
      }

      case Msg.DatabaseOpened(Right(info)) => {
        val app = model.app.copy(
          databaseFolder = Some(info.folder),
          repo = Root(info.initialDataset, info.localNodeId)
        )
        applyPendingFocus(model.copy(app = app))
      }

      case Msg.DatabaseOpened(Left(_)) =>
        (model, Cmd.none)

      case Msg.ThemeChanged(theme) =>
        updateUiState(model, _.copy(theme = theme)).pipe { case (model, cmd) =>
          (model, Cmd.exec(Browser.setHtmlTheme(theme)) ++ cmd)
        }

      case Msg.BackendChange(Left(error)) =>
        (
          model.copy(app =
            model.app.error(
              "Couldn't decode backend change.",
              Some(error.toString)
            )
          ),
          Browser.send(Msg.AppMsg(cotoami.Msg.ReloadRepository))
        )

      case Msg.BackendChange(Right(log)) =>
        Changelog.apply(log, model.app).pipe { case (app, cmd) =>
          (model.copy(app = app), cmd.map(Msg.AppMsg.apply))
        }

      case Msg.AppMsg(appMsg) =>
        updateApp(appMsg, model)

      case Msg.CotonomaSelectMsg(submsg) =>
        updateCotonomaSelect(submsg, model)
    }

  private def applyPendingFocus(model: Model): (Model, Cmd[Msg]) =
    model.pendingFocus
      .map(applyFocus(model, _))
      .getOrElse((model, Cmd.none))

  private def applyFocus(
      model: Model,
      focus: BrowserDatabaseFocus
  ): (Model, Cmd[Msg]) = {
    val focusedRepo = focus.focusedCotonomaId match {
      case Some(cotonomaId) =>
        model.app.repo.focusCotonoma(focus.focusedNodeId, cotonomaId)
      case None =>
        model.app.repo.focusNode(focus.focusedNodeId)
    }
    val focusedApp = model.app.copy(repo = focusedRepo)
    given Context = focusedApp
    val (timeline, cmd) = focusedApp.timeline.onFocusChange
    val cotonomaSelect = focus.focusedCotonomaId
      .flatMap(focusedApp.repo.cotonomas.get)
      .map(model.cotonomaSelect.remember)
      .getOrElse(model.cotonomaSelect)
    (
      model.copy(
        app = focusedApp.copy(timeline = timeline),
        cotonomaSelect = cotonomaSelect,
        pendingFocus = None,
        currentFocus = Some(focus)
      ),
      cmd.map(Msg.AppMsg.apply)
    )
  }

  private def updateApp(appMsg: AppMsg, model: Model): (Model, Cmd[Msg]) =
    appMsg match {
      case AppMsg.SectionTimelineMsg(submsg) => {
        given Context = model.app
        val (timeline, repo, cmd) =
          SectionTimeline.update(submsg, model.app.timeline)
        (
          model.copy(app = model.app.copy(timeline = timeline, repo = repo)),
          cmd.map(Msg.AppMsg.apply)
        )
      }

      case AppMsg.FlowInputMsg(submsg) => {
        given Context = model.app
        val (flowInput, geomap, waitingPosts, cmd) =
          SectionFlowInput.update(
            submsg,
            model.app.flowInput,
            model.app.timeline.waitingPosts,
            persistDraft = Some(false)
          )
        val timeline = model.app.timeline.copy(waitingPosts = waitingPosts)
        (
          model.copy(app =
            model.app.copy(
              flowInput = flowInput,
              geomap = geomap,
              timeline = timeline
            )
          ),
          cmd.map(Msg.AppMsg.apply)
        )
      }

      case AppMsg.FocusCotonoma(cotonoma) =>
        focusCotonoma(model, cotonoma)

      case AppMsg.SetPaneOpen(name, open) =>
        updateUiState(model, _.setPaneOpen(name, open))

      case AppMsg.ResizePane(name, newSize) =>
        updateUiState(model, _.resizePane(name, newSize))

      case AppMsg.AddMessage(_, _, _) =>
        (model, Cmd.none)

      case _ =>
        (model, Cmd.none)
    }

  private def updateCotonomaSelect(
      msg: CotonomaSelect.Msg,
      model: Model
  ): (Model, Cmd[Msg]) = {
    given Context = model.app
    val (select, cmd, effect) =
      CotonomaSelect.update(msg, model.cotonomaSelect)
    val nextModel = model.copy(cotonomaSelect = select)
    val nextCmd = cmd.map(Msg.CotonomaSelectMsg.apply)
    effect match {
      case Some(effect: CotonomaSelect.Effect.FocusCotonoma) =>
        val cotonoma = effect.cotonoma
        val select = effect.select
        focusCotonoma(nextModel, cotonoma, Some(select)).pipe {
          case (model, cmd) => (model, nextCmd ++ cmd)
        }
      case Some(CotonomaSelect.Effect.ClearCotonoma(select)) =>
        nextModel.app
          .pipe(DatabaseFocus.node(nextModel.app.repo.nodes.focusedId))
          .pipe { case (app, cmd) =>
            (
              nextModel.copy(app = app, cotonomaSelect = select),
              nextCmd ++ cmd.map(Msg.AppMsg.apply)
            )
          }
      case None =>
        (nextModel, nextCmd)
    }
  }

  private def clipSelectionToDraft(
      capture: BrowserShell.SelectionCapture,
      model: Model
  ): (Model, Cmd[Msg]) = {
    val content = WebClipMarkdown.fromSelection(
      capture.selectedHtml,
      capture.selectedText,
      WebClipMarkdown.Source(capture.title, capture.url)
    )
    given Context = model.app
    val (flowInput, geomap, waitingPosts, cmd) =
      SectionFlowInput.update(
        SectionFlowInput.Msg.ReplaceCotoDraft(content, preview = true),
        model.app.flowInput,
        model.app.timeline.waitingPosts,
        persistDraft = Some(false)
      )
    val timeline = model.app.timeline.copy(waitingPosts = waitingPosts)
    val uiState = model.app.uiState
      .getOrElse(UiState())
      .setPaneOpen(BrowserShell.TimelinePaneName, true)
    val app = model.app.copy(
      flowInput = flowInput,
      geomap = geomap,
      timeline = timeline,
      uiState = Some(uiState)
    )
    (
      model.copy(app = app),
      cmd.map(Msg.AppMsg.apply) ++ uiState.save.map(Msg.AppMsg.apply)
    )
  }

  private def postSelection(
      capture: BrowserShell.SelectionCapture,
      model: Model
  ): (Model, Cmd[Msg]) = {
    val content = WebClipMarkdown.fromSelection(
      capture.selectedHtml,
      capture.selectedText,
      WebClipMarkdown.Source(capture.title, capture.url)
    )
    val flowInput = model.app.flowInput.copy(
      form = CotoForm.Model(contentInput = content),
      folded = false,
      focused = false,
      interacting = false,
      posting = false
    )
    given Context = model.app.copy(flowInput = flowInput)
    val (updatedFlowInput, geomap, waitingPosts, cmd) =
      SectionFlowInput.update(
        SectionFlowInput.Msg.Post,
        flowInput,
        model.app.timeline.waitingPosts,
        persistDraft = Some(false)
      )
    val timeline = model.app.timeline.copy(waitingPosts = waitingPosts)
    val app = model.app.copy(
      flowInput = updatedFlowInput,
      geomap = geomap,
      timeline = timeline
    )
    (model.copy(app = app), cmd.map(Msg.AppMsg.apply))
  }

  private def focusCotonoma(
      model: Model,
      cotonoma: Cotonoma,
      nextSelect: Option[CotonomaSelect.Model] = None
  ): (Model, Cmd[Msg]) = {
    val appWithCotonoma = model.app.copy(
      repo = model.app.repo.copy(
        cotonomas = model.app.repo.cotonomas.put(cotonoma)
      )
    )
    appWithCotonoma
      .pipe(DatabaseFocus.cotonoma(Some(cotonoma.nodeId), cotonoma.id))
      .pipe { case (app, cmd) =>
        val cotonomaSelect =
          nextSelect.getOrElse(model.cotonomaSelect).remember(cotonoma)
        (
          model.copy(
            app = app,
            cotonomaSelect = cotonomaSelect
          ),
          cmd.map(Msg.AppMsg.apply)
        )
      }
  }

  private def updateUiState(
      model: Model,
      update: UiState => UiState
  ): (Model, Cmd[Msg]) = {
    val uiState = update(model.app.uiState.getOrElse(UiState()))
    (
      model.copy(app = model.app.copy(uiState = Some(uiState))),
      uiState.save.map(Msg.AppMsg.apply)
    )
  }

  private def view(
      props: Props,
      model: Model,
      dispatch: Msg => Unit,
      timeline: Option[cotoami.subparts.TimelineView]
  ): ReactNode = {
    val appDispatch: Into[AppMsg] => Unit =
      cotoami.Main.AppDispatch(msg => dispatch(Msg.AppMsg(msg)), timeline)
    given Context = model.app
    given (Into[AppMsg] => Unit) = appDispatch
    val timelineEditorHeight = model.app.uiState.getOrElse(UiState()).paneSizes.getOrElse(
      CotoTimeline.EditorPaneName,
      CotoTimeline.DefaultEditorHeight
    )
    val cotoTimeline =
      CotoTimeline(
        model,
        timelineEditorHeight,
        newSize =>
          dispatch(
            Msg.AppMsg(AppMsg.ResizePane(CotoTimeline.EditorPaneName, newSize))
          ),
        msg => dispatch(Msg.CotonomaSelectMsg(msg))
      )

    BrowserShell.component(inputs(props, model, dispatch,
      cotoTimeline.timeline.map(content =>
        ImageViewer.labels.Provider(model.app.i18n.text.imageViewer)(content)),
      cotoTimeline.cotonomaSelect,
        trail = (currentUrl, onClose, onNavigate) =>
          BrowserTrail.view(
            model = model.trail,
            currentUrl = currentUrl,
            paneTitle = model.app.i18n.text.BrowserShell_trail,
            emptyText = model.app.i18n.text.BrowserShell_trailEmpty,
            onClose = onClose,
            onNavigate = onNavigate,
            dispatch = msg => dispatch(Msg.BrowserTrailMsg(msg))
          ),
        downloads = onClose =>
          BrowserDownloads.view(
            model = model.downloads,
            paneTitle = model.app.i18n.text.BrowserShell_downloads,
            emptyText = model.app.i18n.text.BrowserShell_downloadsEmpty,
            deleteTitle = model.app.i18n.text.Delete,
            onClose = onClose,
            dispatch = msg => dispatch(Msg.BrowserDownloadsMsg(msg))
          )))
  }

  private def tree(props: Props, model: Model, dispatch: Msg => Unit,
      timeline: cotoami.subparts.TimelineView): VNode = {
    given Context = model.app
    given (Into[AppMsg] => Unit) =
      cotoami.Main.AppDispatch(msg => dispatch(Msg.AppMsg(msg)), Some(timeline))
    val text = model.app.i18n.text
    val content = model.databaseFolder.map { _ =>
      val height = model.app.uiState.getOrElse(UiState()).paneSizes.getOrElse(
        CotoTimeline.EditorPaneName, CotoTimeline.DefaultEditorHeight)
      v.group()(
        model.app.repo.currentCotonoma.filter(_ => model.app.repo.canPostCoto).map(room =>
          SectionFlowInput.view(model.app.flowInput, room, new cotoami.subparts.ArticleLists(timeline),
            height, size => dispatch(Msg.AppMsg(AppMsg.ResizePane(CotoTimeline.EditorPaneName, size))),
            SectionFlowInput.Options(showOpenNewCotoModal = false, allowCotonomaForm = false,
              showPostTo = false, persistDraft = false))),
        SectionTimeline.view(model.app.timeline, timeline,
          SectionTimeline.Options(showItoTraversalParts = false))
          .getOrElse(v.div(v.className := "browser-timeline-empty")()))
    }
    val select = model.databaseFolder.map(_ => CotonomaSelect.tree(model.cotonomaSelect,
      model.app, msg => dispatch(Msg.CotonomaSelectMsg(msg))))
    VBrowserShell.view(inputs(props, model, dispatch, content, select,
      (url, close, navigate) => v.div(v.className := "browser-trail-pane")(
        BrowserTrail.listView(model.trail, url, text.BrowserShell_trail, text.BrowserShell_trailEmpty,
          close, navigate, msg => dispatch(Msg.BrowserTrailMsg(msg)))),
      close => v.div(v.className := "browser-trail-pane browser-downloads-pane")(
        BrowserDownloads.listView(model.downloads, text.BrowserShell_downloads,
          text.BrowserShell_downloadsEmpty, text.Delete, close, msg => dispatch(Msg.BrowserDownloadsMsg(msg))))))
  }

  private def inputs[A](props: Props, model: Model, dispatch: Msg => Unit,
      timeline: Option[A], select: Option[A],
      trail: (String, () => Unit, BrowserTrail.NavigationRequest => Unit) => A,
      downloads: (() => Unit) => A): BrowserShell.Inputs[A] = {
    val uiState = model.app.uiState.getOrElse(UiState())
    val timelineOpened = uiState.paneOpened(BrowserShell.TimelinePaneName)
    val timelineWidth = uiState.paneSizes.getOrElse(
      BrowserShell.TimelinePaneName,
      BrowserShell.DefaultTimelineWidth
    )
    BrowserShell.Inputs(
        contentLabel = props.contentLabel,
        initialUrl = props.initialUrl,
        app = model.app,
        title = model.title,
        mode = BrowserShell.Mode.Standalone,
        layoutKey = "standalone",
        text = model.app.i18n.text,
        timeline = timeline, cotonomaSelect = select, trail = trail, downloads = downloads,
        downloadsVisible = model.downloads.nonEmpty,
        downloadsBusy = model.downloads.downloading,
        downloadsOpenRequest = model.downloadsOpenRequest,
        navigationRequest = 0,
        nativeDetachRequest = 0,
        nativeAttachRequest = 0,
        nativeSuppressed = false,
        initialScrollPosition = None,
        timelineOpened = timelineOpened,
        timelineWidth = timelineWidth,
        onTimelineOpenChange = open =>
          dispatch(
            Msg.AppMsg(AppMsg.SetPaneOpen(BrowserShell.TimelinePaneName, open))
          ),
        onTimelineWidthChange = width =>
          dispatch(
            Msg.AppMsg(AppMsg.ResizePane(BrowserShell.TimelinePaneName, width))
          ),
        onStateChange =
          (url, title) => dispatch(Msg.BrowserStateChanged(url, title)),
        onScrollPositionChange =
          (url, x, y) => dispatch(Msg.BrowserScrollPositionChanged(url, x, y)),
        canClipSelection =
          model.databaseFolder.isDefined && model.app.repo.canPostCoto,
        onClipSelection =
          capture => dispatch(Msg.BrowserSelectionClipped(capture)),
        onPostSelection =
          capture => dispatch(Msg.BrowserSelectionPosted(capture)),
        onOpenAsWindow = None,
        onClose = None
    )
  }

  private def subscriptions(model: Model): Sub[Msg] =
    ChangelogEntry.subscription
      .map(Msg.BackendChange.apply)
      .combine(
        tauri.listen[BrowserThemeJson](ThemeEvent)
          .map(payload => Msg.ThemeChanged(payload.theme))
      )
      .combine(
        BrowserDownloads
          .subscriptions(model.contentLabel)
          .map(Msg.BrowserDownloadsMsg.apply)
      )

  private def propsFromUrl(url: URL): Option[Props] = {
    val params = queryParams(url)
    for {
      browserShell <- params.get("browserShell")
      if browserShell == "1"
      contentLabel <- params.get("contentLabel")
    } yield Props(
      contentLabel,
      params.get("initialUrl").filter(_.nonEmpty),
      params.get("locale"),
      params.get("databaseFolder"),
      params.get("focusedNodeId"),
      params.get("focusedCotonomaId"),
      params.get("theme"),
      params.get("initialStateKey")
    )
  }

  private def queryParams(url: URL): Map[String, String] =
    Option(url.search).toSeq
      .flatMap(_.stripPrefix("?").split("&"))
      .filter(_.nonEmpty)
      .flatMap(part =>
        part.split("=", 2).toList match {
          case key :: value :: Nil =>
            Some(decodeQueryPart(key) -> decodeQueryPart(value))
          case key :: Nil =>
            Some(decodeQueryPart(key) -> "")
          case _ => None
        }
      )
      .toMap

  private def decodeQueryPart(value: String): String =
    js.URIUtils.decodeURIComponent(value.replace("+", " "))
}
