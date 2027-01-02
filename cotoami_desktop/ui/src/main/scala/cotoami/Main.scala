package cotoami

import marubinotto.components.ImageViewer
import marubinotto.fui.toCmd
import scala.util.chaining._
import org.scalajs.dom
import org.scalajs.dom.URL

import marubinotto.react.{Fragment, ReactNode}

import com.softwaremill.quicklens._

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import cats.syntax.all._

import marubinotto.fui._
import marubinotto.libs.tauri

import cotoami.backend._
import cotoami.browser.BrowserDownloads
import cotoami.browser.App as BrowserApp
import cotoami.repository._
import cotoami.models._
import cotoami.updates._
import cotoami.subparts._
import cotoami.subparts.modeless.ModelessCoto
import cotoami.subparts.modeless.ModelessEditCoto
import cotoami.subparts.modeless.ModelessDialogOrder
import cotoami.subparts.modeless.ModelessGeomap
import cotoami.subparts.modeless.ModelessNewCoto
import cotoami.subparts.modeless.ModelessNodeProfile
import cotoami.subparts.modeless.ModelessSubcoto
import cotoami.subparts.modals.{ModalAppUpdate, ModalSetOwnerPassword, ModalWelcome}

object Main {

  // Avoid inheriting from IOApp and instead use a standard main method.
  // (IOApp in a Scala.js browser app can produce false-positive CPU-starvation warnings,
  // because its watchdog interprets delayed browser timers as starvation.)
  def main(args: Array[String]): Unit =
    run.unsafeRunAndForget()

  // Value equality preserves the identity of the underlying runtime callback.
  private[cotoami] case class AppDispatch(send: Msg => Unit, timeline: Option[TimelineView]) extends (Into[Msg] => Unit) {
    def apply(msg: Into[Msg]): Unit = send(msg.into)
  }

  private[cotoami] def runCandidate(container: dom.Element): IO[Unit] =
    Browser.runWith[Model, Msg, marubinotto.vdom.VNode](container, Renderer.vdom) { enqueue =>
      val timeline = new TimelineView(enqueue)
      ViewProgram[Model, Msg, marubinotto.vdom.VNode](init,
        (model, send) => AppView(model, timeline, send), update, subscriptions,
        Some(Msg.UrlChanged.apply), skipUnchanged = true)
    }

  def run: IO[Unit] = {
    IO.defer {
      val container = dom.document.getElementById("app")
      val currentUrl = new URL(dom.window.location.href)
      if (BrowserApp.isCurrentWindow(currentUrl)) {
        BrowserApp.run(container)
      } else if (PanelBuild.desktopRoot) {
        runCandidate(container)
      } else {
        def create(timeline: Option[TimelineView]) = {
          val program = Program[Model, Msg](
            init,
            (model: Model, dispatch: Msg => Unit) =>
              view(model, AppDispatch(dispatch, timeline)),
            update,
            subscriptions,
            Some(Msg.UrlChanged.apply),
            skipUnchanged = true
          )
          if (marubinotto.RenderMetricsBuild.installed) MeasuredProgram(program)
          else program
        }
        if (PanelBuild.timeline || PanelBuild.dialogs || PanelBuild.lists)
          Browser.runWith[Model, Msg, ReactNode](container, Renderer.react)(
            enqueue => create(Some(new TimelineView(enqueue)))
          )
        else Browser.run(container, create(None))
      }
    }
  }

  object DatabaseFolder {
    val SessionStorageKey = "DatabaseFolder"

    def save(folder: String): Cmd.One[Msg] = Cmd(IO {
      dom.window.sessionStorage.setItem(SessionStorageKey, folder)
      None
    })

    def restore: IO[Option[String]] =
      IO(Option(dom.window.sessionStorage.getItem(SessionStorageKey)))
  }

