package cotoami.subparts

import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.vdom.html as v
import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Ito, OrderContext}
import cotoami.repository.Root

object ToolbarReorder {

  private[subparts] def controls(ito: Ito, order: OrderContext, reordering: Boolean)(
      using dispatch: Into[AppMsg] => Unit
  ): Seq[DetailTool] =
      Seq(
        DetailTool(
          classes = "move-to-top",
          symbol = "vertical_align_top",
          disabled = order.isFirst || reordering,
          action = () => {
            dispatch(Root.Msg.ChangeOrder(ito, 1))
          }
        ),
        DetailTool(
          classes = "move-up",
          symbol = "arrow_upward",
          disabled = order.isFirst || reordering,
          action = () => {
            order.previous.map(previous =>
              dispatch(Root.Msg.ChangeOrder(ito, previous))
            )
          }
        ),
        DetailTool(
          classes = "move-down",
          symbol = "arrow_downward",
          disabled = order.isLast || reordering,
          action = () => {
            order.next.map(next =>
              dispatch(Root.Msg.ChangeOrder(ito, next + 1))
            )
          }
        ),
        DetailTool(
          classes = "move-to-bottom",
          symbol = "vertical_align_bottom",
          disabled = order.isLast || reordering,
          action = () => {
            dispatch(Root.Msg.ChangeOrder(ito, order.max + 1))
          }
        ),
      )

  def apply(
      ito: Ito,
      order: OrderContext,
      detail: Boolean = false
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): Option[ReactNode] =
    Option.when(context.repo.nodes.canEditItosIn(ito.nodeId)) {
      val reordering = context.repo.reordering.contains(ito.sourceCotoId)
      val buttons = controls(ito, order, reordering)
      if (detail && PanelBuild.dialogs)
        PanelNodes.sectionHost(("reorder-toolbar", v.group()(
          buttons.map(_.view),
          Option.when(reordering)(v.span(v.className := "reordering", v.ariaBusy := "true")())
        )))
      else section(className := "reorder-toolbar")(
        (buttons.map(_.react) ++ Option.when(reordering)(
          span(className := "reordering", aria - "busy" := "true")()
        ))*
      )
    }
}
