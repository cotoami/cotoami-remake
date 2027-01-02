package cotoami.subparts.modals

import scala.util.chaining._
import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.fui.{Browser, Cmd}
import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.i18n.DeleteOthersPrompt
import cotoami.subparts.{Modal, PanelBuild, PanelNodes}
import marubinotto.vdom.html as v

object ModalConfirm {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  type Message = String | DeleteOthersPrompt

  case class Model(
      message: Message,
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
    if (PanelBuild.dialogs) Modal.shell(spec(model))
    else Modal.view(
      dialogClasses = "confirm",
      closeButton = Some((modalType, dispatch))
    )(
      Fragment(
        Modal.spanTitleIcon("check_circle"),
        context.i18n.text.ModalConfirm_title
      )
    )(
      messageSection(model.message),
      div(className := "buttons")(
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

  private def messageSection(message: Message)(using dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "confirmation-message")(message match {
      case text: String => text
      case DeleteOthersPrompt(author, before, after) =>
        span(className := "delete-others-coto")(
          before, author.map(cotoami.subparts.PartsNode.spanNode), after
        )
    })

  private[subparts] def spec(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog = {
    val modalType = classOf[Modal.Confirm]
    val message = model.message
    Modal.Dialog("confirm", "check_circle", context.i18n.text.ModalConfirm_title,
      v.group()(
        v.section(v.className := "confirmation-message")(message match {
          case text: String => v.group()(text)
          case DeleteOthersPrompt(author, before, after) =>
            v.span(v.className := "delete-others-coto")(
              before, author.map(PanelNodes.profile), after
            )
        }),
        v.div(v.className := "buttons")(
          v.button(
            v.`type` := "button",
            v.className := "cancel contrast outline",
            v.onClick := (_ => dispatch(Modal.Msg.CloseModal(modalType)))
          )(context.i18n.text.Cancel),
          v.button(
            v.`type` := "button",
            v.onClick := (_ => dispatch(Msg.Confirm))
          )(context.i18n.text.OK)
        )
      ), Some(() => dispatch(Modal.Msg.CloseModal(modalType))))
  }
}
