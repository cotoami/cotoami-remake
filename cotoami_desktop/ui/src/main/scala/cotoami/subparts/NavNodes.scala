package cotoami.subparts

import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.vdom.{VNode, html as v}
import marubinotto.react.{FunctionalComponent, VDomHost}
import marubinotto.optionalClasses
import marubinotto.components.{materialSymbol, materialSymbolFilled, toolButton}

import cotoami.{Context, Into, Model, Msg => AppMsg}
import cotoami.models.{Node, UiState}
import cotoami.repository.Nodes

object NavNodes {
  final val PaneName = "nav-nodes"

  private[subparts] def view(model: Model, ui: UiState)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): VNode = {
    val folded = !ui.paneOpened(PaneName)
    v.nav(v.className := (if (folded) "nodes pane folded" else "nodes pane"),
      v.ariaLabel := "Nodes",
      v.onClick := (_ => if (folded) dispatch(AppMsg.SetPaneOpen(PaneName, true))))(contents(model.repo.nodes))
  }

  def apply(
      model: Model,
      uiState: UiState
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val nodes = model.repo.nodes
    val folded = !uiState.paneOpened(PaneName)
    val css = optionalClasses(Seq(("nodes pane", true), ("folded", folded)))
    def expand(): Unit = if (folded) dispatch(AppMsg.SetPaneOpen(PaneName, true))
    if (PanelBuild.navigation)
      host(Props(css, () => expand(), contents(nodes)))
    else nav(
      className := css,
      aria - "label" := "Nodes",
      onClick := (_ => expand())
    )(
      paneToggle(PaneName),
      buttonSwitchBack(nodes),
      div(
        className := optionalClasses(
          Seq(
            ("button-all", true),
            ("read-trackable", true),
            ("focused", nodes.focused.isEmpty)
          )
        )
      )(
        button(
          className := optionalClasses(
            Seq(
              ("all", true),
              ("default", true),
              ("focusable", true),
              ("focused", nodes.focused.isEmpty)
            )
          ),
          data - "tooltip" := context.i18n.text.NavNodes_allNodes,
          data - "placement" := "right",
          disabled := nodes.focused.isEmpty,
          onClick := (_ => dispatch(AppMsg.UnfocusNode))
        )(
          materialSymbol("stacks")
        ),
        Option.when(nodes.anyUnreadPosts)(
          materialSymbolFilled("brightness_1", "unread-mark")
        )
      ),
      div(className := "separator")(),
      toolButton(
        symbol = "add",
        tip = Some(context.i18n.text.NavNodes_addNode),
        tipPlacement = "right",
        classes = "add",
        onClick = _ => dispatch(Modal.Msg.OpenModal(Modal.Incorporate()))
      ),
      ul(className := "nodes")(
        nodes.self.map(node =>
          li(className := "self", key := node.id.uuid)(
            buttonNode(node, nodes.anyUnreadPostsInSelf, nodes)
          )
        ),
        nodes.parentNodes.map(node =>
          li(className := "parent", key := node.id.uuid)(
            buttonNode(node, nodes.parents.anyUnreadPostsIn(node.id), nodes)
          )
        )
      )
    )
  }

  private def buttonSwitchBack(
      nodes: Nodes
  )(using dispatch: Into[AppMsg] => Unit): ReactNode =
    (nodes.isSelfRemote, nodes.self, nodes.local) match {
      case (true, Some(selfNode), Some(localNode)) =>
        Some(
          Fragment(
            button(
              className := "node default switch-back",
              data - "tooltip" := s"Back to ${localNode.name}",
              data - "placement" := "right",
              onClick := (_ =>
                dispatch(
                  Modal.Msg.OpenModal(
                    Modal.SwitchNode(selfNode, localNode)
                  )
                )
              )
            )(
              PartsNode.imgNode(localNode, "local"),
              PartsNode.imgNode(selfNode, "self")
            ),
            div(className := "separator")()
          )
        )
      case _ => None
    }

  private def buttonNode(
      node: Node,
      anyUnreadPosts: Boolean,
      nodes: Nodes
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val status = nodes.parentStatus(node.id)
      .flatMap(ViewConnectionStatus(_).onlyIfNotConnected)
    val tooltip =
      status.map(s => s"${node.name} (${s.title})").getOrElse(node.name)
    val focused = nodes.isFocusing(node.id)
    div(
      className := optionalClasses(
        Seq(
          ("button-node", true),
          ("read-trackable", true),
          ("focused", focused)
        )
      )
    )(
      button(
        className := optionalClasses(
          Seq(
            ("node", true),
            ("default", true),
            ("focusable", true),
            ("focused", focused)
          )
        ),
        disabled := focused,
        data - "tooltip" := tooltip,
        data - "placement" := "right",
        onClick := (_ => dispatch(AppMsg.FocusNode(node.id)))
      )(
        PartsNode.imgNode(node),
        status.map(s => span(className := s"status ${s.className}")(s.icon))
      ),
      Option.when(anyUnreadPosts)(
        materialSymbolFilled("brightness_1", "unread-mark")
      )
    )
  }
  private case class Props(css: String, expand: () => Unit, view: VNode)

  private lazy val host = FunctionalComponent[Props] { props =>
    nav(
      ref := VDomHost.useHost[org.scalajs.dom.HTMLElement](props.view),
      className := props.css,
      aria - "label" := "Nodes",
      onClick := (_ => props.expand())
    )()
  }

  private def contents(nodes: Nodes)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): VNode = {
    import PanelNodes.{icon, image}
    def focusButton(css: String, tip: String, focused: Boolean, unread: Boolean)(
        action: => AppMsg
    )(children: v.Child*) = {
      val suffix = if (focused) " focused" else ""
      v.div(v.className := s"button-$css read-trackable$suffix")(
        v.button(
          v.className := s"$css default focusable$suffix",
          v.disabled := focused,
          v.dataTooltip := tip,
          v.dataPlacement := "right",
          v.onClick := (_ => if (!focused) dispatch(action))
        )(children*),
        Option.when(unread)(
          v.span(v.className := "material-symbols font-fill unread-mark")("brightness_1")
        )
      )
    }

    def row(node: Node, css: String, unread: Boolean) = {
      val status = nodes.parentStatus(node.id).flatMap(ViewConnectionStatus(_).onlyIfNotConnected)
      val tip = status.fold(node.name)(s => s"${node.name} (${s.title})")
      v.li(v.key := node.id.uuid, v.className := css)(
        focusButton("node", tip, nodes.isFocusing(node.id), unread)(AppMsg.FocusNode(node.id))(
          image(node),
          status.map(s => v.span(v.className := s"status ${s.className}")(PartsNode.statusIcon(s)))
        )
      )
    }

    val back = for {
      self <- nodes.self if nodes.isSelfRemote
      local <- nodes.local
    } yield v.group()(
      v.button(
        v.className := "node default switch-back",
        v.dataTooltip := s"Back to ${local.name}",
        v.dataPlacement := "right",
        v.onClick := (_ => dispatch(Modal.Msg.OpenModal(Modal.SwitchNode(self, local))))
      )(image(local, "local"), image(self, "self")),
      v.div(v.className := "separator")()
    )
    v.group()(
      v.div(v.className := "pane-toggle")(
        PanelNodes.toggleButtons(open => dispatch(AppMsg.SetPaneOpen(PaneName, open)))
      ),
      back,
      focusButton("all", context.i18n.text.NavNodes_allNodes, nodes.focused.isEmpty,
        nodes.anyUnreadPosts)(AppMsg.UnfocusNode)(icon("stacks")),
      v.div(v.className := "separator")(),
      v.button(
        v.className := "default tool add",
        v.dataTooltip := context.i18n.text.NavNodes_addNode,
        v.dataPlacement := "right",
        v.onMouseOver := (_.stopPropagation()),
        v.onClick := (_ => dispatch(Modal.Msg.OpenModal(Modal.Incorporate())))
      )(icon("add")),
      v.ul(v.className := "nodes")(
        nodes.self.map(row(_, "self", nodes.anyUnreadPostsInSelf)),
        nodes.parentNodes.map(n => row(n, "parent", nodes.parents.anyUnreadPostsIn(n.id)))
      )
    )
  }
}
