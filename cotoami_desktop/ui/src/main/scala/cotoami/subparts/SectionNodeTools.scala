package cotoami.subparts

import marubinotto.fui.toCmd
import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.fui.Cmd
import marubinotto.components.toolButton

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Id, Node, ServerNode}
import cotoami.backend.{ErrorJson, ServerNodeBackend}
import cotoami.subparts.modeless.ModelessNodeProfile

object SectionNodeTools {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      togglingSync: Boolean = false
  )

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.SectionNodeToolsMsg(this)
  }

  object Msg {
    case class SetSyncDisabled(id: Id[Node], disable: Boolean) extends Msg
    case class SyncToggled(result: Either[ErrorJson, ServerNode]) extends Msg
  }

  def update(msg: Msg, model: Model): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.SetSyncDisabled(id, disable) =>
        (
          model.copy(togglingSync = true),
          ServerNodeBackend.edit(id, Some(disable), None, None).toCmd
            .map(Msg.SyncToggled(_).into)
        )

      case Msg.SyncToggled(result) =>
        (
          model.copy(togglingSync = false),
          result match {
            case Right(_) => Cmd.none
            case Left(e)  => cotoami.error("Failed to disable parent sync.", e)
          }
        )
    }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(
      node: Node,
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val repo = context.repo
    val status = repo.nodes.parentStatus(node.id)
    val statusView = status.map(ViewConnectionStatus(_))
    section(className := "node-tools")(
      statusView.map(PartsNode.detailsConnectionStatus),
      div(className := "tools")(
        status.map(status => {
          val syncDisabled = status.disabled
          Fragment(
            span(
              className := "sync-switch",
              data - "tooltip" := (
                if (syncDisabled) context.i18n.text.SectionNodeTools_enableSync
                else context.i18n.text.SectionNodeTools_disableSync
              ),
              data - "placement" := "bottom"
            )(
              input(
                `type` := "checkbox",
                role := "switch",
                checked := !syncDisabled,
                disabled := model.togglingSync,
                onChange := (_ =>
                  dispatch(Msg.SetSyncDisabled(node.id, !syncDisabled))
                )
              )
            ),
            span(className := "separator")()
          )
        }),
        toolButton(
          symbol = "settings",
          tip = Some(context.i18n.text.Node_settings),
          classes = "settings",
          onClick = _ => dispatch(ModelessNodeProfile.Msg.Open(node.id))
        ),
        PartsNode.buttonSwitchNode(node)
      )
    )
  }
  private[subparts] def view(node: Node, model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    import marubinotto.vdom.html as v
    val nodes = context.repo.nodes
    val status = nodes.parentStatus(node.id)
    val text = context.i18n.text
    v.section(v.className := "node-tools")(
      status.map(s => PartsNode.statusView(ViewConnectionStatus(s))),
      v.div(v.className := "tools")(
        status.map { s =>
          val tip = if (s.disabled) text.SectionNodeTools_enableSync else text.SectionNodeTools_disableSync
          v.group()(
            v.span(
              v.className := "sync-switch",
              v.attr("data-tooltip") := tip,
              v.attr("data-placement") := "bottom"
            )(PanelNodes.switch(!s.disabled, model.togglingSync)(
              dispatch(Msg.SetSyncDisabled(node.id, !s.disabled))
            )),
            v.span(v.className := "separator")()
          )
        },
        PanelNodes.tool("settings", "settings", text.Node_settings)(
          dispatch(ModelessNodeProfile.Msg.Open(node.id))
        ),
        nodes.self.filter(_ => !nodes.isSelfRemote && nodes.isOwnerOf(node.id)).map { self =>
          PanelNodes.tool("switch-node", Node.SwitchIconName, text.ModalSwitchNode_title)(
            dispatch(Modal.Msg.OpenModal(Modal.SwitchNode(self, node)))
          )
        }
      )
    )
  }
}
