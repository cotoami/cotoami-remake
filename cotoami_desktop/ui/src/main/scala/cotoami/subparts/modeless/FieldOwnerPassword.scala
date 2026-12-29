package cotoami.subparts.modeless

import marubinotto.react.ReactNode
import marubinotto.react.html._

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Id, Node}
import cotoami.subparts.modals.ModalSetOwnerPassword
import cotoami.subparts.forms.field
import cotoami.subparts.Modal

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
      field(name = text.FieldOwnerPassword, classes = "owner-password")(
        button(
          `type` := "button",
          className := "contrast outline",
          onClick := (_ =>
            dispatch(
              Modal.Msg.OpenModal(
                Modal.SetOwnerPassword(
                  ModalSetOwnerPassword.Model(changing = true)
                )
              )
            )
          )
        )(text.Owner_change)
      )
    }
  }
}
