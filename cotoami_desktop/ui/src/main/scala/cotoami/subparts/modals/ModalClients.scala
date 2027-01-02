package cotoami.subparts.modals

import marubinotto.fui.toCmd
import scala.util.chaining._
import com.softwaremill.quicklens._

import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.optionalClasses
import marubinotto.fui.Cmd
import marubinotto.components.{materialSymbol, toolButton, ScrollArea}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Client, ClientNode, Id, Node, Page, PaginatedItems}
import cotoami.repository.Nodes
import cotoami.backend.{ClientNodeBackend, ErrorJson}
import cotoami.subparts.{sectionClientNodesCount, Modal, PartsNode}
import cotoami.subparts.modeless.ModelessNodeProfile

import cotoami.subparts.PanelNodes
import marubinotto.vdom.html as v

object ModalClients {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      clientNodes: PaginatedItems[ClientNode] = PaginatedItems(),
      loading: Boolean = false,
      togglingDisabled: Set[Id[Node]] = Set.empty,
      error: Option[String] = None
  ) {
    def fetchFirst: (Model, Cmd.One[AppMsg]) = fetch(0)

    def fetchMore: (Model, Cmd[AppMsg]) =
      if (loading)
        (this, Cmd.none)
      else
        clientNodes.nextPageIndex
          .map(fetch)
          .getOrElse((this, Cmd.none)) // no more

    private def fetch(pageIndex: Double): (Model, Cmd.One[AppMsg]) =
      (
        copy(loading = true),
        ClientNodeBackend.fetchRecent(pageIndex).toCmd
          .map(Msg.Fetched(_).into)
      )

    def appendPage(page: Page[ClientNode]): Model =
      this
        .modify(_.loading).setTo(false)
        .modify(_.clientNodes).using(_.appendPage(page))

    def clients(nodes: Nodes): Seq[Client] =
      clientNodes.items.flatMap(nodes.clientInfo)

    def update(client: ClientNode): Model =
      this.modify(_.clientNodes.items.eachWhere(_.nodeId == client.nodeId))
        .setTo(client)
  }

  object Model {
    def apply(): (Model, Cmd[AppMsg]) = new Model().fetchFirst
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.ClientsMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case object FetchFirst extends Msg
    case object FetchMore extends Msg
    case class Fetched(result: Either[ErrorJson, Page[ClientNode]]) extends Msg
    case class SetDisabled(id: Id[Node], disable: Boolean) extends Msg
    case class ClientUpdated(
        id: Id[Node],
        result: Either[ErrorJson, ClientNode]
    ) extends Msg
  }

  def update(msg: Msg, model: Model): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.FetchFirst => model.fetchFirst

      case Msg.FetchMore => model.fetchMore

      case Msg.Fetched(Right(page)) =>
        (model.appendPage(page), Cmd.none)

      case Msg.Fetched(Left(e)) =>
        (model, cotoami.error("Couldn't fetch clients.", e))

      case Msg.SetDisabled(id, disable) =>
        (
          model.modify(_.togglingDisabled).using(_ + id),
          ClientNodeBackend.edit(id, Some(disable)).toCmd
            .map(Msg.ClientUpdated(id, _).into)
        )

      case Msg.ClientUpdated(id, Right(client)) =>
        (
          model
            .modify(_.togglingDisabled).using(_ - id)
            .update(client),
          Cmd.none
        )

      case Msg.ClientUpdated(id, Left(e)) =>
        (
          model.modify(_.togglingDisabled).using(_ - id),
          cotoami.error("Couldn't update a client.", e)
        )
    }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    if (cotoami.subparts.PanelBuild.dialogs) Modal.shell(spec(model))
    else Modal.view(
      dialogClasses = "clients",
      closeButton = Some((classOf[Modal.Clients], dispatch)),
      error = model.error,
      bodyClasses = "header-and-body"
    )(
      context.i18n.text.ModalClients_title
    )(
      header()(
        button(
          className := "add contrast outline",
          onClick := (_ => dispatch(Modal.Msg.OpenModal(Modal.NewClient())))
        )(
          materialSymbol("add"),
          context.i18n.text.ModalClients_add
        ),
        sectionClientNodesCount(
          model.clientNodes.totalItems,
          context.repo.nodes
        )
      ),
      div(className := "body")(
        sectionClientNodes(model)
      )
    )

  private def sectionClientNodes(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    model.clients(context.repo.nodes) match {
      case Seq() =>
        section(className := "client-nodes empty")(
          context.i18n.text.ModalClients_noClients
        )
      case clients =>
        section(className := "client-nodes table")(
          div(className := "table-header")(
            div(className := "column name")(
              context.i18n.text.ModalClients_column_name
            ),
            div(className := "column last-login")(
              context.i18n.text.ModalClients_column_lastLogin
            ),
            div(className := "column status")(
              context.i18n.text.ModalClients_column_status
            ),
            div(className := "column enabled")(
              context.i18n.text.ModalClients_column_enabled
            ),
            div(className := "column settings")()
          ),
          div(className := "table-body")(
            ScrollArea(
              onScrollToBottom = Some(() => dispatch(Msg.FetchMore))
            )(
              (
                clients.map(divClientRow(_, model)) :+
                  div(
                    className := "more",
                    aria - "busy" := model.loading.toString()
                  )()
              )*
            )
          )
        )
    }

  private def divClientRow(client: Client, model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode = {
    val isLocal = Some(client.node.id) == context.repo.nodes.localId
    div(key := client.node.id.uuid, className := "row client")(
      div(
        className := optionalClasses(
          Seq(
            ("column", true),
            ("name", true),
            ("not-yet-connected", client.node.name.isBlank())
          )
        )
      )(
        if (client.node.name.isBlank())
          code()(client.node.id.uuid)
        else
          PartsNode.spanNode(client.node),
        Option.when(isLocal) {
          span(className := "local-node-mark")("(You)")
        }
      ),
      div(className := "column last-login")(
        client.client.lastSessionCreatedAt
          .map(context.time.display)
          .getOrElse("-"): String
      ),
      div(className := "column status")(
        if (client.active.isDefined)
          span(
            className := "status connected",
            data - "tooltip" := context.i18n.text.Connection_connected,
            data - "placement" := "right"
          )(
            materialSymbol("link")
          )
        else
          span(
            className := "status disconnected",
            data - "tooltip" := context.i18n.text.Connection_disconnected,
            data - "placement" := "right"
          )(
            materialSymbol("do_not_disturb_on")
          )
      ),
      div(className := "column enabled")(
        input(
          `type` := "checkbox",
          role := "switch",
          checked := !client.client.disabled,
          disabled := (
            model.togglingDisabled.contains(client.node.id) ||
              // Avoid disabling oneself unintentionally when operating as a parent node
              isLocal
          ),
          onChange := (_ =>
            dispatch(Msg.SetDisabled(client.node.id, !client.client.disabled))
          )
        )
      ),
      div(className := "column settings")(
        toolButton(
          symbol = "settings",
          disabled = isLocal,
          onClick = _ => dispatch(ModelessNodeProfile.Msg.Open(client.node.id))
        )
      )
    )
  }
  private[subparts] def spec(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog = {
    val text = context.i18n.text
    val table = model.clients(context.repo.nodes) match {
      case Seq() => v.section(v.className := "client-nodes empty")(text.ModalClients_noClients)
      case clients =>
        v.section(v.className := "client-nodes table")(
          v.div(v.className := "table-header")(
            v.div(v.className := "column name")(text.ModalClients_column_name),
            v.div(v.className := "column last-login")(text.ModalClients_column_lastLogin),
            v.div(v.className := "column status")(text.ModalClients_column_status),
            v.div(v.className := "column enabled")(text.ModalClients_column_enabled),
            v.div(v.className := "column settings")()
          ),
          v.div(v.className := "table-body")(
            ScrollArea.view(v.group()(
              clientRows(clients, model),
              v.div(v.key := "more", v.className := "more", v.ariaBusy := model.loading.toString)()
            ), Some(() => dispatch(Msg.FetchMore)))
          )
        )
    }
    val heading = v.header()(
      v.button(
        v.className := "add contrast outline",
        v.onClick := (_ => dispatch(Modal.Msg.OpenModal(Modal.NewClient())))
      )(PanelNodes.icon("add"), text.ModalClients_add),
      PanelNodes.clientNodesCount(model.clientNodes.totalItems)
    )
    Modal.Dialog("clients", "", text.ModalClients_title,
      v.group()(heading, v.div(v.className := "body")(table)),
      Some(() => dispatch(Modal.Msg.CloseModal(classOf[Modal.Clients]))), model.error,
      bodyClass = "dialog-body header-and-body")
  }

  // PaginatedItems appends pages as received. A moving page boundary can
  // repeat a client. Keep both rows, preserving the first row's identity.
  private def clientRows(clients: Seq[Client], model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ) = {
    val occurrences = scala.collection.mutable.Map.empty[Id[Node], Int]
    clients.map { client =>
      val id = client.node.id
      val index = occurrences.getOrElse(id, 0)
      occurrences.update(id, index + 1)
      clientRow(client, model, s"${id.uuid}:$index")
    }
  }

  private def clientRow(client: Client, model: Model, rowKey: String)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    val node = client.node
    val local = context.repo.nodes.isLocal(node.id)
    val blank = node.name.isBlank()
    val text = context.i18n.text
    val (css, tip, symbol) =
      if (client.active.isDefined) ("connected", text.Connection_connected, "link")
      else ("disconnected", text.Connection_disconnected, "do_not_disturb_on")
    v.div(v.key := rowKey, v.className := "row client")(
      v.div(v.className := (if (blank) "column name not-yet-connected" else "column name"))(
        if (blank) v.code()(node.id.uuid) else PanelNodes.profile(node),
        Option.when(local)(v.span(v.className := "local-node-mark")("(You)"))
      ),
      v.div(v.className := "column last-login")(
        client.client.lastSessionCreatedAt.map(context.time.display).getOrElse("-"): String
      ),
      v.div(v.className := "column status")(
        v.span(v.className := s"status $css", v.dataTooltip := tip,
          v.dataPlacement := "right")(PanelNodes.icon(symbol))
      ),
      v.div(v.className := "column enabled")(
        PanelNodes.switch(!client.client.disabled, local || model.togglingDisabled.contains(node.id))(
          dispatch(Msg.SetDisabled(node.id, !client.client.disabled))
        )
      ),
      v.div(v.className := "column settings")(
        PanelNodes.tool("", "settings", text.Node_settings, local)(
          dispatch(ModelessNodeProfile.Msg.Open(node.id))
        )
      )
    )
  }
}
