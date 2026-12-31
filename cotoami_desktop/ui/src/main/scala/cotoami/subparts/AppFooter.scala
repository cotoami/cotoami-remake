package cotoami.subparts

import marubinotto.react.{ReactNode, VDomHost}
import marubinotto.vdom.{VNode, html as v}
import cotoami.models.SystemMessages
import marubinotto.react.html._

import marubinotto.components.materialSymbol
import cotoami.{Into, Model, Msg => AppMsg}

object AppFooter {

  def apply(
      model: Model
  )(using dispatch: Into[AppMsg] => Unit): ReactNode =
    render(model.path, model.messages.lastEntry, FooterBuild.useVDom, FooterBuild.messages)

  @inline def render(
      path: String,
      lastEntry: Option[SystemMessages.Entry],
      useVDom: Boolean,
      messages: Boolean
  )(using dispatch: Into[AppMsg] => Unit): ReactNode =
    footer(
      div(className := "browser-nav")(
        if (useVDom) VDomHost("path", VNode.Text(path))
        else div(className := "path")(path)
      ),
      lastEntry.map { entry =>
        val css = s"message-peek ${entry.category.name}"
        if (messages) VDomHost(css, messageButton(entry))
        else
          div(className := css)(
            button(
              className := "open-messages-view default",
              onClick := (_ => dispatch(ViewMessages.Msg.Toggle))
            )(
              materialSymbol(entry.category.icon),
              entry.message
            )
          )
      }
    )

  private def messageButton(entry: SystemMessages.Entry)(using
      dispatch: Into[AppMsg] => Unit
  ): VNode =
    v.button(
      v.className := "open-messages-view default",
      v.onClick := (_ => dispatch(ViewMessages.Msg.Toggle))
    )(
      v.span(v.className := "material-symbols")(entry.category.icon),
      entry.message
    )
}
