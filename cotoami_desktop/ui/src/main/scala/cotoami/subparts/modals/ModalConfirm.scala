package cotoami.subparts.modals

import scala.util.chaining._
import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.fui.{Browser, Cmd}
import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.subparts.Modal

import cotoami.subparts.PanelBuild
import marubinotto.vdom.html as v

object ModalConfirm {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      message: ReactNode,
      msgOnConfirm: AppMsg
  )

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.ConfirmMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case object Confirm extends Msg
  }

  def update(msg: Msg, model: Model): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.Confirm =>
        (
          model,
          Cmd.Batch(
            Browser.send(model.msgOnConfirm),
            Modal.close(classOf[Modal.Confirm])
          )
        )
    }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val modalType = classOf[Modal.Confirm]
    Modal.view(
      dialogClasses = "confirm",
      closeButton = Some((modalType, dispatch))
    )(
      Fragment(
        Modal.spanTitleIcon("check_circle"),
        context.i18n.text.ModalConfirm_title
      )
    )(
      section(className := "confirmation-message")(model.message),
      if (PanelBuild.dialogs)
        marubinotto.react.VDomHost("buttons", v.group()(
          v.button(
            v.attr("type") := "button",
            v.className := "cancel contrast outline",
            v.onClick := (_ => dispatch(Modal.Msg.CloseModal(modalType)))
          )(context.i18n.text.Cancel),
          v.button(
            v.attr("type") := "button",
            v.onClick := (_ => dispatch(Msg.Confirm))
          )(context.i18n.text.OK)
        ))
      else div(className := "buttons")(
        button(
          `type` := "button",
          className := "cancel contrast outline",
          onClick := (_ => dispatch(Modal.Msg.CloseModal(modalType)))
        )(context.i18n.text.Cancel),
        button(
          `type` := "button",
          onClick := (_ => dispatch(Msg.Confirm))
        )(context.i18n.text.OK)
      )
    )
  }
}
