package cotoami.subparts.modals

import marubinotto.react.ReactNode
import marubinotto.vdom.html as v
import marubinotto.react.html._

import cotoami.{Into, Msg => AppMsg}
import cotoami.models.Node
import cotoami.subparts.{Modal, PanelBuild, PanelNodes, PartsNode}

object ModalNewPassword {

  case class Model(
      title: String,
      message: String,
      principalNode: Option[Node],
      password: String
  )

  def apply(
      model: Model
  )(using dispatch: Into[AppMsg] => Unit): ReactNode = {
    val modalType = classOf[Modal.NewPassword]
    if (PanelBuild.newPassword) Modal.shell(spec(model))
    else Modal.shell(
      dialogClasses = "new-password",
      closeButton = Some((modalType, dispatch))
    )(
      h1()(
        Modal.spanTitleIcon("key"),
        model.title
      )
    )(
      reactBody(model)
    )
  }

  private[subparts] def spec(model: Model)(using
      dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog =
    Modal.Dialog("new-password", "key", model.title, candidate(model),
      Some(() => dispatch(Modal.Msg.CloseModal(classOf[Modal.NewPassword]))))

  private def reactBody(model: Model)(using dispatch: Into[AppMsg] => Unit): ReactNode =
    div(className := "dialog-body")(
      model.principalNode.map(node =>
        section(className := "principal-node")(
          PartsNode.spanNode(node)
        )
      ),
      section(className := "password")(
        input(
          `type` := "text",
          readOnly := true,
          value := model.password
        )
      ),
      section(className := "message")(model.message),
      div(className := "buttons")(
        button(
          `type` := "button",
          onClick := (_ => dispatch(Modal.Msg.CloseModal(classOf[Modal.NewPassword])))
        )("OK")
      )
    )

  private def candidate(model: Model)(using dispatch: Into[AppMsg] => Unit): marubinotto.vdom.VNode =
    v.group()(
      model.principalNode.map { node =>
        v.section(v.className := "principal-node")(
          PanelNodes.profile(node)
        )
      },
      v.section(v.className := "password")(
        v.input(
          v.`type` := "text",
          v.readOnly := true,
          v.value := model.password
        )
      ),
      v.section(v.className := "message")(model.message),
      v.div(v.className := "buttons")(
        v.button(
          v.`type` := "button",
          v.onClick := (_ => dispatch(Modal.Msg.CloseModal(classOf[Modal.NewPassword])))
        )("OK")
      )
    )
}
