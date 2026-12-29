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
  ): ReactNode =
    Option.when(context.repo.nodes.isSelf(model.nodeId) && context.repo.nodes.isLocal(model.nodeId)) {
      fieldOwnerPassword(model)
    }

  private def fieldOwnerPassword(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    {
      val text = context.i18n.text
      val changing = context.hasOwnerPassword
      field(name = text.FieldOwnerPassword, classes = "owner-password")(
        span()(if (changing) text.Owner_configured else text.Owner_unset),
        button(
          `type` := "button",
          className := "reset-password contrast outline",
          onClick := (_ => dispatch(Modal.Msg.OpenModal(
            Modal.SetOwnerPassword(ModalSetOwnerPassword.Model(changing = changing))
          )))
        )(if (changing) text.Owner_change else text.Owner_set)
      )
    }
}
