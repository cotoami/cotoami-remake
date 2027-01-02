package cotoami.subparts.modeless

import marubinotto.fui.toCmd
import scala.util.chaining._
import com.softwaremill.quicklens._
import marubinotto.react.{ReactNode, VDomHost}
import marubinotto.vdom.{VNode, html as v}
import cotoami.subparts.{PanelBuild, PanelNodes}
import marubinotto.react.html._

import marubinotto.fui.Cmd
import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Id, LocalNode, Node}
import cotoami.repository.Nodes
import cotoami.backend.{ErrorJson, LocalNodeBackend}
import cotoami.subparts.forms.{fieldEditable, FieldEdit}

object FieldImageMaxSize {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      nodeId: Id[Node],
      originalValue: String = "",
      input: String = "",
      editing: Boolean = false,
      saving: Boolean = false
  ) {
    def isLocal(using context: Context): Boolean =
      context.repo.nodes.isLocal(nodeId)

    def isSelf(using context: Context): Boolean =
      context.repo.nodes.isSelf(nodeId)

    def edit: Model = copy(editing = true)

    def cancelEditing(using context: Context): Model =
      copy(
        input = context.repo.nodes.selfSettings
          .flatMap(_.imageMaxSize)
          .map(_.toString())
          .getOrElse(""),
        editing = false
      )

    def changed: Boolean = originalValue != input

    def value: Either[Unit, Option[Int]] =
      if (input.isEmpty())
        Right(None)
      else
        input.toIntOption
          .map(size => Right(Some(size)))
          .getOrElse(Left(()))

    def readyToSave: Boolean = value.isRight && changed

    def save: (Model, Cmd[AppMsg]) =
      (
        copy(saving = true),
        value.map(setImageMaxSize).getOrElse(Cmd.none)
      )

    private def setImageMaxSize(size: Option[Int]): Cmd[AppMsg] =
      LocalNodeBackend.setImageMaxSize(size).toCmd.map(Msg.Saved(_).into)

    def reset(local: LocalNode): Model = {
      val originalValue = local.imageMaxSize.map(_.toString()).getOrElse("")
      copy(
        originalValue = originalValue,
        input = originalValue,
        editing = false,
        saving = false
      )
    }
  }

  object Model {
    def apply(nodeId: Id[Node])(using context: Context): Model =
      context.repo.nodes.selfSettings
        .map(new Model(nodeId).reset(_))
        .getOrElse(new Model(nodeId))
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      ModelessNodeProfile.Msg.FieldImageMaxSizeMsg(this)
        .pipe(AppMsg.ModelessNodeProfileMsg.apply)
  }

  object Msg {
    case object Edit extends Msg
    case object CancelEditing extends Msg
    case class Input(size: String) extends Msg
    case object Save extends Msg
    case class Saved(result: Either[ErrorJson, LocalNode]) extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Nodes, Cmd[AppMsg]) = {
    val default = (model, context.repo.nodes, Cmd.none)
    msg match {
      case Msg.Edit | Msg.CancelEditing | Msg.Input(_) if model.saving => default
      case Msg.Save if !model.editing || model.saving || !model.readyToSave => default

      case Msg.Edit => default.copy(_1 = model.edit)

      case Msg.CancelEditing => default.copy(_1 = model.cancelEditing)

      case Msg.Input(size) => default.copy(_1 = model.copy(input = size))

      case Msg.Save =>
        model.save.pipe { case (model, cmd) =>
          default.copy(_1 = model, _3 = cmd)
        }

      case Msg.Saved(Right(local)) =>
        default.copy(
          _1 = model.reset(local),
          _2 = context.repo.nodes.modify(_.selfSettings).setTo(Some(local))
        )

      case Msg.Saved(Left(e)) =>
        default.copy(_1 = model.copy(saving = false), _3 = cotoami.error("Couldn't save image max size.", e))
    }
  }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    Option.when(model.isSelf) {
      if (PanelBuild.dialogs) VDomHost("field image-max-size", view(model))
      else fieldImageMaxSize(model)
    }

  private[modeless] def view(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): VNode = {
    val text = context.i18n.text
    v.group()(
      v.section(v.className := "field-name")(text.FieldImageMaxSize),
      v.section(v.className := (if (model.editing) "field-content editing" else "field-content"))(
        v.div(v.className := "content")(
          v.input(
            v.`type` := "text",
            v.readOnly := (!model.editing || model.saving),
            v.placeholder := text.FieldImageMaxSize_placeholder,
            v.value := model.input,
            v.ariaInvalid := (if (model.changed) model.value.isLeft.toString else ""),
            v.onInput := (e => dispatch(Msg.Input(e.currentTarget.asInstanceOf[org.scalajs.dom.html.Input].value)))
          )
        ),
        v.div(v.className := "edit")(
          if (model.saving) v.span(v.className := "processing", v.ariaBusy := "true")()
          else if (model.editing) v.group()(
            PanelNodes.tool("save", "database_upload", text.Save, !model.readyToSave)(dispatch(Msg.Save)),
            PanelNodes.tool("cancel", "close", text.Cancel)(dispatch(Msg.CancelEditing))
          )
          else PanelNodes.tool("edit", "edit", text.Edit)(dispatch(Msg.Edit))
        )
      )
    )
  }

  private def fieldImageMaxSize(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    fieldEditable(
      name = context.i18n.text.FieldImageMaxSize,
      classes = "image-max-size",
      edit = FieldEdit(
        onEditClick = _ => dispatch(Msg.Edit.into),
        onSaveClick = _ => dispatch(Msg.Save.into),
        onCancelClick = _ => dispatch(Msg.CancelEditing.into),
        editing = model.editing,
        readyToSave = model.readyToSave,
        saving = model.saving,
        error = None
      )
    )(
      input(
        `type` := "text",
        readOnly := (!model.editing || model.saving),
        placeholder := context.i18n.text.FieldImageMaxSize_placeholder,
        value := model.input,
        aria - "invalid" :=
          (if (model.changed) model.value.isLeft.toString() else ""),
        onChange := (e => dispatch(Msg.Input(e.currentTarget.value)))
      )
    )
}
