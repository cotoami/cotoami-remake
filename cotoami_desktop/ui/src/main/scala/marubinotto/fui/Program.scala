package marubinotto.fui

import org.scalajs.dom.URL

import marubinotto.react.ReactNode

sealed trait ProgramOf[Model, Msg, View] {
  def init: URL => (Model, Cmd[Msg])
  def view: (Model, Msg => Unit) => View
  def update: (Msg, Model) => (Model, Cmd[Msg])
  def subscriptions: Model => Sub[Msg]
  def onUrlChange: Option[URL => Msg]
  def skipUnchanged: Boolean
}

case class Program[Model, Msg](
    init: (URL) => (Model, Cmd[Msg]),
    view: (Model, Msg => Unit) => ReactNode,
    update: (Msg, Model) => (Model, Cmd[Msg]),
    subscriptions: Model => Sub[Msg] = (_: Model) => Sub.Empty,
    onUrlChange: Option[URL => Msg] = None,
    // Opt in only for immutable models whose views need no refresh on a no-op.
    skipUnchanged: Boolean = false
) extends ProgramOf[Model, Msg, ReactNode]

case class ViewProgram[Model, Msg, View](
    init: (URL) => (Model, Cmd[Msg]),
    view: (Model, Msg => Unit) => View,
    update: (Msg, Model) => (Model, Cmd[Msg]),
    subscriptions: Model => Sub[Msg] = (_: Model) => Sub.Empty,
    onUrlChange: Option[URL => Msg] = None,
    // Opt in only for immutable models whose views need no refresh on a no-op.
    skipUnchanged: Boolean = false
) extends ProgramOf[Model, Msg, View]
