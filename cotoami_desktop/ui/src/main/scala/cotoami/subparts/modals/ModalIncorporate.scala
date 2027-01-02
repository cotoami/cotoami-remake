package cotoami.subparts.modals

import marubinotto.fui.toCmd
import scala.util.chaining._
import org.scalajs.dom
import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.fui.Cmd
import marubinotto.Validation

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Id, Node, Server, ServerNode}
import cotoami.backend.{ClientNodeSession, ErrorJson, ServerBackend}
import cotoami.repository.{Nodes, Root}
import cotoami.subparts.forms.fieldInput
import cotoami.subparts.{Modal, PanelBuild, PanelNodes, PartsCoto, PartsNode}

object ModalIncorporate {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      error: Option[String] = None,
      // form
      nodeUrlInput: String = "",
      passwordInput: String = "",
      // connect
      previewAs: Option[Id[Node]] = None,
      connecting: Boolean = false,
      nodeSession: Option[ClientNodeSession] = None,
      // incorporate
      incorporating: Boolean = false
  ) {
    def nodeUrl: String = nodeUrlInput.trim()

    def password: Option[String] =
      Option.when(!passwordInput.isEmpty())(passwordInput)

    def validateNodeUrl: Validation.Result =
      if (nodeUrl.isBlank())
        Validation.Result.notYetValidated
      else
        Validation.Result(ServerNode.validateUrl(nodeUrl))

    def readyToConnect: Boolean = !connecting && validateNodeUrl.validated

    def connect(active: Option[Id[Node]]): (Model, Cmd.One[AppMsg]) =
      (
        copy(previewAs = active, connecting = true, error = None),
        ClientNodeSession.logIntoServer(nodeUrl, password, active).toCmd
          .map(Msg.Connected(_).into)
      )

    def readyToIncorporate: Boolean = !connecting && !incorporating

    def incorporate: (Model, Cmd.One[AppMsg]) =
      (
        copy(incorporating = true, error = None),
        ServerBackend.addServer(nodeUrl, password, previewAs).toCmd
          .map(Msg.Incorporated(_).into)
      )

    def cancel: Model =
      copy(
        connecting = false,
        error = None,
        nodeSession = None
      )
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.IncorporateMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case class NodeUrlInput(url: String) extends Msg
    case class PasswordInput(password: String) extends Msg
    case object Connect extends Msg
    case class Connected(result: Either[ErrorJson, ClientNodeSession])
        extends Msg
    case object Cancel extends Msg
    case object Incorporate extends Msg
    case class Incorporated(result: Either[ErrorJson, Server]) extends Msg
  }

  def update(
      msg: Msg,
      model: Model
  )(using
      context: Context
  ): (Model, Nodes, Cmd[AppMsg]) = {
    val nodes = context.repo.nodes
    val default = (model, nodes, Cmd.none)
    msg match {
      case Msg.NodeUrlInput(url) =>
        default.copy(_1 = model.copy(nodeUrlInput = url))

      case Msg.PasswordInput(password) =>
        default.copy(_1 = model.copy(passwordInput = password))

      case Msg.Connect if nodes.selfId.isEmpty || !model.readyToConnect => default

      case Msg.Connect =>
        model.connect(nodes.selfId).pipe { case (model, cmd) =>
          default.copy(_1 = model, _3 = cmd)
        }

      case Msg.Connected(_) if model.previewAs != nodes.selfId =>
        default.copy(_1 = model.cancel.copy(error = Some(context.i18n.text.Owner_switched)))

      case Msg.Connected(Right(session)) => {
        if (nodes.servers.contains(session.server.id))
          default.copy(
            _1 = model.copy(
              connecting = false,
              error = Some("This node has already been registered as a server.")
            )
          )
        else
          default.copy(
            _1 = model.copy(
              connecting = false,
              error = None,
              nodeSession = Some(session)
            ),
            _2 = nodes.put(session.server)
          )
      }

      case Msg.Connected(Left(e)) =>
        default.copy(
          _1 = model.copy(
            connecting = false,
            error = Some(e.default_message)
          )
        )

      case Msg.Cancel => default.copy(_1 = model.cancel)

      case Msg.Incorporate if !model.readyToIncorporate || model.nodeSession.isEmpty => default

      case Msg.Incorporate if nodes.selfId.isEmpty || nodes.selfId != model.previewAs =>
        default.copy(_1 = model.cancel.copy(error = Some(context.i18n.text.Owner_switched)))

      case Msg.Incorporate if model.password.nonEmpty &&
          nodes.selfId.exists(nodes.isLocal) && !context.hasOwnerPassword =>
        default.copy(_3 = Modal.open(Modal.SetOwnerPassword(
          ModalSetOwnerPassword.Model(resume = Some(Msg.Incorporate.into))
        )))

      case Msg.Incorporate =>
        model.incorporate.pipe { case (model, cmd) =>
          default.copy(_1 = model, _3 = cmd)
        }

      case Msg.Incorporated(_) if model.previewAs != nodes.selfId =>
        default.copy(_1 = model.cancel.copy(incorporating = false, error = Some(context.i18n.text.Owner_switched)))

      case Msg.Incorporated(Right(server)) =>
        default.copy(
          _1 = model.copy(incorporating = false, error = None),
          _2 = nodes.addServer(server),
          _3 = Cmd.Batch(
            Root.fetchOthersLastPostedAt, // Ensure unread to be notified
            Modal.close(classOf[Modal.Incorporate])
          )
        )

      case Msg.Incorporated(Left(e)) if e.code == "node-changed" =>
        default.copy(_1 = model.cancel.copy(
          incorporating = false,
          error = Some(context.i18n.text.Owner_switched)
        ))

      case Msg.Incorporated(Left(e)) =>
        default.copy(
          _1 = model.copy(
            incorporating = false,
            error = Some(if (e.code == "missing-owner-password" && !nodes.selfId.exists(nodes.isLocal))
              context.i18n.text.Owner_parent else e.default_message)
          )
        )
    }
  }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  private[subparts] def spec(model: Model, lists: cotoami.subparts.ArticleLists)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog = {
    import marubinotto.vdom.html as v
    val text = context.i18n.text
    val body = model.nodeSession match {
      case None => v.section(v.className := "connect")(connectView(model))
      case Some(session) =>
        v.section(v.className := "incorporate")(
          v.section(v.className := "node-preview")(
            v.section(v.className := "node")(PanelNodes.profile(session.server)),
            v.section(v.className := "child-privileges")(
              s"${text.ChildPrivileges}: ",
              v.span(v.className := "privileges")(
                PartsNode.childPrivileges(session.childPrivileges).mkString(", "))),
            session.serverRoot.flatMap(pair => lists.roomDescription(pair._2)).map(content =>
              v.section(v.className := "node-description")(content))
          ),
          v.div(v.className := "buttons")(actions(model))
        )
    }
    Modal.Dialog("incorporate", Node.IconName, text.ModalIncorporate_title, v.group()(
      body
    ), Some(() => dispatch(Modal.Msg.CloseModal(classOf[Modal.Incorporate]))), model.error)
  }

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    Modal.view(
      dialogClasses = "incorporate",
      closeButton = Some((classOf[Modal.Incorporate], dispatch)),
      error = model.error
    )(
      Modal.spanTitleIcon(Node.IconName),
      context.i18n.text.ModalIncorporate_title
    )(
      model.nodeSession
        .map(sectionIncorporate(model, _))
        .getOrElse(sectionConnect(model))
    )

  private def sectionConnect(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    if (PanelBuild.dialogs) PanelNodes.sectionHost(("connect", connectView(model)))
    else section(className := "connect")(
      form()(
        // Node URL
        fieldInput(
          name = context.i18n.text.ModalIncorporate_nodeUrl,
          classes = "field-node-url",
          inputPlaceholder = Some("https://example.com"),
          readOnly = model.connecting,
          inputValue = model.nodeUrlInput,
          inputErrors = Some(model.validateNodeUrl),
          onInput = (input => dispatch(Msg.NodeUrlInput(input)))
        ),
        // Password
        fieldInput(
          name = context.i18n.text.Password,
          inputType = "password",
          readOnly = model.connecting,
          inputValue = model.passwordInput,
          onInput = (input => dispatch(Msg.PasswordInput(input)))
        ),
        // Preview
        div(className := "buttons")(
          button(
            `type` := "submit",
            disabled := (!model.readyToConnect || context.repo.nodes.selfId.isEmpty),
            aria - "busy" := model.connecting.toString(),
            onClick := (e => {
              e.preventDefault()
              dispatch(Msg.Connect)
            })
          )(context.i18n.text.Preview)
        )
      )
    )

  private def connectView(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    import marubinotto.vdom.html as v
    val t = context.i18n.text
    val validation = model.validateNodeUrl
    val blocked = !model.readyToConnect || context.repo.nodes.selfId.isEmpty
    v.form()(
      PanelNodes.field("field-node-url", t.ModalIncorporate_nodeUrl)(
        v.input(
          v.`type` := "text",
          v.placeholder := "https://example.com",
          v.value := model.nodeUrlInput,
          v.readOnly := model.connecting,
          v.ariaInvalid := (if (validation.notYetValidated) "" else validation.failed.toString),
          v.onInput := (e => dispatch(Msg.NodeUrlInput(e.currentTarget.asInstanceOf[dom.html.Input].value)))
        ),
        validation.firstError.map(e =>
          v.section(v.className := "validation-error")(e.defaultMessage)
        )
      ),
      PanelNodes.field("", t.Password)(
        v.input(
          v.`type` := "password",
          v.value := model.passwordInput,
          v.readOnly := model.connecting,
          v.ariaInvalid := "",
          v.onInput := (e => dispatch(Msg.PasswordInput(e.currentTarget.asInstanceOf[dom.html.Input].value)))
        )
      ),
      v.div(v.className := "buttons")(
        v.button(
          v.`type` := "submit",
          v.disabled := blocked,
          v.ariaBusy := model.connecting.toString,
          v.onClick := (e => {
            e.preventDefault()
            if (!blocked) dispatch(Msg.Connect)
          })
        )(t.Preview)
      )
    )
  }

  private def sectionIncorporate(
      model: Model,
      nodeSession: ClientNodeSession
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "incorporate")(
      // Node preview
      section(className := "node-preview")(
        if (PanelBuild.dialogs)
          PanelNodes.sectionHost(("node", PanelNodes.profile(nodeSession.server)))
        else section(className := "node")(PartsNode.spanNode(nodeSession.server)),
        sectionChildPrivileges(nodeSession),
        nodeSession.serverRoot.map { case (_, coto) =>
          PartsCoto.sectionCotonomaContent(coto)
            .map(section(className := "node-description")(_))
        }
      ),
      if (PanelBuild.dialogs) marubinotto.react.VDomHost("buttons", actions(model))
      else div(className := "buttons")(
        button(
          `type` := "button",
          className := "cancel contrast outline",
          disabled := model.incorporating,
          onClick := (_ => dispatch(Msg.Cancel))
        )(context.i18n.text.Cancel),
        button(
          `type` := "button",
          disabled := (!model.readyToIncorporate || context.repo.nodes.selfId.isEmpty),
          aria - "busy" := model.incorporating.toString(),
          onClick := (_ => dispatch(Msg.Incorporate))
        )(context.i18n.text.ModalIncorporate_incorporate)
      )
    )

  private def actions(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    import marubinotto.vdom.html as v
    val blocked = !model.readyToIncorporate || context.repo.nodes.selfId.isEmpty
    v.group()(
      v.button(
        v.`type` := "button",
        v.className := "cancel contrast outline",
        v.disabled := model.incorporating,
        v.onClick := (_ => if (!model.incorporating) dispatch(Msg.Cancel))
      )(context.i18n.text.Cancel),
      v.button(
        v.`type` := "button",
        v.disabled := blocked,
        v.ariaBusy := model.incorporating.toString,
        v.onClick := (_ => if (!blocked) dispatch(Msg.Incorporate))
      )(context.i18n.text.ModalIncorporate_incorporate)
    )
  }

  private def sectionChildPrivileges(
      nodeSession: ClientNodeSession
  )(using context: Context): ReactNode = {
    val label = s"${context.i18n.text.ChildPrivileges}: "
    val privileges = PartsNode.childPrivileges(nodeSession.childPrivileges).mkString(", ")
    if (PanelBuild.dialogs) {
      import marubinotto.vdom.html as v
      PanelNodes.sectionHost(("child-privileges", v.group()(
        label, v.span(v.className := "privileges")(privileges)
      )))
    } else section(className := "child-privileges")(
      label, span(className := "privileges")(privileges)
    )
  }
}
