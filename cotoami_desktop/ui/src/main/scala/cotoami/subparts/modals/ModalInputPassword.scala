package cotoami.subparts.modals

import scala.util.chaining._

import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.fui.{Browser, Cmd}
import cotoami.{Into, Msg => AppMsg}
import cotoami.models.Node
import cotoami.subparts.{Modal, PartsNode}

object ModalInputPassword {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      msgOnSubmit: String => AppMsg,
      title: String,
      message: Option[String] = None,
      targetNode: Option[Node] = None,
      error: Option[String] = None,
      passwordInput: String = "",
      submitting: Boolean = false
  ) {
    def readyToSubmit: Boolean = !submitting && passwordInput.nonEmpty

    def createMsg: AppMsg = msgOnSubmit(passwordInput)
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.InputPasswordMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case class PasswordInput(password: String) extends Msg
    case object Submit extends Msg
  }

  def update(msg: Msg, model: Model): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.PasswordInput(password) =>
        (model.copy(passwordInput = password, error = None), Cmd.none)

      case Msg.Submit if !model.readyToSubmit => (model, Cmd.none)

      case Msg.Submit =>
        (
          model.copy(submitting = true),
          Cmd.Batch(
            Browser.send(model.createMsg),
            Modal.close(classOf[Modal.InputPassword])
          )
        )
    }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(
      model: Model
  )(using dispatch: Into[AppMsg] => Unit): ReactNode = {
    val modalType = classOf[Modal.InputPassword]
    Modal.view(
      dialogClasses = "input-password",
      closeButton = Some((modalType, dispatch)),
      error = model.error
    )(
      Fragment(
        Modal.spanTitleIcon("key"),
        model.title
      )
    )(
      model.targetNode.map(node =>
        section(className := "target-node")(
          PartsNode.spanNode(node)
        )
      ),
      model.message.map(section(className := "message")(_)),
      form(
        onSubmit := (e => {
          e.preventDefault()
          if (model.readyToSubmit) dispatch(Msg.Submit)
        })
      )(
        section(className := "input-password")(
          input(
            `type` := "password",
            value := model.passwordInput,
            onChange := (e => dispatch(Msg.PasswordInput(e.currentTarget.value)))
          )
        ),
        div(className := "buttons")(
          button(
            `type` := "button",
            className := "cancel contrast outline",
            onClick := (_ => dispatch(Modal.Msg.CloseModal(modalType)))
          )("Cancel"),
          button(
            `type` := "submit",
            disabled := !model.readyToSubmit,
            aria - "busy" := model.submitting.toString()
          )("OK")
        )
      )
    )
  }
}