  def init(url: URL): (Model, Cmd[Msg]) = {
    val (flowInput, flowInputCmd) = SectionFlowInput.init()
    val (geomap, geomapCmd) = SectionGeomap.init
    (
      Model(url = url, flowInput = flowInput, geomap = geomap),
      showAppWindow ++
        UiState.restore.map(Msg.UiStateRestored.apply) ++
        cotoami.backend.SystemInfoJson.fetch().toCmd.map(
          Msg.SystemInfoFetched.apply
        ) ++
        DatabaseFolder.restore.flatMap {
          case Some(folder) =>
            DatabaseInfo.openDatabase(folder).map {
              case Left(e) if e.code == "invalid-owner-password" =>
                val (welcome, init) = Modal.Welcome()
                val prompt = ModalWelcome.Msg.DatabaseOpened(folder, Left(e))
                Modal.Msg.OpenModal(welcome, init ++ Browser.send(prompt.into)).into
              case result => Msg.DatabaseOpened(result)
            }
          case None => IO.pure(Modal.Msg.OpenModal(Modal.Welcome()).into)
        }.toCmd ++
        flowInputCmd ++
        geomapCmd
    )
  }

  def update(msg: Msg, model: Model): (Model, Cmd[Msg]) = {
    given Context = model
    msg match {
      case Msg.UrlChanged(url) => applyUrlChange(url, model.changeUrl(url))

      case Msg.AddMessage(category, message, details) =>
        (
          model.modify(_.viewMessages.messages).using(
            _.add(category, message, details)
          ),
          Cmd.none
        )

      case Msg.BackendMessage(message) =>
        (
          model.modify(_.viewMessages.messages).using(
            _.add(MessageJson.toMessage(message))
          ),
          Cmd.none
        )

      case Msg.BackendChange(Left(error)) =>
        (
          model.error("Couldn't decode backend change.", Some(error.toString)),
          Browser.send(Msg.ReloadRepository)
        )

      case Msg.BackendChange(Right(log)) => updates.Changelog.apply(log, model)

      case Msg.BackendEvent(event) =>
        updates.LocalNodeEvent.handle(event, model)

      case Msg.AppWindowShown(result) =>
        result match {
          case Right(_) => (model, Cmd.none)
          case Left(e)  =>
            (model.error("Failed to display the app window.", e), Cmd.none)
        }

      case Msg.SystemInfoFetched(Right(info)) =>
        (
          model.setSystemInfo(info)
            .info("SystemInfo fetched.", Some(SystemInfoJson.debug(info))),
          Cmd.none
        )

      case Msg.SystemInfoFetched(Left(_)) => (model, Cmd.none)

      case Msg.UiStateRestored(uiState) =>
        (
          model.modify(_.uiState).setTo(Some(uiState.getOrElse(UiState()))),
          Cmd.exec(
            Browser.setHtmlTheme(
              uiState.map(_.theme).getOrElse(UiState.DefaultTheme)
            )
          )
        )

      case Msg.DatabaseOpened(Right(info)) =>
        update(Msg.SetDatabaseInfo(info), model)

      case Msg.DatabaseOpened(Left(e)) =>
        (model.error(e.default_message, e), Cmd.none)

      case Msg.SetDatabaseInfo(info) =>
        model
          .modify(_.databaseFolder).setTo(Some(info.folder))
          .modify(_.hasOwnerPassword).setTo(info.hasOwnerPassword)
          .modify(_.repo).setTo(Root(info.initialDataset, info.localNodeId))
          .info("Database opened.", Some(info.folder))
          .pipe(model => applyUrlChange(model.url, model))
          .pipe { case (model, cmd) =>
            (
              model,
              DatabaseFolder.save(info.folder) ++
                connectToServers ++
                Root.fetchOthersLastPostedAt ++
                (if (info.credentialWarning)
                   Modal.open(Modal.SetOwnerPassword(ModalSetOwnerPassword.Model(warning = true)))
                 else Cmd.none)
                ++ cmd
            )
          }

      case Msg.ServerConnectionsInitialized(result) =>
        (
          result match {
            case Right(_) => model
            case Left(e)  =>
              model.error("Failed to initialize server connections.", e)
          },
          Cmd.none
        )

      case Msg.SetInitialDataset(dataset) =>
        (
          model
            .modify(_.repo).setTo(
              Root(dataset, model.repo.nodes.localId.get)
            ),
          Cmd.exec(
            IO.fromEither(Route.index.url(())).flatMap(url =>
              Browser.pushUrl(url)
            )
          ) ++
            Root.fetchOthersLastPostedAt
        )

      case Msg.SetTheme(theme) =>
        model
          .pipe(updates.uiState(_.copy(theme = theme)))
          .pipe { case (model, cmd) =>
            (
              model,
              cmd ++
                Cmd.exec(Browser.setHtmlTheme(theme)) ++
                BrowserApp.emitTheme(theme)
            )
          }

      case Msg.SetPaneOpen(name, open) =>
        updates.uiState(_.setPaneOpen(name, open))(model)

      case Msg.ResizePane(name, newSize) =>
        updates.uiState(_.resizePane(name, newSize))(model)

      case Msg.SwapPane => updates.uiState(_.swapPane)(model)

      case Msg.FocusNode(id) =>
        (
          model,
          Cmd.exec(
            IO.fromEither(Route.node.url(id)).flatMap(url =>
              Browser.pushUrl(url)
            )
          )
        )

      case Msg.UnfocusNode => {
        val newUrl = model.repo.cotonomas.focused match {
          case None           => Route.index.url(())
          case Some(cotonoma) => Route.cotonoma.url(cotonoma.id)
        }
        (
          model,
          Cmd.exec(IO.fromEither(newUrl).flatMap(url => Browser.pushUrl(url)))
        )
      }

      case Msg.FocusCotonoma(cotonoma) => {
        val newUrl = model.repo.nodes.focused match {
          // Maintain node unfocus
          case None => Route.cotonoma.url(cotonoma.id)
          // Maintain node focus
          case Some(_) =>
            if (model.repo.nodes.isNodeRoot(cotonoma))
              // Don't allow to focus a root cotonoma while maintaining node focus,
              // which should be converted into node focus.
              Route.node.url(cotonoma.nodeId)
            else
              Route.cotonomaInNode.url((cotonoma.nodeId, cotonoma.id))
        }
        (
          model,
          Cmd.exec(IO.fromEither(newUrl).flatMap(url => Browser.pushUrl(url)))
        )
      }

      case Msg.FocusedCotonomaDetailsFetched(Right(details)) =>
        model.modify(_.repo).using(_.setCotonomaDetails(details)).pipe {
          model =>
            {
              val (geomap, cmd) = model.geomap.onFocusChange(model.repo)
              (model.copy(geomap = geomap), cmd)
            }
        }

      case Msg.FocusedCotonomaDetailsFetched(Left(e)) =>
        (model.error("Couldn't fetch cotonoma details.", e), Cmd.none)

      case Msg.UnfocusCotonoma => {
        val newUrl = model.repo.nodes.focused match {
          case None       => Route.index.url(())
          case Some(node) => Route.node.url(node.id)
        }
        (
          model,
          Cmd.exec(IO.fromEither(newUrl).flatMap(url => Browser.pushUrl(url)))
        )
      }

      case Msg.FocusCoto(id, moveTo) => {
        val newUrl = new URL(model.url.toString())
        newUrl.hash = s"#${id.uuid}"

        model.copy(url = newUrl)
          .pipe(DatabaseFocus.coto(id, moveTo))
          .pipe(
            // Change the URL, but prevent the current node/cotonoma from being reloaded.
            addCmd(_ =>
              Cmd.exec(Browser.pushUrl(newUrl.toString(), notify = false))
            )
          )
          .pipe(
            addCmd(_ => Browser.send(AppMain.Msg.SetPaneFlowOpen(true).into))
          )
          .pipe(
            // Reload the coto with its incoming neighbors.
            addCmd(_ => Root.fetchCotoDetails(id))
          )
      }

      case Msg.CotoFetchedOnDirectVisit(Right(details)) =>
        model.modify(_.repo).using(_.importFrom(details))
          .pipe(
            DatabaseFocus.coto(details.coto.id, moveTo = true)
          )
          .pipe(
            addCmd(_ => Browser.send(AppMain.Msg.SetPaneFlowOpen(true).into))
          )

      case Msg.CotoFetchedOnDirectVisit(Left(_)) =>
        update(Msg.UnfocusCoto, model)

      case Msg.UnfocusCoto => {
        val newUrl = new URL(model.url.toString())
        newUrl.hash = ""
        (
          model
            .modify(_.url).setTo(newUrl)
            .modify(_.repo.cotos).using(_.unfocus)
            .modify(_.geomap.focusedLocation).setTo(None)
            .pipe { model =>
              model.repo.geolocationInFocus match {
                case Some(location) =>
                  model.modify(_.geomap).using(_.moveTo(location))
                case None => model
              }
            },
          Cmd.exec(Browser.pushUrl(newUrl.toString(), notify = false))
        )
      }

      case Msg.Select(cotoId) =>
        (model.modify(_.repo.cotos).using(_.select(cotoId)), Cmd.none)

      case Msg.Deselect(cotoId) =>
        model.modify(_.repo.cotos).using(_.deselect(cotoId)).pipe { model =>
          (
            model,
            if (model.repo.cotos.anySelected) Cmd.none
            else {
              val stack = model.modalStack
              val selection =
                if (stack.opened[Modal.Selection]) Modal.close(classOf[Modal.Selection])
                else Cmd.none
              if (stack.opened[Modal.NewIto]) selection ++ Modal.close(classOf[Modal.NewIto])
              else selection
            }
          )
        }

      case Msg.ReloadRepository => {
        (
          model.copy(repo = Root()),
          model.databaseFolder.map(
            DatabaseInfo.openDatabase(_).map(Msg.DatabaseOpened.apply).toCmd
          ).getOrElse(Cmd.none)
        )
      }

      case Msg.RepositoryMsg(submsg) => {
        val (repo, cmd) = Root.update(submsg, model.repo)
        (model.copy(repo = repo), cmd)
      }

      case Msg.Pin(cotoId) => {
        val (repo, cmd) = model.repo.pin(cotoId)
        (
          model.copy(repo = repo),
          cmd ++ Browser.send(AppMain.Msg.SetPaneStockOpen(true).into)
        )
      }

      case Msg.NodeUpdated(Right(details)) =>
        (
          model
            .modify(_.repo).using(_.importFrom(details))
            .modify(_.geomap).using { geomap =>
              details.root
                .map(_._2)
                .map(coto => geomap.updateMarker(coto.id.uuid))
                .getOrElse(geomap)
            },
          Cmd.none
        )

      case Msg.NodeUpdated(Left(e)) =>
        (model.error("Couldn't fetch node details.", e), Cmd.none)

      case Msg.CotoUpdated(Right(details)) =>
        (
          model
            .modify(_.repo).using(_.importFrom(details))
            .modify(_.geomap).using(_.updateMarker(details.coto.id.uuid)),
          Cmd.none
        )

      case Msg.CotoUpdated(Left(e)) =>
        (model.error("Couldn't fetch coto details.", e), Cmd.none)

      case Msg.Promoted(Right((cotonoma, coto))) =>
        (
          model
            .modify(_.repo.cotos).using(_.put(coto))
            .modify(_.repo.cotonomas).using(_.post(cotonoma, coto))
            .modify(_.geomap).using(_.updateMarker(coto.id.uuid)),
          Cmd.none
        )

      case Msg.Promoted(Left(e)) =>
        (model.error("Couldn't fetch a cotonoma pair.", e), Cmd.none)

      case Msg.ModalMsg(submsg) => Modal.update(submsg, model)

      case Msg.ModelessCotoMsg(submsg) =>
        ModelessCoto.update(submsg, model.modeless.cotos).pipe {
          case (dialogs, dialogId, cmd) =>
            val nextModel =
              dialogId.map(id =>
                ModelessDialogOrder(
                  model.modify(_.modeless.cotos).setTo(dialogs),
                  id,
                  ModelessCoto.dialogOrderAction(submsg)
                )
              ).getOrElse(model.modify(_.modeless.cotos).setTo(dialogs))
            prepareModelessPlacement(
              nextModel,
              ModelessCoto.dialogOrderAction(submsg),
              cmd
            )
        }

      case Msg.ModelessEditCotoMsg(submsg) =>
        ModelessEditCoto.update(submsg, model.modeless.editCoto).pipe {
          case (dialog, geomap, cmd) =>
            prepareModelessPlacement(
              ModelessDialogOrder(
                model
                  .modify(_.modeless.editCoto).setTo(dialog)
                  .modify(_.geomap).setTo(geomap),
                ModelessEditCoto.DialogId,
                ModelessEditCoto.dialogOrderAction(submsg)
              ),
              ModelessEditCoto.dialogOrderAction(submsg),
              cmd
            )
        }

      case Msg.ModelessGeomapMsg(submsg) =>
        ModelessGeomap.update(submsg, model.modeless.geomap).pipe {
          case (dialog, cmd) =>
            prepareModelessPlacement(
              ModelessDialogOrder(
                submsg match {
                  case ModelessGeomap.Msg.Open =>
                    model
                      .modify(_.modeless.geomap).setTo(dialog)
                      .modify(_.uiState.each).using(_.closeMap)
                  case _ =>
                    model.modify(_.modeless.geomap).setTo(dialog)
                },
                ModelessGeomap.DialogId,
                ModelessGeomap.dialogOrderAction(submsg)
              ),
              ModelessGeomap.dialogOrderAction(submsg),
              cmd
            )
        }

      case Msg.ModelessNewCotoMsg(submsg) =>
        ModelessNewCoto.update(submsg, model.modeless.newCoto).pipe {
          case (dialog, geomap, cmd) =>
            prepareModelessPlacement(
              ModelessDialogOrder(
                model
                  .modify(_.modeless.newCoto).setTo(dialog)
                  .modify(_.geomap).setTo(geomap),
                ModelessNewCoto.DialogId,
                ModelessNewCoto.dialogOrderAction(submsg)
              ),
              ModelessNewCoto.dialogOrderAction(submsg),
              cmd
            )
        }

      case Msg.ModelessNodeProfileMsg(submsg) =>
        ModelessNodeProfile.update(submsg, model.modeless.nodeProfile).pipe {
          case (dialog, nodes, cmd) =>
            prepareModelessPlacement(
              ModelessDialogOrder(
                model
                  .modify(_.modeless.nodeProfile).setTo(dialog)
                  .modify(_.repo.nodes).setTo(nodes),
                ModelessNodeProfile.DialogId,
                ModelessNodeProfile.dialogOrderAction(submsg)
              ),
              ModelessNodeProfile.dialogOrderAction(submsg),
              cmd
            )
        }

      case Msg.ModelessSubcotoMsg(submsg) =>
        ModelessSubcoto.update(submsg, model.modeless.subcoto).pipe {
          case (dialog, geomap, cmd) =>
            prepareModelessPlacement(
              ModelessDialogOrder(
                model
                  .modify(_.modeless.subcoto).setTo(dialog)
                  .modify(_.geomap).setTo(geomap),
                ModelessSubcoto.DialogId,
                ModelessSubcoto.dialogOrderAction(submsg)
              ),
              ModelessSubcoto.dialogOrderAction(submsg),
              cmd
            )
        }

      case Msg.ViewMessagesMsg(submsg) => {
        val (viewMessages, cmd) =
          ViewMessages.update(submsg, model.viewMessages)
        (model.copy(viewMessages = viewMessages), cmd)
      }

      case Msg.NavCotonomasMsg(submsg) => {
        val (navCotonomas, cotonomas, cmds) =
          NavCotonomas.update(submsg, model.navCotonomas)
        (
          model.copy(navCotonomas = navCotonomas)
            .modify(_.repo.cotonomas).setTo(cotonomas),
          cmds
        )
      }

      case Msg.SectionNodeToolsMsg(submsg) => {
        val (nodeTools, cmd) =
          SectionNodeTools.update(submsg, model.nodeTools)
        (model.copy(nodeTools = nodeTools), cmd)
      }

      case Msg.AppMainMsg(submsg) =>
        model.uiState
          .map(AppMain.update(submsg))
          .map { case (uiState, cmd) =>
            (model.copy(uiState = Some(uiState)), cmd)
          }
          .getOrElse((model, Cmd.none))

      case Msg.PaneStockMsg(submsg) => PaneStock.update(submsg, model)

      case Msg.PaneSearchMsg(submsg) => {
        val (search, repo, cmd) =
          PaneSearch.update(submsg, model.search)
        (model.copy(search = search, repo = repo), cmd)
      }

      case Msg.FlowInputMsg(submsg) => {
        val (flowInput, geomap, waitingPosts, cmds) =
          SectionFlowInput.update(
            submsg,
            model.flowInput,
            model.timeline.waitingPosts
          )
        (
          model
            .modify(_.flowInput).setTo(flowInput)
            .modify(_.geomap).setTo(geomap)
            .modify(_.timeline.waitingPosts).setTo(waitingPosts),
          cmds
        )
      }

      case Msg.SectionTimelineMsg(submsg) => {
        val (timeline, repo, cmd) =
          SectionTimeline.update(submsg, model.timeline)
        (model.copy(timeline = timeline, repo = repo), cmd)
      }

      case Msg.SectionPinsMsg(submsg) => {
        val (uiState, cmd) = SectionPins.update(submsg)
        (model.copy(uiState = uiState), cmd)
      }

      case Msg.SectionTraversalsMsg(submsg) => {
        val stockBrowser =
          submsg match {
            case _: SectionTraversals.Msg.OpenTraversal =>
              PaneStock.BrowserModel()
            case _ =>
              model.stockBrowser
          }
        val (traversals, cmd) =
          SectionTraversals.update(submsg, model.traversals)
        (model.copy(traversals = traversals, stockBrowser = stockBrowser), cmd)
      }

      case Msg.SectionGeomapMsg(submsg) => {
        val (geomap, repo, cmd) = SectionGeomap.update(submsg, model.geomap)
        (
          model.copy(
            geomap = geomap,
            repo = repo,
            flowInput = submsg match {
              case SectionGeomap.Msg.FocusLocation(location) =>
                model.flowInput.setGeolocation(location)
              case _ => model.flowInput
            }
          ),
          cmd
        )
      }
    }
  }

