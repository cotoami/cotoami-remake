package cotoami.subparts.modeless

import scala.util.chaining._
import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.optionalClasses
import marubinotto.fui.{Browser, Cmd}
import marubinotto.components.{materialSymbol, ScrollArea}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{ChildNode, Coto, Id, Node, Server}
import cotoami.repository.{Nodes, Root}
import cotoami.subparts.forms.{buttonEdit, field, fieldInput}
import cotoami.subparts.{PartsCoto, PartsNode}

import cotoami.subparts.{PanelBuild, PanelNodes}
import marubinotto.vdom.html as v

object ModelessNodeProfile {

  val DialogId = ModelessDialogId.NodeProfile

  case class Model(
      nodeId: Id[Node],
      error: Option[String] = None,
      imageMaxSize: FieldImageMaxSize.Model,
      ownerPassword: FieldOwnerPassword.Model,
      selfNodeServer: SectionSelfNodeServer.Model,
      asClient: SectionAsClient.Model,
      asChild: SectionAsChild.Model
  ) {
    def isLocal(using context: Context): Boolean =
      context.repo.nodes.isLocal(nodeId)

    def isSelf(using context: Context): Boolean =
      context.repo.nodes.isSelf(nodeId)

    def asServer(using context: Context): Option[Server] =
      context.repo.nodes.servers.get(nodeId)

    def nodeRoleName(using context: Context): Option[String] =
      if (isSelf)
        Some(
          context.i18n.text.ModelessNodeProfile_selfNode ++
            Option.when(!isLocal)(
              s" (${context.i18n.text.ModelessNodeProfile_switched})"
            ).getOrElse("")
        )
      else if (asServer.isDefined)
        Some(context.i18n.text.Server)
      else if (asClient.client.isDefined)
        Some(context.i18n.text.Client)
      else
        None
  }

