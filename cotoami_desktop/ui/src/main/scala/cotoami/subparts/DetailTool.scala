package cotoami.subparts

import marubinotto.react.ReactNode
import marubinotto.vdom.{VNode, html as v}

private[subparts] case class DetailTool(
    symbol: String,
    classes: String,
    tip: Option[String] = None,
    tipPlacement: String = "bottom",
    disabled: Boolean = false,
    action: () => Unit
) {
  def react: ReactNode =
    marubinotto.components.toolButton(
      symbol, tip, tipPlacement, classes, disabled,
      e => { e.stopPropagation(); action() }
    )

  def view: VNode =
    v.button(
      v.className := s"default tool $classes",
      v.dataTooltip.optional(tip),
      v.dataPlacement := tipPlacement,
      v.disabled := disabled,
      v.onMouseOver := (_.stopPropagation()),
      v.onClick := (e => {
        e.stopPropagation()
        if (!disabled) action()
      })
    )(PanelNodes.icon(symbol))
}
