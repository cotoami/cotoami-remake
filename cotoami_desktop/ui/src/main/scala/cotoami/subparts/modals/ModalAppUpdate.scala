package cotoami.subparts.modals

import scala.util.chaining._
import scala.scalajs.js
import cats.effect.{IO, Resource}
import marubinotto.react.ReactNode
import marubinotto.vdom.html as v
import marubinotto.react.html
import marubinotto.react.html._

import marubinotto.fui.{Cmd, Sub}
import marubinotto.libs.tauri

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.subparts.{Modal, PanelBuild}

object ModalAppUpdate {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      appUpdate: tauri.updater.Update,
      contentLength: Double = 0,
      downloaded: Double = 0,
      finished: Boolean = false,
      restarting: Boolean = false
  ) {
    def progress(chunkLength: Double): Model =
      copy(downloaded = downloaded + chunkLength)

    lazy val readyToRestart: Boolean = finished && !restarting
  }

  object Model {
    def apply(appUpdate: tauri.updater.Update): (Model, Cmd[AppMsg]) =
      (Model(appUpdate = appUpdate), Cmd.none)
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.AppUpdateMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case class Started(contentLength: Double) extends Msg
    case class Progress(chunkLength: Double) extends Msg
    case object Finished extends Msg
    case object Restart extends Msg
    case class Restarted(result: Either[Throwable, Unit]) extends Msg
  }

  def update(msg: Msg, model: Model): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.Started(contentLength) =>
        (model.copy(contentLength = contentLength), Cmd.none)

      case Msg.Progress(chunkLength) =>
        (model.progress(chunkLength), Cmd.none)

      case Msg.Finished => (model.copy(finished = true), Cmd.none)

      case Msg.Restart => (model.copy(restarting = true), restart)

      case Msg.Restarted(Right(_)) =>
        (model.copy(restarting = false), Cmd.none)

      case Msg.Restarted(Left(e)) =>
        (
          model.copy(restarting = false),
          cotoami.error("Couldn't restart app.", Some(e.toString()))
        )
    }

  private def restart: Cmd[AppMsg] =
    tauri.process.relaunch().toFuture
      .pipe(Cmd.fromFuture)
      .map(Msg.Restarted(_).into)

  /////////////////////////////////////////////////////////////////////////////
  // Sub
  /////////////////////////////////////////////////////////////////////////////

  def progress(model: Model): Sub[AppMsg] =
    Sub.fromResource[AppMsg]("app-update-progress") { dispatch =>
      Resource.make(
        IO {
          model.appUpdate.downloadAndInstall(
            event =>
              event.event match {
                case "Started" =>
                  event.data.foreach(
                    _.contentLength.foreach(length =>
                      dispatch(Msg.Started(length).into)
                    )
                  )
                case "Progress" =>
                  event.data.foreach(
                    _.chunkLength.foreach(length =>
                      dispatch(Msg.Progress(length).into)
                    )
                  )
                case "Finished" => dispatch(Msg.Finished.into)
              },
            js.undefined
          )
          ()
        }
      )(_ => IO.fromFuture(IO(model.appUpdate.close().toFuture)).void)
    }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    if (PanelBuild.dialogs)
      Modal.shell(spec(model))
    else Modal.shell(
      dialogClasses = "app-update",
      closeButton = Some((classOf[Modal.AppUpdate], dispatch))
    )(
      h1()(
        Modal.spanTitleIcon("system_update_alt"),
        context.i18n.text.ModalAppUpdate_title
      )
    )(
      reactBody(model)
    )
  }

  private[subparts] def spec(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog =
    Modal.Dialog("app-update", "system_update_alt", context.i18n.text.ModalAppUpdate_title,
        body(model), Some(() => dispatch(Modal.Msg.CloseModal(classOf[Modal.AppUpdate]))))

  private def reactBody(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): ReactNode = {
    val text = context.i18n.text
    div(className := "dialog-body")(
      section(className := "update-details")(
        section(className := "message")(
          span()(
            text.ModalAppUpdate_beforeNewVersion,
            span(className := "version")(model.appUpdate.version),
            text.ModalAppUpdate_beforeCurrentVersion,
            span(className := "version")(model.appUpdate.currentVersion),
            ")"
          )
        ),
        div(className := "progress-bar")(
          html.progress(
            value := model.downloaded.toString(),
            max := model.contentLength.toString()
          )
        )
      ),
      div(className := "buttons")(
        Option.when(model.readyToRestart) {
          button(
            `type` := "button",
            disabled := !model.readyToRestart,
            aria - "busy" := model.restarting.toString(),
            onClick := (_ => dispatch(Msg.Restart))
          )(context.i18n.text.ModalAppUpdate_restart)
        }
      )
    )
  }

  private[subparts] def body(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    val text = context.i18n.text
    v.group()(
      v.section(v.className := "update-details")(
        v.section(v.className := "message")(
          v.span()(
            text.ModalAppUpdate_beforeNewVersion,
            v.span(v.className := "version")(model.appUpdate.version),
            text.ModalAppUpdate_beforeCurrentVersion,
            v.span(v.className := "version")(model.appUpdate.currentVersion),
            ")"
          )
        ),
        v.div(v.className := "progress-bar")(
          v.progress(
            v.valueAttr := model.downloaded.toString(),
            v.attr("max") := model.contentLength.toString()
          )()
        )
      ),
      v.div(v.className := "buttons")(
        Option.when(model.readyToRestart)(
          v.button(
            v.`type` := "button",
            v.ariaBusy := model.restarting.toString(),
            v.onClick := (_ => dispatch(Msg.Restart))
          )(text.ModalAppUpdate_restart)
        )
      )
    )
  }
}
