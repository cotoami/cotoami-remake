package cotoami.subparts

import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.vdom.html as v
import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, Ito}
import cotoami.repository.Root
import cotoami.subparts.modeless.ModelessEditCoto
import cotoami.subparts.modeless.ModelessSubcoto

object ToolbarCoto {

  private[subparts] def controls(coto: Coto)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Seq[DetailTool] = {
    if (coto.isRepost) return Seq.empty

    val repo = context.repo
    Seq(
      Option.when(
        repo.cotos.anySelected &&
          !repo.cotos.isSelecting(coto.id) &&
          repo.canEditItos
      ) {
        DetailTool(
          classes = "new-ito",
          symbol = Ito.NewIconName,
          tip = Some(context.i18n.text.Ito),
          tipPlacement = "left",
          action = () => {
            dispatch(Modal.Msg.OpenModal(Modal.NewIto(coto.id)))
          }
        )
      },
      Option.when(repo.canPin(coto.id)) {
        DetailTool(
          classes = "pin-coto",
          symbol = "push_pin",
          tip = Some(context.i18n.text.Pin),
          tipPlacement = "left",
          disabled = repo.beingPinned(coto.id),
          action = () => {
            dispatch(AppMsg.Pin(coto.id))
          }
        )
      },
      Option.when(repo.nodes.canEdit(coto)) {
        DetailTool(
          classes = "edit-coto",
          symbol = "edit",
          tip = Option.when(
            !context.modeless.isOpen(ModelessEditCoto.DialogId)
          )(context.i18n.text.Edit),
          tipPlacement = "left",
          disabled = context.modeless.isOpen(ModelessEditCoto.DialogId),
          action = () => {
            dispatch(ModelessEditCoto.Msg.Open(coto))
          }
        )
      },
      Option.when(repo.canEditItos || repo.nodes.canEditItosIn(coto.nodeId)) {
        DetailTool(
          classes = "add-sub-coto",
          symbol = "add",
          tip = Option.when(!context.modeless.isOpen(ModelessSubcoto.DialogId))(
            context.i18n.text.WriteSubcoto
          ),
          tipPlacement = "left",
          disabled = context.modeless.isOpen(ModelessSubcoto.DialogId),
          action = () => {
            dispatch(ModelessSubcoto.Msg.Open(coto.id, None, None))
          }
        )
      },
      Option.when(repo.canRepost(coto.id)) {
        DetailTool(
          classes = "repost-coto",
          symbol = Coto.RepostIconName,
          tip = Some(context.i18n.text.Repost),
          tipPlacement = "left",
          action = () => {
            Modal.Repost(coto, repo) match {
              case Some(modal) => dispatch(Modal.Msg.OpenModal(modal))
              case None        => () // should be unreachable
            }
          }
        )
      },
      Option.when(repo.nodes.canPromote(coto)) {
        DetailTool(
          classes = "promote-to-cotonoma",
          symbol = "drive_folder_upload",
          tip = Some(context.i18n.text.Promote),
          tipPlacement = "left",
          action = () => {
            dispatch(Modal.Msg.OpenModal(Modal.Promote(coto)))
          }
        )
      },
      Option.when(repo.nodes.canDelete(coto) && !coto.isCotonoma) {
        DetailTool(
          classes = "delete-coto",
          symbol = "delete",
          tip = Some(context.i18n.text.Delete),
          tipPlacement = "left",
          action = () => {
            dispatch(
              Modal.Msg.OpenModal(
                Modal.Confirm(
                  if (repo.nodes.isSelf(coto.postedById))
                    context.i18n.text.ConfirmDeleteCoto
                  else
                    context.i18n.text.ConfirmDeleteOthersCoto(
                      repo.nodes.get(coto.postedById)
                    ),
                  Root.Msg.DeleteCoto(coto.id)
                )
              )
            )
          }
        )
      },
      Option.when(repo.itos.anyIto(coto.id)) {
        DetailTool(
          classes = "traverse",
          symbol = "arrow_forward",
          tip = Some(context.i18n.text.Traverse),
          tipPlacement = "left",
          action = () => {
            dispatch(SectionTraversals.Msg.OpenTraversal(coto.id))
          }
        )
      },
      Some(
        if (repo.cotos.isSelecting(coto.id))
          DetailTool(
            classes = "select-check-box",
            symbol = "check_box",
            tip = Some(context.i18n.text.Deselect),
            tipPlacement = "left",
            action = () => {
              dispatch(AppMsg.Deselect(coto.id))
            }
          )
        else
          DetailTool(
            classes = "select-check-box",
            symbol = "check_box_outline_blank",
            tip = Some(context.i18n.text.Select),
            tipPlacement = "left",
            action = () => {
              dispatch(AppMsg.Select(coto.id))
            }
          )
      )
    ).flatten

  }

  def apply(
      coto: Coto,
      detail: Boolean = false
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): Option[ReactNode] = {
    val buttons = controls(coto)
    Option.when(!buttons.isEmpty) {
      if (detail && PanelBuild.dialogs)
        PanelNodes.sectionHost(("coto-toolbar", v.group()(buttons.map(_.view))))
      else section(className := "coto-toolbar")(buttons.map(_.react)*)
    }
  }
}
