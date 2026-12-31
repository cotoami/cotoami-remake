package cotoami.subparts.modals

import marubinotto.react.{Fragment, ReactNode, VDomHost}
import marubinotto.vdom.html as v
import marubinotto.react.html._

import cotoami.{Into, Msg => AppMsg}
import cotoami.models.Node
import cotoami.subparts.{Modal, PanelBuild, PartsNode}
import cotoami.subparts.modeless.ModelessNodeProfile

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
    Modal.shell(
      dialogClasses = "new-password",
      closeButton = Some((modalType, dispatch))
    )(
      Fragment(
        Modal.spanTitleIcon("key"),
        model.title
      )
    )(
      if (PanelBuild.newPassword) candidate(model)
      else reactBody(model)
    )
  }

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

  private def candidate(model: Model)(using dispatch: Into[AppMsg] => Unit): ReactNode =
    VDomHost("dialog-body", v.group()(
      model.principalNode.map { node =>
        v.section(v.className := "principal-node")(
          v.span(
            v.className := "node",
            v.onClick := (_ => dispatch(ModelessNodeProfile.Msg.Open(node.id)))
          )(
            v.Tag("img")(
              v.className := "node-icon",
              v.attr("alt") := node.name,
              v.attr("src") := node.iconUrl
            )(),
            v.span(v.className := "name")(node.name)
          )
        )
      },
      v.section(v.className := "password")(
        v.input(
          v.attr("type") := "text",
          v.attr("readonly") := "",
          v.value := model.password
        )
      ),
      v.section(v.className := "message")(model.message),
      v.div(v.className := "buttons")(
        v.button(
          v.attr("type") := "button",
          v.onClick := (_ => dispatch(Modal.Msg.CloseModal(classOf[Modal.NewPassword])))
        )("OK")
      )
    ))
}
