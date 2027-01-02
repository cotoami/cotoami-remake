package cotoami.subparts

import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.optionalClasses
import marubinotto.components.{SplitPane, SplitView}
import marubinotto.vdom.{VNode, html as v}

import cotoami.{Context, Into, Model, Msg => AppMsg}
import cotoami.models.UiState

object AppBody {

  private[cotoami] def view(model: Model, timeline: TimelineView)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): VNode = {
    lazy val ui = model.uiState.get
    lazy val lists = new ArticleLists(timeline)
    def send(msg: AppMsg): Unit = dispatch(msg)
    frame(model)(
      NavNodes.view(model, ui),
      NavCotonomas.view(model.navCotonomas, model.nodeTools, model.repo.nodes.current.get),
      AppMain.frame(ui, model.stockBrowser.opened, PaneFlow.view(model, ui, timeline),
        PaneStock.view(model, ui, lists))(using send),
      v.section(v.className := "search header-and-body fill")(PaneSearch.content(model.search, lists))
    )(using send)
  }

  def apply(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    div(
      id := "app-body",
      className := optionalClasses(
        Seq(
          ("body", true),
          ("search-active", model.search.active)
        )
      )
    )(
      (model.uiState, model.repo.nodes.self) match {
        case (Some(uiState), Some(_)) => Some(content(model, uiState))
        case _                        => None
      }
    )

  private def content(
      model: Model,
      uiState: UiState
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    Fragment(
      NavNodes(model, uiState),
      SplitPane(
        vertical = true,
        initialPrimarySize = uiState.paneSizes.getOrElse(
          NavCotonomas.PaneName,
          NavCotonomas.DefaultWidth
        ),
        resizable = uiState.paneOpened(NavCotonomas.PaneName),
        className = Some("main-split-pane"),
        onPrimarySizeChanged = Some((newSize) =>
          dispatch(AppMsg.ResizePane(NavCotonomas.PaneName, newSize))
        ),
        primary = SplitPane.Primary.Props(
          className = Some(
            optionalClasses(
              Seq(
                ("pane", true),
                ("folded", !uiState.paneOpened(NavCotonomas.PaneName))
              )
            )
          ),
          onClick = Option.when(!uiState.paneOpened(NavCotonomas.PaneName)) {
            () => dispatch(AppMsg.SetPaneOpen(NavCotonomas.PaneName, true))
          }
        )(
          paneToggle(NavCotonomas.PaneName),
          model.repo.nodes.current.map(
            NavCotonomas(model.navCotonomas, model.nodeTools)
          )
        ),
        secondary = SplitPane.Secondary.Props()(
          AppMain(model, uiState)
        )
      ),
      Option.when(model.search.active) {
        PaneSearch(model.search)
      }
    )

  private[subparts] def frame(model: Model)(
      nodes: => VNode, rooms: => VNode, mainView: => VNode, search: => VNode
  )(using send: AppMsg => Unit): VNode =
    v.div(v.id := "app-body",
      v.className := (if (model.search.active) "body search-active" else "body"))(
      model.uiState.filter(_ => model.repo.nodes.self.isDefined).map { ui =>
        val name = NavCotonomas.PaneName
        val open = ui.paneOpened(name)
        def toggle(value: Boolean): Unit = send(AppMsg.SetPaneOpen(name, value))
        v.group()(
          nodes,
          SplitView(
            SplitView.Layout(vertical = true,
              initialPrimarySize = ui.paneSizes.getOrElse(name, NavCotonomas.DefaultWidth),
              resizable = open, css = "main-split-pane",
              onPrimarySizeChanged = n => send(AppMsg.ResizePane(name, n))),
            SplitView.Pane(v.group()(
              PanelNodes.paneToggle(toggle),
              model.repo.nodes.current.map(_ => rooms)
            ), if (open) "pane" else "pane folded", Option.when(!open)(() => toggle(true))),
            SplitView.Pane(mainView)
          ),
          Option.when(model.search.active)(search)
        )
      }
    )
}
