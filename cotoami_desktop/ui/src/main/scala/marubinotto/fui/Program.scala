package marubinotto.fui

import org.scalajs.dom.URL

import marubinotto.react.ReactNode

case class Program[Model, Msg](
    init: (URL) => (Model, Cmd[Msg]),
    view: (Model, Msg => Unit) => ReactNode,
    update: (Msg, Model) => (Model, Cmd[Msg]),
    subscriptions: Model => Sub[Msg] = (_: Model) => Sub.Empty,
    onUrlChange: Option[URL => Msg] = None,
    // Opt in only for immutable models whose views need no refresh on a no-op.
    skipUnchanged: Boolean = false
)
