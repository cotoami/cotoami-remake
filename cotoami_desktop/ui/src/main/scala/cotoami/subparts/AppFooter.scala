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
    render(
      model.path,
      model.messages.lastEntry,
      FooterBuild.useVDom,
      FooterBuild.fullFooter
    )

  @inline def render(
      path: String,
      lastEntry: Option[SystemMessages.Entry],
      useVDom: Boolean,
      fullFooter: Boolean
  )(using dispatch: Into[AppMsg] => Unit): ReactNode =
    if (fullFooter)
      VDomHost.footer(content(path, lastEntry))
    else
      footer(
        div(className := "browser-nav")(
          if (useVDom) VDomHost("path", VNode.Text(path))
          else div(className := "path")(path)
        ),
        lastEntry.map { entry =>
          div(className := s"message-peek ${entry.category.name}")(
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

  private[subparts] def content(path: String, lastEntry: Option[SystemMessages.Entry])(
      using Into[AppMsg] => Unit
  ): VNode =
    v.group()(
      v.div(v.className := "browser-nav")(
        v.div(v.className := "path")(path)
      ),
      lastEntry.map { entry =>
        v.div(v.className := s"message-peek ${entry.category.name}")(
          messageButton(entry)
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
