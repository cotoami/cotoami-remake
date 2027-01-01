package cotoami.subparts.modeless

import marubinotto.react.{ReactNode, VDomHost}
import marubinotto.vdom.html as v
import marubinotto.react.html._

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Id, Node}
import cotoami.subparts.modals.ModalSetOwnerPassword
import cotoami.subparts.forms.field
import cotoami.subparts.{Modal, PanelBuild}

object FieldOwnerPassword {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(nodeId: Id[Node])

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode = {
    val nodes = context.repo.nodes
    Option.when(
      nodes.isSelf(model.nodeId) && nodes.isLocal(model.nodeId) &&
        context.hasOwnerPassword
    ) {
      val text = context.i18n.text
      def open(): Unit =
        dispatch(Modal.Msg.OpenModal(
          Modal.SetOwnerPassword(ModalSetOwnerPassword.Model(changing = true))
        ))

      if (PanelBuild.dialogs)
        VDomHost("field owner-password", v.group()(
          v.section(v.className := "field-name")(text.FieldOwnerPassword),
          v.section(v.className := "field-content")(
            v.button(
              v.`type` := "button",
              v.className := "contrast outline",
              v.onClick := (_ => open())
            )(text.Owner_change)
          )
        ))
      else
        field(name = text.FieldOwnerPassword, classes = "owner-password")(
          button(
            `type` := "button",
            className := "contrast outline",
            onClick := (_ => open())
          )(text.Owner_change)
        )
    }
  }
}
