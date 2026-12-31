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
}