  def applyUrlChange(url: URL, model: Model): (Model, Cmd[Msg]) = {
    // Detect the focused coto from the fragment identifier
    val focusCoto =
      if (url.hash.isBlank())
        Cmd.none
      else {
        CotoDetails.fetch(Id(url.hash.stripPrefix("#"))).toCmd
          .map(Msg.CotoFetchedOnDirectVisit(_))
      }

    // Detect the focused node/cotonoma from the path
    url.pathname match {
      case Route.index(_) =>
        model
          .pipe(DatabaseFocus.node(None))
          .pipe(addCmd(BrowserApp.emitDatabaseFocus))
          .pipe(addCmd(_ => focusCoto))

      case Route.node(id) =>
        if (model.repo.nodes.contains(id))
          model
            .pipe(DatabaseFocus.node(Some(id)))
            .pipe(addCmd(BrowserApp.emitDatabaseFocus))
            .pipe(addCmd(_ => focusCoto))
        else
          (
            model,
            Cmd.exec(
              IO.fromEither(Route.index.url(())).flatMap(url =>
                Browser.pushUrl(url)
              )
            )
          )

      case Route.cotonoma(id) =>
        model
          .pipe(DatabaseFocus.cotonoma(None, id))
          .pipe(addCmd(BrowserApp.emitDatabaseFocus))
          .pipe(addCmd(_ => focusCoto))

      case Route.cotonomaInNode((nodeId, cotonomaId)) =>
        model
          .pipe(DatabaseFocus.cotonoma(Some(nodeId), cotonomaId))
          .pipe(addCmd(BrowserApp.emitDatabaseFocus))
          .pipe(addCmd(_ => focusCoto))

      case _ =>
        (
          model,
          Cmd.exec(
            IO.fromEither(Route.index.url(())).flatMap(url =>
              Browser.pushUrl(url)
            )
          )
        )
    }
  }

