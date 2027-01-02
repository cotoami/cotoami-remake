package cotoami.subparts

import scala.util.chaining._

import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.optionalClasses
import marubinotto.fui.Cmd
import marubinotto.libs.tauri
import marubinotto.components.{SplitPane, SplitView}
import marubinotto.vdom.{VNode, html as v}

import cotoami.{Context, Into, Model, Msg => AppMsg}
import cotoami.models.UiState

object AppMain {

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.AppMainMsg(this)
  }

  object Msg {
    case class SetPaneFlowOpen(open: Boolean) extends Msg
    case class SetPaneStockOpen(open: Boolean) extends Msg
  }

  def update(msg: Msg)(uiState: UiState): (UiState, Cmd[AppMsg]) =
    msg match {
      case Msg.SetPaneFlowOpen(open) =>
        setPaneOpen(uiState, PaneFlow.PaneName, open)

      case Msg.SetPaneStockOpen(open) =>
        setPaneOpen(uiState, PaneStock.PaneName, open)
    }

  private def setPaneOpen(
      orgState: UiState,
      name: String,
      open: Boolean
  ): (UiState, Cmd[AppMsg]) = {
    if (orgState.paneOpened(name) == open) {
      // the pane state won't change
      return (orgState, Cmd.none)
    }

    orgState
      .setPaneOpen(name, open)
      .pipe { newState =>
        (
          newState.paneOpened(PaneFlow.PaneName),
          newState.paneOpened(PaneStock.PaneName)
        ) match {
          case (false, false) =>
            // Can't fold both panes at the same time
            orgState
          case (true, true) =>
            if (orgState.paneOpened(PaneFlow.PaneName))
              // Retain the width of flow-pane when opening stock-pane
              newState.resizePane(
                PaneFlow.PaneName,
                PaneFlow.currentWidth.toInt
              )
            else
              newState
          case _ => newState
        }
      }
      .pipe { state =>
        (
          state,
          state.save ++
            resizeWindow(name, open, state)
        )
      }
  }

  def resizeWindow(
      name: String,
      open: Boolean,
      uiState: UiState
  ): Cmd[Nothing] = {
    val foldedPaneWidth = 16
    val deltaWidth: Double = (name, open) match {
      case (PaneFlow.PaneName, true) =>
        PaneFlow.widthIn(uiState) - foldedPaneWidth
      case (PaneFlow.PaneName, false) =>
        -1 * (PaneFlow.currentWidth - foldedPaneWidth)
      case (PaneStock.PaneName, true) =>
        PaneStock.DefaultWidth - foldedPaneWidth
      case (PaneStock.PaneName, false) =>
        -1 * (PaneStock.currentWidth - foldedPaneWidth)
      case _ => 0
    }
    if (deltaWidth != 0)
      Cmd.exec(
        cats.effect.IO.fromFuture(
          cats.effect.IO(tauri.resizeWindow(deltaWidth, 0))
        ).attempt
      )
    else
      Cmd.none
  }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(
      model: Model,
      uiState: UiState
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val flowOpened = uiState.paneOpened(PaneFlow.PaneName)
    val stockOpened = uiState.paneOpened(PaneStock.PaneName)
    marubinotto.react.html.main(className := "fill")(
      SplitPane(
        vertical = true,
        reverse = uiState.reverseMainPanes,
        initialPrimarySize = uiState.paneSizes.getOrElse(
          PaneFlow.PaneName,
          PaneFlow.DefaultWidth
        ),
        resizable = flowOpened && stockOpened,
        className = Some("main"),
        onPrimarySizeChanged = Some(newSize =>
          dispatch(AppMsg.ResizePane(PaneFlow.PaneName, newSize))
        ),
        primary = SplitPane.Primary.Props(
          className = Some(
            optionalClasses(
              Seq(
                ("flow", true),
                ("pane", true),
                ("folded", !flowOpened),
                ("occupying", flowOpened && !stockOpened)
              )
            )
          ),
          onClick = Option.when(!flowOpened) { () =>
            dispatch(Msg.SetPaneFlowOpen(true))
          }
        )(
          Option.when(stockOpened)(flowPaneToggle),
          PaneFlow(model, uiState)
        ),
        secondary = SplitPane.Secondary.Props(
          className = Some(
            optionalClasses(
              Seq(
                ("stock", true),
                ("pane", true),
                ("folded", !stockOpened),
                ("map-opened", uiState.geomapOpened),
                (
                  "map-opened-vert",
                  uiState.geomapOpened && uiState.mapVertical
                ),
                (
                  "map-opened-hor",
                  uiState.geomapOpened && !uiState.mapVertical
                )
              )
            )
          ),
          onClick = Option.when(!stockOpened) { () =>
            dispatch(Msg.SetPaneStockOpen(true))
          }
        )(
          Option.when(flowOpened && !model.stockBrowser.opened)(
            stockPaneToggle
          ),
          PaneStock(model, uiState)
        )
      ).withKey(paneStateAsString(uiState))
    )
  }

  private def paneStateAsString(uiState: UiState): String =
    uiState.paneOpened(PaneFlow.PaneName).toString() ++
      uiState.paneOpened(PaneStock.PaneName).toString()

  private[subparts] def flowPaneToggle(using dispatch: AppMsg => Unit): ReactNode =
    paneButtons(open => dispatch(Msg.SetPaneFlowOpen(open).into))

  private[subparts] def stockPaneToggle(using dispatch: AppMsg => Unit): ReactNode =
    paneButtons(open => dispatch(Msg.SetPaneStockOpen(open).into))

  private[subparts] def frame(ui: UiState, browserOpen: Boolean, flow: VNode, stock: VNode)(
      using send: AppMsg => Unit
  ): VNode = {
    val flowOpen = ui.paneOpened(PaneFlow.PaneName)
    val stockOpen = ui.paneOpened(PaneStock.PaneName)
    def setFlow(open: Boolean): Unit = send(Msg.SetPaneFlowOpen(open).into)
    def setStock(open: Boolean): Unit = send(Msg.SetPaneStockOpen(open).into)
    v.main(v.className := "fill")(
      v.group(Some(paneStateAsString(ui)))(
        SplitView(
          SplitView.Layout(vertical = true,
            initialPrimarySize = ui.paneSizes.getOrElse(PaneFlow.PaneName, PaneFlow.DefaultWidth),
            reverse = ui.reverseMainPanes, resizable = flowOpen && stockOpen, css = "main",
            onPrimarySizeChanged = n => send(AppMsg.ResizePane(PaneFlow.PaneName, n))),
          SplitView.Pane(v.group()(
            Option.when(stockOpen)(PanelNodes.paneToggle(setFlow)), flow
          ), optionalClasses(Seq("flow pane" -> true, "folded" -> !flowOpen,
            "occupying" -> (flowOpen && !stockOpen))), Option.when(!flowOpen)(() => setFlow(true))),
          SplitView.Pane(v.group()(
            Option.when(flowOpen && !browserOpen)(PanelNodes.paneToggle(setStock)), stock
          ), optionalClasses(Seq("stock pane" -> true, "folded" -> !stockOpen,
            "map-opened" -> ui.geomapOpened,
            "map-opened-vert" -> (ui.geomapOpened && ui.mapVertical),
            "map-opened-hor" -> (ui.geomapOpened && !ui.mapVertical))),
            Option.when(!stockOpen)(() => setStock(true)))
        )
      )
    )
  }
}
