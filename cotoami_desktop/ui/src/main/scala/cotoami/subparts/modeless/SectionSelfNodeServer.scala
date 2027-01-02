package cotoami.subparts.modeless

import marubinotto.fui.toCmd
import scala.util.chaining._
import com.softwaremill.quicklens._
import marubinotto.vdom.html as v
import cotoami.subparts.{PanelBuild, PanelNodes}
import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.fui.Cmd
import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Id, LocalNode, Node}
import cotoami.repository.Nodes
import cotoami.backend.{
  ClientNodeBackend,
  ErrorJson,
  LocalNodeBackend,
  LocalServer,
  ServerConfig
}
import cotoami.subparts.forms.{buttonEdit, field, fieldInput}
import cotoami.subparts.{sectionClientNodesCount, Modal}

object SectionSelfNodeServer {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      nodeId: Id[Node],
      loading: Boolean = false,
      selfNodeServer: Option[LocalServer] = None,
      clientCount: Double = 0,
      enablingAnonymousRead: Boolean = false
  )

  object Model {
    def apply(
        nodeId: Id[Node]
    )(using context: Context): (Model, Cmd[AppMsg]) =
      if (context.repo.nodes.isSelf(nodeId))
        (
          Model(nodeId, loading = true),
          Cmd.Batch(
            fetchClientCount,
            LocalServer.fetch.toCmd.map(Msg.SelfNodeServerFetched(_).into)
          )
        )
      else
        (Model(nodeId), Cmd.none)
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      ModelessNodeProfile.Msg.SectionSelfNodeServerMsg(this)
        .pipe(AppMsg.ModelessNodeProfileMsg.apply)
  }

  object Msg {
    case class SelfNodeServerFetched(result: Either[ErrorJson, LocalServer])
        extends Msg
    case class ClientCountFetched(result: Either[ErrorJson, Double]) extends Msg
    case class EnableAnonymousRead(enable: Boolean) extends Msg
    case class AnonymousReadEnabled(result: Either[ErrorJson, LocalNode])
        extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Nodes, Cmd[AppMsg]) = {
    val default = (model, context.repo.nodes, Cmd.none)
    msg match {
      case Msg.SelfNodeServerFetched(Right(server)) =>
        default.copy(_1 =
          model.copy(selfNodeServer = Some(server), loading = false)
        )

      case Msg.SelfNodeServerFetched(Left(e)) =>
        default.copy(
          _1 = model.copy(loading = false),
          _3 = cotoami.error("Couldn't fetch the self node server.", e)
        )

      case Msg.ClientCountFetched(Right(count)) =>
        default.copy(_1 = model.copy(clientCount = count))

      case Msg.ClientCountFetched(Left(e)) =>
        default.copy(_3 = cotoami.error("Couldn't fetch client count.", e))

      case Msg.EnableAnonymousRead(enable)
          if model.enablingAnonymousRead || !context.repo.nodes.isSelf(model.nodeId) ||
            model.selfNodeServer.flatMap(_.activeConfig).isEmpty ||
            context.repo.nodes.selfSettings.exists(_.anonymousReadEnabled == enable) =>
        default

      case Msg.EnableAnonymousRead(enable) =>
        default.copy(
          _1 = model.copy(enablingAnonymousRead = true),
          _3 = LocalNodeBackend.enableAnonymousRead(enable).toCmd
            .map(Msg.AnonymousReadEnabled(_).into)
        )

      case Msg.AnonymousReadEnabled(Right(local)) =>
        default.copy(
          _1 = model
            .modify(_.enablingAnonymousRead).setTo(false)
            .modify(_.selfNodeServer.each.anonymousConnections).setTo(0),
          _2 = context.repo.nodes.modify(_.selfSettings).setTo(Some(local))
        )

      case Msg.AnonymousReadEnabled(Left(e)) =>
        default.copy(
          _1 = model.copy(enablingAnonymousRead = false),
          _3 = cotoami.error("Couldn't enable/disable anonymous read.", e)
        )
    }
  }

  def fetchClientCount: Cmd.One[AppMsg] =
    ClientNodeBackend.fetchRecent(0, Some(1)).toCmd
      .map(_.map(_.totalItems))
      .map(Msg.ClientCountFetched(_).into)

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(
      model: Model
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    Option.when(context.repo.nodes.isSelf(model.nodeId)) {
      model.selfNodeServer.flatMap(_.activeConfig)
        .map(sectionSelfNodeServer(_, model))
        .getOrElse(
          Option.when(model.loading) {
            section(
              className := "field-group self-node-server",
              aria - "busy" := model.loading.toString()
            )()
          }: ReactNode
        )
    }

  private def sectionSelfNodeServer(config: ServerConfig, model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    if (PanelBuild.dialogs) PanelNodes.sectionHost(("field-group self-node-server", serverFields(config, model)))
    else section(className := "field-group self-node-server")(
      h2()(context.i18n.text.SelfNodeServer_title),
      fieldServerUrl(config),
      fieldClientNodes(model),
      fieldAnonymousRead(model)
    )

  private def toggleAnonymousRead(enabled: Boolean)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Unit =
    if (enabled)
      dispatch(Msg.EnableAnonymousRead(false))
    else
      dispatch(
        Modal.Msg.OpenModal(
          Modal.Confirm(
            context.i18n.text.SelfNodeServer_confirmEnableAnonymousRead,
            Msg.EnableAnonymousRead(true)
          )
        )
      )

  private[modeless] def view(model: Model)(using context: Context, dispatch: Into[AppMsg] => Unit
  ): Option[marubinotto.vdom.VNode] =
    Option.when(context.repo.nodes.isSelf(model.nodeId))(model).flatMap(_.selfNodeServer).flatMap(_.activeConfig).map(value =>
      v.section(v.className := "field-group self-node-server")(serverFields(value, model))
    ).orElse(Option.when(model.loading && context.repo.nodes.isSelf(model.nodeId))(
      v.section(v.className := "field-group self-node-server", v.ariaBusy := "true")()))

  private def serverFields(config: ServerConfig, model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    val text = context.i18n.text
    val enabled = context.repo.nodes.selfSettings.exists(_.anonymousReadEnabled)
    v.group()(
      v.h2()(text.SelfNodeServer_title),
      PanelNodes.field("self-node-server-url", text.SelfNodeServer_url)(
        v.input(
          v.`type` := "text", v.placeholder := "", v.readOnly := true,
          v.ariaInvalid := "", v.value := config.url
        )
      ),
      PanelNodes.field("client-nodes", text.SelfNodeServer_clientNodes)(
        PanelNodes.clientNodesCount(model.clientCount),
        v.div(v.className := "edit")(
          PanelNodes.tool("edit", "edit", text.Edit)(
            dispatch(Modal.Msg.OpenModal(Modal.Clients()))
          )
        )
      ),
      PanelNodes.field("anonymous-read", text.SelfNodeServer_anonymousRead)(
        PanelNodes.switch(enabled, model.enablingAnonymousRead)(toggleAnonymousRead(enabled)),
        Option.when(model.enablingAnonymousRead)(
          v.span(v.className := "processing", v.ariaBusy := "true")()
        ),
        model.selfNodeServer.filter(_ => enabled).map(server =>
          v.span(v.className := "anonymous-connections")(
            s"(${text.SelfNodeServer_anonymousConnections}: ${server.anonymousConnections})"
          )
        )
      )
    )
  }

  private def fieldServerUrl(config: ServerConfig)(using
      context: Context
  ): ReactNode =
    fieldInput(
      name = context.i18n.text.SelfNodeServer_url,
      classes = "self-node-server-url",
      inputValue = config.url,
      readOnly = true
    )

  private def fieldClientNodes(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    field(
      name = context.i18n.text.SelfNodeServer_clientNodes,
      classes = "client-nodes"
    )(
      sectionClientNodesCount(model.clientCount, context.repo.nodes),
      div(className := "edit")(
        buttonEdit(_ => dispatch(Modal.Msg.OpenModal(Modal.Clients())))
      )
    )

  private def fieldAnonymousRead(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val anonymousReadEnabled =
      context.repo.nodes.selfSettings
        .map(_.anonymousReadEnabled)
        .getOrElse(false)
    field(
      name = context.i18n.text.SelfNodeServer_anonymousRead,
      classes = "anonymous-read"
    )(
      input(
        `type` := "checkbox",
        role := "switch",
        checked := anonymousReadEnabled,
        disabled := model.enablingAnonymousRead,
        onChange := (_ =>
          toggleAnonymousRead(anonymousReadEnabled)
        )
      ),
      Option.when(model.enablingAnonymousRead) {
        span(className := "processing", aria - "busy" := "true")()
      },
      Option.when(anonymousReadEnabled) {
        model.selfNodeServer.map(_.anonymousConnections).map(count =>
          span(className := "anonymous-connections")(
            s"(${context.i18n.text.SelfNodeServer_anonymousConnections}: ${count})"
          )
        )
      }
    )
  }
}
