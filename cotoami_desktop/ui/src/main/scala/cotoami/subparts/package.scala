package cotoami

import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._
import marubinotto.react.SyntheticKeyboardEvent

import cotoami.{Msg => AppMsg}
import cotoami.repository.Nodes

package object subparts {

  def paneToggle(
      paneName: String
  )(using dispatch: AppMsg => Unit): ReactNode =
    paneButtons(open => dispatch(AppMsg.SetPaneOpen(paneName, open)))

  private[subparts] def paneButtons(setOpen: Boolean => Unit): ReactNode =
    if (PanelBuild.navigation)
      marubinotto.react.VDomHost("pane-toggle", PanelNodes.toggleButtons(setOpen))
    else
      marubinotto.components.paneToggle(
        onFoldClick = () => setOpen(false),
        onUnfoldClick = () => setOpen(true)
      )

  val EnterKey = "Enter"

  def detectCtrlEnter[T](e: SyntheticKeyboardEvent[T]): Boolean =
    e.key == EnterKey && (e.ctrlKey || e.metaKey) &&
      !e.repeat && !e.nativeEvent.isComposing && e.nativeEvent.keyCode != 229

  def sectionClientNodesCount(
      clientCount: Double,
      nodes: Nodes
  )(using
      context: Context
  ): ReactNode = {
    val connecting = nodes.activeClients.count
    section(className := "client-nodes-count")(
      Option.when(connecting > 0) {
        Fragment(
          code(className := "connecting")(
            nodes.activeClients.count
          ),
          context.i18n.text.ModalClients_connecting,
          span(className := "separator")("/")
        )
      },
      code(className := "nodes")(clientCount),
      context.i18n.text.ModalClients_nodes
    )
  }
}