  private def prepareModelessPlacement(
      model: Model,
      action: Option[ModelessDialogOrder.Action],
      cmd: Cmd[Msg]
  ): (Model, Cmd[Msg]) =
    if (action.contains(ModelessDialogOrder.Action.Focus))
      model.uiState
        .filter(uiState =>
          model.stockBrowser.opened &&
            uiState.paneOpened(PaneStock.PaneName) &&
            !uiState.paneOpened(PaneFlow.PaneName)
        )
        .map(uiState =>
          AppMain.update(AppMain.Msg.SetPaneFlowOpen(true))(uiState)
        )
        .map { case (uiState, unfoldCmd) =>
          (
            model.copy(uiState = Some(uiState)),
            cmd ++ unfoldCmd
          )
        }
        .getOrElse((model, cmd))
    else
      (model, cmd)

  // https://github.com/tauri-apps/tauri/issues/1564
  private def showAppWindow: Cmd.One[Msg] =
    tauri.invokeCommand("show_window")
      .map(Msg.AppWindowShown.apply).toCmd

  private def connectToServers: Cmd.One[Msg] =
    tauri.invokeCommand("connect_to_servers")
      .map(Msg.ServerConnectionsInitialized.apply).toCmd

  def subscriptions(model: Model): Sub[Msg] =
    listenToBackendMessages <+>
      listenToBackendChanges(model) <+>
      listenToBackendEvents <+>
      embeddedBrowserMainWindowLifecycle(model) <+>
      embeddedBrowserDownloads(model) <+>
      appUpdateProgress(model)

