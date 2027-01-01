package cotoami.subparts.modals

import marubinotto.fui.toCmd
import scala.util.chaining._

import com.softwaremill.quicklens._
import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.fui.{Browser, Cmd}
import marubinotto.Validation
import marubinotto.components.materialSymbol

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{ClientNode, Id, Node}
import cotoami.repository.Nodes
import cotoami.backend.{
  ChildNodeInput,
  ClientAdded,
  ClientNodeBackend,
  ErrorJson
}
import cotoami.subparts.forms.{field, fieldInput}
import cotoami.subparts.{Modal, PanelBuild, PanelNodes}
import cotoami.subparts.PartsNode

object ModalNewClient {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      nodeId: String = "",
      nodeIdValidation: Validation.Result = Validation.Result.notYetValidated,
      childInput: ChildNodeInput = ChildNodeInput(),
      error: Option[String] = None,
      registering: Boolean = false,
      generatedPassword: Option[String] = None
  ) {
    def validateNodeId(
        localNodeId: Option[Id[Node]]
    ): (Model, Cmd[AppMsg]) = {
      val (validation, cmd) =
        if (nodeId.isEmpty())
          (Validation.Result.notYetValidated, Cmd.none)
        else
          ClientNode.validateNodeId(nodeId, localNodeId) match {
            case Seq() =>
              (
                Validation.Result.notYetValidated,
                ClientNodeBackend.fetch(Id(nodeId)).toCmd
                  .map(Msg.ClientNodeFetched(nodeId, _).into)
              )
            case errors =>
              (Validation.Result(errors), Cmd.none)
          }
      (copy(nodeIdValidation = validation), cmd)
    }

    def readyToRegister: Boolean = !registering && nodeIdValidation.validated

    def registered: Boolean = generatedPassword.isDefined
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.NewClientMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case class NodeIdInput(nodeId: String) extends Msg
    case class ClientNodeFetched(
        nodeId: String,
        result: Either[ErrorJson, ClientNode]
    ) extends Msg
    case object AsOwnerToggled extends Msg
    case object CanEditItosToggled extends Msg
    case object CanPostCotonomasToggled extends Msg
    case object Register extends Msg
    case class Registered(result: Either[ErrorJson, ClientAdded]) extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Nodes, Cmd[AppMsg]) = {
    val default = (model, context.repo.nodes, Cmd.none)
    msg match {
      case Msg.NodeIdInput(nodeId) =>
        model.copy(nodeId = nodeId)
          .validateNodeId(context.repo.nodes.selfId)
          .pipe { case (model, cmd) =>
            default.copy(_1 = model, _3 = cmd)
          }

      case Msg.ClientNodeFetched(nodeId, Right(client)) =>
        if (client.nodeId == Id(model.nodeId))
          default.copy(_1 =
            model.copy(nodeIdValidation =
              Validation.Error(
                "client-already-exists",
                "The node has already been registered as a client.",
                Map("id" -> model.nodeId)
              ).toResult
            )
          )
        else
          default

      case Msg.ClientNodeFetched(nodeId, Left(error)) =>
        if (nodeId == model.nodeId && error.code == "not-found")
          default.copy(_1 =
            model.copy(nodeIdValidation = Validation.Result.validated)
          )
        else
          default.copy(_3 =
            cotoami.error("Couldn't fetch the client node.", error)
          )

      case Msg.AsOwnerToggled =>
        default.copy(_1 = model.modify(_.childInput.asOwner).using(!_))

      case Msg.CanEditItosToggled =>
        default.copy(_1 = model.modify(_.childInput.canEditItos).using(!_))

      case Msg.CanPostCotonomasToggled =>
        default.copy(_1 = model.modify(_.childInput.canPostCotonomas).using(!_))

      case Msg.Register =>
        default.copy(
          _1 = model.copy(registering = true),
          _3 = ClientNodeBackend.add(
            Id(model.nodeId),
            Some(model.childInput.toJson)
          ).toCmd.map(Msg.Registered(_).into)
        )

      case Msg.Registered(Right(client)) =>
        default.copy(
          _1 = model.copy(
            registering = false,
            generatedPassword = Some(client.password)
          ),
          _2 = context.repo.nodes.put(client.node),
          _3 = Browser.send(ModalClients.Msg.FetchFirst.into)
        )

      case Msg.Registered(Left(e)) =>
        default.copy(
          _1 = model.copy(registering = false),
          _3 = cotoami.error("Couldn't register the node as a client.", e)
        )
    }
  }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    Modal.shell(
      dialogClasses = "new-client",
      closeButton = Some((classOf[Modal.NewClient], dispatch)),
      error = model.error
    )(
      h1()(context.i18n.text.ModalNewClient_title)
    )(
      if (PanelBuild.dialogs)
        marubinotto.react.VDomHost("dialog-body", candidate(model))
      else reactBody(model)
    )

  private def reactBody(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    div(className := "dialog-body")(
      Option.when(model.registered) {
        section(className := "notice")(
          materialSymbol("check_circle", "completed"),
          context.i18n.text.ModalNewClient_registered
        )
      },
      form()(
        // Node ID
        fieldInput(
          name = context.i18n.text.Node_id,
          classes = "node-id",
          inputPlaceholder = Some("00000000-0000-0000-0000-000000000000"),
          inputValue = model.nodeId,
          inputErrors = Option.when(!model.registered)(model.nodeIdValidation),
          readOnly = model.registered,
          onInput = input => dispatch(Msg.NodeIdInput(input))
        ),
        // Privileges
        field(
          name = context.i18n.text.ChildPrivileges,
          classes = "privileges"
        )(
          PartsNode.inputChildPrivileges(
            values = model.childInput,
            disabled = model.registered,
            onAsOwnerChange = _ => dispatch(Msg.AsOwnerToggled),
            onCanEditItosChange = _ => dispatch(Msg.CanEditItosToggled),
            onCanPostCotonomas = _ => dispatch(Msg.CanPostCotonomasToggled)
          )
        ),
        // Generated password
        Option.when(model.registered) {
          fieldInput(
            name = "Generated password",
            inputValue = model.generatedPassword.getOrElse(""),
            readOnly = true
          )
        },
        // Register
        div(className := "buttons")(
          if (model.registered)
            button(
              onClick := (e => {
                e.preventDefault()
                dispatch(Modal.Msg.CloseModal(classOf[Modal.NewClient]))
              })
            )("OK")
          else
            button(
              `type` := "submit",
              disabled := !model.readyToRegister,
              aria - "busy" := model.registering.toString(),
              onClick := (e => {
                e.preventDefault()
                dispatch(Msg.Register)
              })
            )(context.i18n.text.Register)
        )
      )
    )

  private def candidate(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    import marubinotto.vdom.html as v
    val t = context.i18n.text
    val values = model.childInput
    val validation =
      if (model.registered) Validation.Result.notYetValidated
      else model.nodeIdValidation

    def privilege(id: String, label: String, checked: Boolean, change: Option[Msg]) =
      v.label(v.htmlFor := id)(
        v.input(
          v.id := id,
          v.`type` := "checkbox",
          v.checked := checked,
          v.disabled := (model.registered || change.isEmpty),
          v.onChange := (_ => if (!model.registered) change.foreach(msg => dispatch(msg)))
        ),
        label
      )

    v.group()(
      model.generatedPassword.map(_ =>
        v.section(v.className := "notice")(
          v.span(v.className := "material-symbols completed")("check_circle"),
          t.ModalNewClient_registered
        )
      ),
      v.form()(
        PanelNodes.field("node-id", t.Node_id)(
          v.input(
            v.`type` := "text",
            v.placeholder := "00000000-0000-0000-0000-000000000000",
            v.value := model.nodeId,
            v.readOnly := model.registered,
            v.ariaInvalid := (if (validation.notYetValidated) "" else validation.failed.toString),
            v.onInput := (e => dispatch(Msg.NodeIdInput(
              e.currentTarget.asInstanceOf[org.scalajs.dom.html.Input].value
            )))
          ),
          validation.firstError.map(e =>
            v.section(v.className := "validation-error")(e.defaultMessage)
          )
        ),
        PanelNodes.field("privileges", t.ChildPrivileges)(
          privilege("as-owner", t.ChildPrivileges_asOwner, values.asOwner, Some(Msg.AsOwnerToggled)),
          privilege("can-post-cotos", t.ChildPrivileges_canPostCotos, true, None),
          privilege("can-edit-itos", t.ChildPrivileges_canEditItos,
            values.canEditItos, Some(Msg.CanEditItosToggled)),
          privilege("can-post-cotonomas", t.ChildPrivileges_canPostCotonomas,
            values.canPostCotonomas, Some(Msg.CanPostCotonomasToggled))
        ),
        model.generatedPassword.map(password =>
          PanelNodes.field("", "Generated password")(
            v.input(v.`type` := "text", v.value := password, v.readOnly := true, v.ariaInvalid := "")
          )
        ),
        v.div(v.className := "buttons")(
          if (model.registered)
            v.button(v.onClick := (e => {
              e.preventDefault()
              dispatch(Modal.Msg.CloseModal(classOf[Modal.NewClient]))
            }))("OK")
          else
            v.button(
              v.`type` := "submit",
              v.disabled := !model.readyToRegister,
              v.ariaBusy := model.registering.toString,
              v.onClick := (e => {
                e.preventDefault()
                if (model.readyToRegister) dispatch(Msg.Register)
              })
            )(t.Register)
        )
      )
    )
  }
}
