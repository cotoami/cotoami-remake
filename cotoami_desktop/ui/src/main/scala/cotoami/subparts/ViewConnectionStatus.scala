package cotoami.subparts

import marubinotto.vdom.html as v
import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.components.materialSymbol
import cotoami.Context
import cotoami.models.{ParentStatus, Server}
import cotoami.models.Server.NotConnected

case class ViewConnectionStatus(
    className: String,
    symbol: Option[String],
    title: String,
    message: Option[String]
) {
  // Connecting uses a busy indicator in place of a material symbol.
  def icon: ReactNode = symbol.map(materialSymbol(_)).getOrElse(
    span(marubinotto.react.html.className := "busy", aria - "busy" := "true")()
  )

  def iconView =
    symbol match {
      case Some(name) => PanelNodes.icon(name)
      case None => v.span(v.className := "busy", v.ariaBusy := "true")()
    }

  def onlyIfNotConnected: Option[ViewConnectionStatus] =
    Option.when(className != ViewConnectionStatus.ConnectedClassName)(this)
}

object ViewConnectionStatus {
  val ConnectedClassName = "connected"

  def connected(using context: Context) =
    ViewConnectionStatus(
      ConnectedClassName,
      Some("link"),
      context.i18n.text.Connection_connected,
      None
    )

  def apply(server: Server)(using context: Context): ViewConnectionStatus =
    server.notConnected.map(apply).getOrElse(connected)

  def apply(
      status: ParentStatus
  )(using context: Context): ViewConnectionStatus =
    status match {
      case ParentStatus.ServerDisconnected(details) => apply(details)
      case ParentStatus.Connected(_)                => connected
    }

  def apply(
      notConnected: NotConnected
  )(using context: Context): ViewConnectionStatus =
    notConnected match {
      case NotConnected.Disabled =>
        ViewConnectionStatus(
          "disabled",
          Some("link_off"),
          context.i18n.text.Connection_disabled,
          None
        )
      case NotConnected.Connecting(message) =>
        ViewConnectionStatus(
          "connecting",
          None,
          context.i18n.text.Connection_connecting,
          message
        )
      case NotConnected.InitFailed(message) =>
        ViewConnectionStatus(
          "error init-failed",
          Some("error"),
          context.i18n.text.Connection_initFailed,
          Some(message)
        )
      case NotConnected.Unauthorized =>
        ViewConnectionStatus(
          "error authentication-failed",
          Some("error"),
          context.i18n.text.Connection_authenticationFailed,
          None
        )
      case NotConnected.SessionExpired =>
        ViewConnectionStatus(
          "error session-expired",
          Some("error"),
          context.i18n.text.Connection_sessionExpired,
          None
        )
      case NotConnected.Disconnected(message) =>
        ViewConnectionStatus(
          "disconnected",
          Some("do_not_disturb_on"),
          context.i18n.text.Connection_disconnected,
          message
        )
    }
}