  private def listenToBackendMessages: Sub[Msg] =
    tauri.listen[MessageJson]("message")
      .map(Msg.BackendMessage.apply): Sub[Msg]

  private def listenToBackendChanges(model: Model): Sub[Msg] =
    if (model.modalStack.opened[Modal.ParentSync])
      Sub.Empty
    else
      ChangelogEntry.subscription
        .map(Msg.BackendChange.apply)

  private def listenToBackendEvents: Sub[Msg] =
    tauri.listen[LocalNodeEventJson]("backend-event")
      .map(Msg.BackendEvent.apply)

  private def embeddedBrowserMainWindowLifecycle(model: Model): Sub[Msg] =
    if (!model.stockBrowser.opened)
      Sub.Empty
    else
      tauri.listen[Unit](
        "main-window-close-requested",
        Some("main-window-close-requested-embedded-browser")
      ).map(_ => Msg.PaneStockMsg(PaneStock.Msg.DetachNativeBrowser)) <+>
        tauri.listen[Unit](
          "main-window-reopened",
          Some("main-window-reopened-embedded-browser")
        ).map(_ => Msg.PaneStockMsg(PaneStock.Msg.AttachNativeBrowser))

  private def embeddedBrowserDownloads(model: Model): Sub[Msg] =
    if (!model.stockBrowser.opened)
      Sub.Empty
    else
      BrowserDownloads
        .subscriptions(PaneStock.BrowserContentLabel)
        .map(msg => Msg.PaneStockMsg(PaneStock.Msg.BrowserDownloadsMsg(msg)))

  private def appUpdateProgress(model: Model): Sub[Msg] =
    model.modalStack.get[Modal.AppUpdate]
      .map { case Modal.AppUpdate(modal) => ModalAppUpdate.progress(modal) }
      .getOrElse(Sub.Empty)

  def view(model: Model, dispatch: Into[Msg] => Unit): ReactNode = {
    given Context = model
    given (Into[Msg] => Unit) = dispatch
    ImageViewer.labels.Provider(model.i18n.text.imageViewer)(
      AppHeader(model),
      AppBody(model),
      AppFooter(model),
      ViewMessages(model.viewMessages),
      Fragment(model.modeless.cotos.map(ModelessCoto(_))*),
      model.modeless.editCoto.map(ModelessEditCoto(_)),
      model.modeless.geomap.map(ModelessGeomap(_)),
      model.modeless.newCoto.map(ModelessNewCoto(_)),
      model.modeless.nodeProfile.map(ModelessNodeProfile(_)),
      model.modeless.subcoto.map(ModelessSubcoto(_)),
      Modal(model)
    )
  }

}