  object Model {
    def apply(nodeId: Id[Node])(using context: Context): (Model, Cmd[AppMsg]) = {
      val (selfNodeServer, selfNodeServerCmd) =
        SectionSelfNodeServer.Model(nodeId)
      val (asClient, asClientCmd) = SectionAsClient.Model(nodeId)
      val (asChild, asChildCmd) = SectionAsChild.Model(nodeId)
      (
        Model(
          nodeId = nodeId,
          imageMaxSize = FieldImageMaxSize.Model(nodeId),
          ownerPassword = FieldOwnerPassword.Model(nodeId),
          selfNodeServer = selfNodeServer,
          asClient = asClient,
          asChild = asChild
        ),
        Root.fetchNodeDetails(nodeId) ++
          selfNodeServerCmd ++
          asClientCmd ++
          asChildCmd
      )
    }
  }

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.ModelessNodeProfileMsg(this)
  }

  object Msg {
    case class Open(nodeId: Id[Node]) extends Msg
    case object Focus extends Msg
    case object Close extends Msg
    case class FieldImageMaxSizeMsg(submsg: FieldImageMaxSize.Msg) extends Msg
    case class SectionSelfNodeServerMsg(submsg: SectionSelfNodeServer.Msg)
        extends Msg
    case class SectionAsClientMsg(submsg: SectionAsClient.Msg) extends Msg
    case class SectionAsChildMsg(submsg: SectionAsChild.Msg) extends Msg
  }

  def dialogOrderAction(msg: Msg): Option[ModelessDialogOrder.Action] =
    msg match {
      case Msg.Open(_) => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Focus   => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Close   => Some(ModelessDialogOrder.Action.Close)
      case _           => None
    }

  def open(nodeId: Id[Node]): Cmd.One[AppMsg] =
    Browser.send(Msg.Open(nodeId).into)

  def close: Cmd.One[AppMsg] =
    Browser.send(Msg.Close.into)

  def update(msg: Msg, model: Option[Model])(using
      context: Context
  ): (Option[Model], Nodes, Cmd[AppMsg]) = {
    val default = (model, context.repo.nodes, Cmd.none)

    (msg, model) match {
      case (Msg.Open(nodeId), _) =>
        Model(nodeId).pipe { case (opened, cmd) =>
          (Some(opened), context.repo.nodes, cmd)
        }

      case (Msg.Focus, _) =>
        default

      case (Msg.Close, _) =>
        default.copy(_1 = None)

      case (_, None) =>
        default

      case (Msg.FieldImageMaxSizeMsg(submsg), Some(current)) =>
        val (imageMaxSize, nodes, cmd) =
          FieldImageMaxSize.update(submsg, current.imageMaxSize)
        (
          Some(current.copy(imageMaxSize = imageMaxSize)),
          nodes,
          cmd
        )

      case (Msg.SectionSelfNodeServerMsg(submsg), Some(current)) =>
        val (selfNodeServer, nodes, cmd) =
          SectionSelfNodeServer.update(submsg, current.selfNodeServer)
        (
          Some(current.copy(selfNodeServer = selfNodeServer)),
          nodes,
          cmd
        )

      case (Msg.SectionAsClientMsg(submsg), Some(current)) =>
        val (asClient, cmd) = SectionAsClient.update(submsg, current.asClient)
        (
          Some(current.copy(asClient = asClient)),
          context.repo.nodes,
          cmd
        )

      case (Msg.SectionAsChildMsg(submsg), Some(current)) =>
        val (asChild, cmd) = SectionAsChild.update(submsg, current.asChild)
        (
          Some(current.copy(asChild = asChild)),
          context.repo.nodes,
          cmd
        )
    }
  }

  private[subparts] def view(model: Model, lists: cotoami.subparts.ArticleLists)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    import cotoami.subparts.{Modal, modals}
    val nodes = context.repo.nodes
    val text = context.i18n.text
    val child = model.asChild
    def content(node: Node) = {
      val root = context.repo.rootOf(model.nodeId).map(_._2)
      val switch = !nodes.isSelfRemote && nodes.childPrivilegesTo(node.id).exists(_.asOwner)
      v.group()(v.div(v.className := "sidebar")(sidebar(node, model)),
        v.div(v.className := "main")(
          v.section(v.className := "tool-buttons")(
            nodes.self.filter(_ => switch).map(self => PanelNodes.tool("switch-node", Node.SwitchIconName,
              text.ModalSwitchNode_title, placement = "left")(dispatch(Modal.Msg.OpenModal(Modal.SwitchNode(self, node)))))),
          v.div(v.className := "fields")(ScrollArea.view(v.group()(
            PanelNodes.field("node-id", text.Id)(
              v.input(v.`type` := "text", v.readOnly := true, v.ariaInvalid := "", v.value := node.id.uuid)),
            PanelNodes.field("node-name", text.Name)(
              v.input(v.`type` := "text", v.name := "nodeName", v.readOnly := true, v.value := node.name),
              root.filter(_ => model.isSelf).map(editRoot)),
            root.map(c => PanelNodes.field("node-description", text.ModelessNodeProfile_description)(
              v.section(v.className := "node-description")(lists.roomDescription(c)),
              Option.when(model.isSelf)(editRoot(c)))),
            Option.when(model.imageMaxSize.isSelf)(
              v.div(v.className := "field image-max-size")(FieldImageMaxSize.view(model.imageMaxSize))),
            Option.when(nodes.isSelf(model.nodeId) && nodes.isLocal(model.nodeId) && context.hasOwnerPassword)(
              PanelNodes.field("owner-password", text.FieldOwnerPassword)(
                v.button(v.`type` := "button", v.className := "contrast outline",
                  v.onClick := (_ => dispatch(Modal.Msg.OpenModal(Modal.SetOwnerPassword(
                    modals.ModalSetOwnerPassword.Model(changing = true))))))(text.Owner_change))),
            SectionSelfNodeServer.view(model.selfNodeServer),
            model.asServer.map(server => v.section(v.className := "field-group as-server")(SectionAsServer.view(server))),
            SectionAsClient.view(model.asClient),
            child.child.map(_ => v.section(v.className := "field-group as-child")(
              v.h2()(text.AsChild_title), v.div(v.className := "field privileges")(SectionAsChild.privileges(child))))
              .orElse(Option.when(child.loading)(v.section(v.className := "field-group as-child",
                v.ariaBusy := "true")()))
          ), className = "scroll-fields"))))
    }
    ModelessDialogFrame.layer("modeless-node-profile",
      ModelessDialogFrame.title(Node.IconName, text.ModelessNodeProfile_title), "600px", DialogId,
      () => dispatch(Msg.Focus), () => dispatch(Msg.Close), model.error, "auto", lock = false)(
      nodes.get(model.nodeId).map(content).getOrElse(marubinotto.vdom.VNode.Text(s"Node ${model.nodeId} not found.")))
  }

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    ModelessDialogFrame(
      dialogClasses = Seq("modeless-node-profile" -> true),
      title = Fragment(
        span(className := "title-icon")(materialSymbol(Node.IconName)),
        context.i18n.text.ModelessNodeProfile_title
      ),
      onClose = () => dispatch(Msg.Close),
      onFocus = () => dispatch(Msg.Focus),
      zIndex = context.modeless.dialogZIndex(DialogId),
      resizable = false,
      lockMeasuredSize = false,
      initialWidth = "600px",
      initialHeight = "auto",
      error = model.error
    )(
      context.repo.nodes.get(model.nodeId)
        .map(modelessContent(_, model))
        .getOrElse(s"Node ${model.nodeId} not found.")
    )

  private def modelessContent(node: Node, model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode = {
    val rootCoto = context.repo.rootOf(model.nodeId).map(_._2)
    Fragment(
      divSidebar(node, model),
      div(className := "main")(
        sectionToolButtons(node),
        div(className := "fields")(
          ScrollArea(className = Some("scroll-fields"))(
            fieldId(node),
            fieldName(node, rootCoto, model),
            rootCoto.map(fieldDescription(_, model)),
            FieldImageMaxSize(model.imageMaxSize),
            FieldOwnerPassword(model.ownerPassword),
            SectionSelfNodeServer(model.selfNodeServer),
            model.asServer.map(SectionAsServer(_)),
            SectionAsClient(model.asClient),
            SectionAsChild(model.asChild)
          )
        )
      )
    )
  }

  private[subparts] def divSidebar(node: Node, model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    if (PanelBuild.dialogs) marubinotto.react.VDomHost("sidebar", sidebar(node, model))
    else div(className := "sidebar")(
      section(
        className := optionalClasses(
          Seq(
            ("node-icon", true),
            ("empty", !node.hasIcon)
          )
        )
      )(
        if (node.hasIcon)
          Fragment(
            PartsNode.imgNode(node),
            Option.when(model.isSelf) {
              buttonEdit(_ => dispatch(cotoami.subparts.Modal.Msg.OpenModal(cotoami.subparts.Modal.NodeIcon())))
            }
          )
        else
          span(className := "empty-icon")(
            context.i18n.text.Node_notYetConnected
          )
      ),
      model.nodeRoleName.map { role =>
        Fragment(
          section(className := "node-role")(role),
          Option.when(!model.isSelf) {
            sectionNodeRelationship(
              context.repo.nodes.isParent(node.id),
              context.repo.nodes.childPrivilegesTo(node.id)
            )
          }
        )
      }
    )

  private def sidebar(node: Node, model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    val nodes = context.repo.nodes
    v.group()(
      v.section(v.className := (if (node.hasIcon) "node-icon" else "node-icon empty"))(
        if (node.hasIcon)
          v.group()(
            PanelNodes.image(node),
            Option.when(model.isSelf)(
              PanelNodes.tool("edit", "edit", context.i18n.text.Edit)(
                dispatch(cotoami.subparts.Modal.Msg.OpenModal(cotoami.subparts.Modal.NodeIcon()))
              )
            )
          )
        else v.span(v.className := "empty-icon")(context.i18n.text.Node_notYetConnected)
      ),
      model.nodeRoleName.map { role =>
        v.group()(
          v.section(v.className := "node-role")(role),
          Option.when(!model.isSelf)(
            v.section(v.className := "node-relationship")(
              v.div(v.className := "arrow")(PanelNodes.icon("arrow_upward")),
              Option.when(nodes.isParent(node.id))(
                v.ul(v.className := "privileges")(
                  PartsNode.childPrivileges(nodes.childPrivilegesTo(node.id)).map(p => v.li()(p))
                )
              ),
              v.section(v.className := "self-node")(nodes.self.map(PanelNodes.image(_)))
            )
          )
        )
      }
    )
  }

  private def sectionNodeRelationship(
      isParent: Boolean,
      privileges: Option[ChildNode]
  )(using
      context: Context
  ): ReactNode =
    section(className := "node-relationship")(
      div(className := "arrow")(materialSymbol("arrow_upward")),
      Option.when(isParent) {
        ul(className := "privileges")(
          PartsNode.childPrivileges(privileges).map(li()(_))*
        )
      },
      section(className := "self-node")(
        context.repo.nodes.self.map(PartsNode.imgNode(_))
      )
    )

  private def sectionToolButtons(node: Node)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    section(className := "tool-buttons")(
      PartsNode.buttonSwitchNode(node, "left")
    )

  private[subparts] def fieldId(node: Node)(using
      context: Context
  ): ReactNode =
    if (PanelBuild.dialogs)
      marubinotto.react.VDomHost("field node-id", v.group()(
        v.section(v.className := "field-name")(context.i18n.text.Id),
        v.section(v.className := "field-content")(
          v.input(v.`type` := "text", v.readOnly := true, v.ariaInvalid := "", v.value := node.id.uuid)
        )
      ))
    else fieldInput(
      name = context.i18n.text.Id,
      classes = "node-id",
      inputValue = node.id.uuid,
      readOnly = true
    )

  private[subparts] def fieldName(node: Node, rootCoto: Option[Coto], model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    if (PanelBuild.dialogs)
      marubinotto.react.VDomHost("field node-name", v.group()(
        v.section(v.className := "field-name")(context.i18n.text.Name),
        v.section(v.className := "field-content")(
          v.input(v.`type` := "text", v.name := "nodeName", v.readOnly := true, v.value := node.name),
          rootCoto.filter(_ => model.isSelf).map(editRoot)
        )
      ))
    else field(
      name = context.i18n.text.Name,
      classes = "node-name"
    )(
      input(
        `type` := "text",
        name := "nodeName",
        readOnly := true,
        value := node.name
      ),
      rootCoto.map(divEditRootCoto(_, model))
    )

  private def fieldDescription(rootCoto: Coto, model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    field(
      name = context.i18n.text.ModelessNodeProfile_description,
      classes = "node-description"
    )(
      section(className := "node-description")(
        PartsCoto.sectionCotonomaContent(rootCoto)
      ),
      divEditRootCoto(rootCoto, model)
    )

  private def editRoot(root: Coto)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode =
    v.div(v.className := "edit")(
      PanelNodes.tool("edit", "edit", context.i18n.text.Edit,
        context.modeless.isOpen(ModelessEditCoto.DialogId)
      )(dispatch(ModelessEditCoto.Msg.Open(root)))
    )

  private def divEditRootCoto(rootCoto: Coto, model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    Option.when(model.isSelf) {
      div(className := "edit")(
        buttonEdit(
          _ => dispatch(ModelessEditCoto.Msg.Open(rootCoto)),
          disabled = context.modeless.isOpen(ModelessEditCoto.DialogId)
        )
      )
    }
}
