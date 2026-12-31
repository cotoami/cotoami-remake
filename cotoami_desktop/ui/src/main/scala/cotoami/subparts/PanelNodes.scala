package cotoami.subparts

import cotoami.{Context, Into, Msg}
import cotoami.models.{Cotonoma, Node}
import cotoami.subparts.modeless.ModelessNodeProfile
import marubinotto.react.{FunctionalComponent, VDomHost}
import marubinotto.vdom.{VNode, html as v}
import org.scalajs.dom

private[subparts] object PanelNodes {
  val sectionHost = FunctionalComponent[(String, VNode)] { case (css, content) =>
    import marubinotto.react.html.*
    section(className := css, ref := VDomHost.useHost[dom.HTMLElement](content))()
  }

  def icon(name: String): VNode = v.span(v.className := "material-symbols")(name)

  def image(node: Node, css: String = ""): VNode =
    v.Tag("img")(
      v.className := s"node-icon $css",
      v.attr("alt") := node.name,
      v.attr("src") := node.iconUrl
    )()

  def profile(node: Node)(using dispatch: Into[Msg] => Unit): VNode =
    v.span(
      v.className := "node",
      v.onClick := (_ => dispatch(ModelessNodeProfile.Msg.Open(node.id)))
    )(image(node), v.span(v.className := "name")(node.name))

  def label(room: Cotonoma)(using context: Context): VNode =
    v.group()(context.repo.nodes.get(room.nodeId).map(image(_)), room.name)

  def link(room: Cotonoma)(using context: Context, dispatch: Into[Msg] => Unit): VNode =
    v.Tag("a")(
      v.className := "cotonoma",
      v.attr("title") := room.name,
      v.onClick := (e => {
        e.preventDefault()
        dispatch(Msg.FocusCotonoma(room))
      })
    )(label(room))

  case class Scroll(view: VNode, fetch: Option[() => Unit] = None)
  val scroll = FunctionalComponent[Scroll] { props =>
    import marubinotto.components.ScrollArea
    val content = VDomHost.useHost[dom.html.Div](props.view)
    ScrollArea.component(ScrollArea.Props(
      contentRef = Some(content), onScrollToBottom = props.fetch
    )())
  }

  def tool(css: String, symbol: String, tip: String, disabled: Boolean = false)(
      action: => Unit
  ): VNode =
    v.button(
      v.className := s"default tool $css",
      v.attr("data-tooltip") := tip,
      v.attr("data-placement") := "bottom",
      v.disabled := disabled,
      v.onMouseOver := (_.stopPropagation()),
      v.onClick := (_ => if (!disabled) action)
    )(icon(symbol))

  // The repository owns the committed value until the command succeeds.
  def switch(checked: Boolean, disabled: Boolean)(action: => Unit): VNode =
    v.input(
      v.attr("type") := "checkbox",
      v.attr("role") := "switch",
      v.checked := checked,
      v.disabled := disabled,
      v.onChange := (event => {
        event.target.asInstanceOf[dom.html.Input].checked = checked
        if (!disabled) action
      })
    )

  def toggleButtons(setOpen: Boolean => Unit): VNode = {
    def toggle(css: String, label: String, arrow: String, open: Boolean) =
      v.button(
        v.className := s"$css default",
        v.attr("title") := label,
        v.onClick := (_ => setOpen(open))
      )(icon(arrow))
    v.group()(
      toggle("fold", "Fold", "arrow_left", false),
      toggle("unfold", "Unfold", "arrow_right", true)
    )
  }

  def field(css: String, label: String)(content: v.Child*): VNode =
    v.div(v.className := s"field $css")(
      v.section(v.className := "field-name")(label),
      v.section(v.className := "field-content")(content*)
    )
}
