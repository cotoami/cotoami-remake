package cotoami.subparts.modeless

import marubinotto.react.ReactNode
import marubinotto.react.html._

import cotoami.Context
import cotoami.models.Server
import cotoami.subparts.forms.field
import cotoami.subparts.{PartsNode, ViewConnectionStatus}

import cotoami.subparts.{PanelBuild, PanelNodes}
import marubinotto.vdom.html as v

object SectionAsServer {

  def apply(server: Server)(using context: Context): ReactNode =
    if (PanelBuild.dialogs) PanelNodes.sectionHost(("field-group as-server", view(server)))
    else section(className := "field-group as-server")(
      h2()(context.i18n.text.AsServer_title),
      fieldUrl(server),
      fieldConnection(server)
    )

  private[modeless] def view(server: Server)(using context: Context): marubinotto.vdom.VNode = {
      val text = context.i18n.text
      v.group()(
        v.h2()(text.AsServer_title),
        PanelNodes.field("server-url", text.AsServer_url)(
          v.input(v.`type` := "text", v.readOnly := true, v.value := server.server.urlPrefix),
          v.div(v.className := "edit")()
        ),
        PanelNodes.field("server-connection", text.AsServer_connection)(
          PartsNode.statusView(ViewConnectionStatus(server))
        )
      )
  }

  private def fieldUrl(
      server: Server
  )(using context: Context): ReactNode =
    field(
      name = context.i18n.text.AsServer_url,
      classes = "server-url"
    )(
      input(
        `type` := "text",
        readOnly := true,
        value := server.server.urlPrefix
      ),
      div(className := "edit")(
        // buttonEdit(_ => ())
      )
    )

  private def fieldConnection(
      server: Server
  )(using context: Context): ReactNode =
    field(
      name = context.i18n.text.AsServer_connection,
      classes = "server-connection"
    )(
      PartsNode.detailsConnectionStatus(
        ViewConnectionStatus(server)
      )
    )
}
