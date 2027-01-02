package cotoami.subparts.modeless

import marubinotto.fui.toCmd
import scala.util.chaining._
import com.softwaremill.quicklens._
import marubinotto.react.{ReactNode, VDomHost}
import marubinotto.vdom.{VNode, html as v}
import marubinotto.react.html._

import marubinotto.fui.Cmd

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{ChildNode, Id, Node}
import cotoami.backend.{ChildNodeBackend, ChildNodeInput, ErrorJson}
import cotoami.subparts.forms.{fieldEditable, FieldEdit}
import cotoami.subparts.{PanelBuild, PanelNodes, PartsNode}

object SectionAsChild {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      nodeId: Id[Node],
      loading: Boolean = false,
      child: Option[ChildNode] = None,
      childInput: ChildNodeInput = ChildNodeInput(),
      editing: Boolean = false,
      saving: Boolean = false,
      savingError: Option[String] = None
  ) {
    def isLocal(using context: Context): Boolean =
      context.repo.nodes.isLocal(nodeId)

    def setChild(child: ChildNode): Model =
      copy(
        child = Some(child),
        childInput = ChildNodeInput(child)
      )

    def save: (Model, Cmd[AppMsg]) =
      (
        copy(saving = true, savingError = None),
        ChildNodeBackend.edit(nodeId, childInput.toJson).toCmd
          .map(Msg.Saved(_).into)
      )
  }

  object Model {
    def apply(
        nodeId: Id[Node]
    )(using context: Context): (Model, Cmd[AppMsg]) =
      if (!context.repo.nodes.isSelf(nodeId))
        (
          Model(nodeId, loading = true),
          ChildNodeBackend.fetch(nodeId).toCmd
            .map(Msg.ChildNodeFetched(_).into)
        )
      else
        (Model(nodeId), Cmd.none)
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      ModelessNodeProfile.Msg.SectionAsChildMsg(this)
        .pipe(AppMsg.ModelessNodeProfileMsg.apply)
  }

  object Msg {
    case class ChildNodeFetched(result: Either[ErrorJson, ChildNode])
        extends Msg
    case object Edit extends Msg
    case object CancelEditing extends Msg
    case object AsOwnerToggled extends Msg
    case object CanEditItosToggled extends Msg
    case object CanPostCotonomasToggled extends Msg
    case object Save extends Msg
    case class Saved(result: Either[ErrorJson, ChildNode]) extends Msg
  }

  def update(msg: Msg, model: Model): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.ChildNodeFetched(Right(child)) =>
        (model.copy(loading = false).setChild(child), Cmd.none)

      case Msg.ChildNodeFetched(Left(_)) =>
        (model.copy(loading = false), Cmd.none)

      case Msg.Saved(_) if !model.saving => (model, Cmd.none)

      case Msg.Edit =>
        (model.copy(editing = true, savingError = None), Cmd.none)

      case Msg.CancelEditing =>
        (
          model.child
            .map(child => model.copy(childInput = ChildNodeInput(child)))
            .getOrElse(model)
            .copy(editing = false, savingError = None),
          Cmd.none
        )

      case Msg.AsOwnerToggled =>
        (model.modify(_.childInput.asOwner).using(!_), Cmd.none)

      case Msg.CanEditItosToggled =>
        (model.modify(_.childInput.canEditItos).using(!_), Cmd.none)

      case Msg.CanPostCotonomasToggled =>
        (model.modify(_.childInput.canPostCotonomas).using(!_), Cmd.none)

      case Msg.Save if model.editing && !model.saving => model.save
      case Msg.Save => (model, Cmd.none)

      case Msg.Saved(Right(child)) =>
        (
          model
            .copy(saving = false, editing = false)
            .setChild(child),
          Cmd.none
        )

      case Msg.Saved(Left(e)) =>
        (
          model.copy(
            saving = false,
            editing = true,
            savingError = Some(e.default_message)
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
    model.child.map { _ =>
      section(className := "field-group as-child")(
        h2()(context.i18n.text.AsChild_title),
        if (PanelBuild.dialogs) VDomHost("field privileges", privileges(model))
        else fieldChildPrivileges(model)
      )
    }.getOrElse(
      Option.when(model.loading) {
        section(
          className := "field-group as-child",
          aria - "busy" := model.loading.toString()
        )()
      }
    )

  private[modeless] def privileges(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): VNode = {
    val t = context.i18n.text
    v.group()(
      v.section(v.className := "field-name")(t.ChildPrivileges),
      v.section(v.className := (if (model.editing) "field-content editing" else "field-content"))(
        v.div(v.className := "content")(
          PartsNode.childPrivilegeInputs(model.childInput, !model.editing || model.saving,
            Msg.AsOwnerToggled, Msg.CanEditItosToggled, Msg.CanPostCotonomasToggled)
        ),
        Option.when(!model.isLocal) {
          v.group()(
            v.div(v.className := "edit")(
              if (model.saving) v.span(v.className := "processing", v.ariaBusy := "true")()
              else if (model.editing) v.group()(
                PanelNodes.tool("save", "database_upload", t.Save)(dispatch(Msg.Save)),
                PanelNodes.tool("cancel", "close", t.Cancel)(dispatch(Msg.CancelEditing))
              )
              else PanelNodes.tool("edit", "edit", t.Edit)(dispatch(Msg.Edit))
            ),
            model.savingError.map(error => v.section(v.className := "error")(error))
          )
        }
      )
    )
  }

  private def fieldChildPrivileges(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    fieldEditable(
      name = context.i18n.text.ChildPrivileges,
      classes = "privileges",
      edit = FieldEdit(
        disabled = model.isLocal,
        onEditClick = _ => dispatch(Msg.Edit.into),
        onSaveClick = _ => dispatch(Msg.Save.into),
        onCancelClick = _ => dispatch(Msg.CancelEditing.into),
        editing = model.editing,
        saving = model.saving,
        error = model.savingError
      )
    )(
      PartsNode.inputChildPrivileges(
        values = model.childInput,
        disabled = !model.editing || model.saving,
        onAsOwnerChange = (_ => dispatch(Msg.AsOwnerToggled)),
        onCanEditItosChange = (_ => dispatch(Msg.CanEditItosToggled)),
        onCanPostCotonomas = (_ => dispatch(Msg.CanPostCotonomasToggled))
      )
    )
}
