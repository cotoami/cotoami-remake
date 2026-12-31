package cotoami.subparts

import marubinotto.react.{ReactNode, VDomHost}
import marubinotto.vdom.VNode
import cotoami.models.SystemMessages
import marubinotto.react.html._

import marubinotto.components.materialSymbol
import cotoami.{Into, Model, Msg => AppMsg}

object AppFooter {

  def apply(
      model: Model
  )(using dispatch: Into[AppMsg] => Unit): ReactNode =
    render(model.path, model.messages.lastEntry, FooterBuild.useVDom)

  @inline def render(
      path: String,
      lastEntry: Option[SystemMessages.Entry],
      useVDom: Boolean
  )(using dispatch: Into[AppMsg] => Unit): ReactNode =
    footer(
      div(className := "browser-nav")(
        if (useVDom) VDomHost("path", VNode.Text(path))
        else div(className := "path")(path)
      ),
      lastEntry
        .map(entry =>
          div(className := s"message-peek ${entry.category.name}")(
            button(
              className := "open-messages-view default",
              onClick := (_ => dispatch(ViewMessages.Msg.Toggle))
            )(
              materialSymbol(entry.category.icon),
              entry.message
            )
          )
        )
    )
}
