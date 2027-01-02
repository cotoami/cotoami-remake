package cotoami.subparts.modeless

import marubinotto.fui.toCmd
import scala.util.chaining._
import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.fui.Cmd
import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{ActiveClient, Client, ClientNode, Id, Node}
import cotoami.backend.{ClientNodeBackend, ErrorJson}
import cotoami.subparts.forms.{field, fieldInput}
import cotoami.subparts.Modal

import cotoami.subparts.{PanelBuild, PanelNodes}
import marubinotto.vdom.html as v

object SectionAsClient {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      nodeId: Id[Node],
      loading: Boolean = false,
      client: Option[Client] = None,
      resettingPassword: Boolean = false,
      resettingPasswordError: Option[String] = None
  ) {
    def isLocal(using context: Context): Boolean =
      context.repo.nodes.isLocal(nodeId)
  }

  object Model {
    def apply(
        nodeId: Id[Node]
    )(using context: Context): (Model, Cmd[AppMsg]) =
      if (!context.repo.nodes.isSelf(nodeId))
        (
          Model(nodeId, loading = true),
          ClientNodeBackend.fetch(nodeId).toCmd
            .map(Msg.ClientNodeFetched(_).into)
        )
      else
        (Model(nodeId), Cmd.none)
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      ModelessNodeProfile.Msg.SectionAsClientMsg(this)
        .pipe(AppMsg.ModelessNodeProfileMsg.apply)
  }

  object Msg {
    case class ClientNodeFetched(result: Either[ErrorJson, ClientNode])
        extends Msg
    case class ResetClientPassword(node: Node) extends Msg
    case class ClientPasswordReset(
        node: Node,
        result: Either[ErrorJson, String]
    ) extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.ClientNodeFetched(Right(clientNode)) if clientNode.nodeId != model.nodeId =>
        (model, Cmd.none)

      case Msg.ClientNodeFetched(Right(clientNode)) =>
        (
          model.copy(
            client = context.repo.nodes.clientInfo(clientNode),
            loading = false
          ),
          Cmd.none
        )

      case Msg.ClientNodeFetched(Left(_)) =>
        (model.copy(loading = false), Cmd.none)

      case Msg.ResetClientPassword(node)
          if model.isLocal || model.resettingPassword || node.id != model.nodeId ||
            !model.client.exists(_.node.id == node.id) =>
        (model, Cmd.none)

      case Msg.ResetClientPassword(node) =>
        (
          model.copy(resettingPassword = true, resettingPasswordError = None),
          ClientNodeBackend.resetPassword(node.id).toCmd
            .map(Msg.ClientPasswordReset(node, _).into)
        )

      case Msg.ClientPasswordReset(node, _) if node.id != model.nodeId =>
        (model, Cmd.none)

      case Msg.ClientPasswordReset(node, Right(password)) =>
        (
          model.copy(resettingPassword = false),
          Modal.open(Modal.NewPassword.forClient(node, password))
        )

      case Msg.ClientPasswordReset(node, Left(e)) =>
        (
          model.copy(
            resettingPassword = false,
            resettingPasswordError = Some(e.default_message)
          ),
          Cmd.none
        )
    }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    model.client.map { client =>
      if (PanelBuild.dialogs) PanelNodes.sectionHost(("field-group as-client", clientFields(client, model)))
      else section(className := "field-group as-client")(
        h2()(context.i18n.text.AsClient_title),
        fieldPassword(client, model),
        fieldLastLogin(client),
        client.active.map(fieldRemoteAddress)
      )
    }.getOrElse(
      Option.when(model.loading) {
        section(
          className := "field-group as-client",
          aria - "busy" := model.loading.toString()
        )()
      }
    )

  private[modeless] def view(model: Model)(using context: Context, dispatch: Into[AppMsg] => Unit
  ): Option[marubinotto.vdom.VNode] =
    model.client.map(value =>
      v.section(v.className := "field-group as-client")(clientFields(value, model))
    ).orElse(Option.when(model.loading)(
      v.section(v.className := "field-group as-client", v.ariaBusy := "true")()))

  private def clientFields(client: Client, model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    val text = context.i18n.text
    val blocked = model.isLocal || model.resettingPassword
    def readOnlyField(css: String, label: String, value: String) =
      PanelNodes.field(css, label)(
        v.input(
          v.`type` := "text", v.placeholder := "",
          v.readOnly := true, v.ariaInvalid := "", v.value := value
        )
      )
    v.group()(
      v.h2()(text.AsClient_title),
      PanelNodes.field("password", text.Password)(
        v.button(
          v.`type` := "button",
          v.className := "reset-password contrast outline",
          v.disabled := blocked,
          v.ariaBusy := model.resettingPassword.toString,
          v.onClick := (_ => if (!blocked) dispatch(Modal.Msg.OpenModal(
            Modal.Confirm(text.AsClient_confirmResetPassword, Msg.ResetClientPassword(client.node))
          )))
        )(text.AsClient_resetPassword),
        model.resettingPasswordError.map(error => v.section(v.className := "error")(error))
      ),
      readOnlyField("last-login", text.AsClient_lastLogin,
        client.client.lastSessionCreatedAt.map(context.time.formatDateTime).getOrElse("-")),
      client.active.map(a => readOnlyField("remote-address", text.AsClient_remoteAddress, a.remoteAddr))
    )
  }

  private def fieldPassword(client: Client, model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    field(
      name = context.i18n.text.Password,
      classes = "password"
    )(
      button(
        `type` := "button",
        className := "reset-password contrast outline",
        disabled := model.isLocal || model.resettingPassword,
        aria - "busy" := model.resettingPassword.toString(),
        onClick := (_ =>
          dispatch(
            Modal.Msg.OpenModal(
              Modal.Confirm(
                context.i18n.text.AsClient_confirmResetPassword,
                Msg.ResetClientPassword(client.node)
              )
            )
          )
        )
      )(context.i18n.text.AsClient_resetPassword),
      model.resettingPasswordError.map(
        section(className := "error")(_)
      )
    )

  private def fieldLastLogin(client: Client)(using
      context: Context
  ): ReactNode =
    fieldInput(
      name = context.i18n.text.AsClient_lastLogin,
      classes = "last-login",
      inputValue = client.client.lastSessionCreatedAt
        .map(context.time.formatDateTime)
        .getOrElse("-"): String,
      readOnly = true
    )

  private def fieldRemoteAddress(active: ActiveClient)(using
      context: Context
  ): ReactNode =
    fieldInput(
      name = context.i18n.text.AsClient_remoteAddress,
      classes = "remote-address",
      inputValue = active.remoteAddr,
      readOnly = true
    )
}
