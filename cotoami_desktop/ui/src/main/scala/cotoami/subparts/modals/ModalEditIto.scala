package cotoami.subparts.modals

import marubinotto.fui.toCmd
import scala.util.chaining._

import marubinotto.react.html._
import marubinotto.react.{Fragment, ReactNode}

import marubinotto.fui.Cmd
import marubinotto.Validation
import marubinotto.components.{materialSymbol, ScrollArea}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, Id, Ito}
import cotoami.backend.{ErrorJson, ItoBackend}
import cotoami.subparts.{Modal, PartsCoto, PartsIto}

object ModalEditIto {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      original: Ito,
      descriptionInput: String,
      disconnecting: Boolean = false,
      saving: Boolean = false,
      error: Option[String] = None
  ) {
    def description: Option[String] =
      Option.when(!descriptionInput.isBlank())(descriptionInput.trim)

    def diffDescription: Option[Option[String]] =
      Option.when(description != original.description) {
        description
      }

    def edited: Boolean = diffDescription.isDefined

    def validate: Validation.Result =
      if (edited) {
        Validation.Result(
          description
            .map(Ito.validateDescription)
            .getOrElse(Seq.empty)
        )
      } else
        Validation.Result.notYetValidated

    def readyToDisconnect: Boolean = !disconnecting && !saving

    def disconnect: (Model, Cmd.One[AppMsg]) =
      (
        copy(disconnecting = true),
        ItoBackend.delete(original.id).toCmd.map(Msg.Disconnected(_).into)
      )

    def readyToSave: Boolean = validate.validated && !disconnecting && !saving

    def save: (Model, Cmd.One[AppMsg]) =
      (
        copy(saving = true),
        ItoBackend.edit(original.id, diffDescription, None).toCmd
          .map(Msg.Saved(_).into)
      )
  }

  object Model {
    def apply(original: Ito): Model =
      Model(original, original.description.getOrElse(""))
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.EditItoMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case class DescriptionInput(description: String) extends Msg
    case class Disconnect(id: Id[Ito]) extends Msg
    case class Disconnected(result: Either[ErrorJson, Id[Ito]]) extends Msg
    case object Save extends Msg
    case class Saved(result: Either[ErrorJson, Ito]) extends Msg
  }

  def update(msg: Msg, model: Model): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.DescriptionInput(description) =>
        (model.copy(descriptionInput = description), Cmd.none)

      case Msg.Disconnect(id) => model.disconnect

      case Msg.Disconnected(Right(_)) =>
        (
          model.copy(disconnecting = false),
          Modal.close(classOf[Modal.EditIto])
        )

      case Msg.Disconnected(Left(e)) =>
        (
          model.copy(disconnecting = false, error = Some(e.default_message)),
          cotoami.error("Couldn't delete an ito.", e)
        )

      case Msg.Save => model.save

      case Msg.Saved(Right(_)) =>
        (
          model.copy(saving = false),
          Modal.close(classOf[Modal.EditIto])
        )

      case Msg.Saved(Left(e)) =>
        (
          model.copy(saving = false, error = Some(e.default_message)),
          cotoami.error("Couldn't save an ito.", e)
        )
    }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  private[subparts] def spec(model: Model, lists: cotoami.subparts.ArticleLists)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog = {
    import marubinotto.vdom.html as v
    val text = context.i18n.text
    val pin = context.repo.isPin(model.original)
    def endpoint(css: String, id: Id[Coto]) =
      v.section(v.className := css)(context.repo.cotos.get(id).map(lists.embedded(_, false)))
    Modal.Dialog("edit-ito", if (pin) Ito.PinIconName else Ito.IconName,
      if (pin) text.Pin else text.Ito, v.group()(
      endpoint("source-coto", model.original.sourceCotoId),
      v.section(v.className := "ito")(PartsIto.descriptionView(
        model.descriptionInput, model.validate, value => dispatch(Msg.DescriptionInput(value)))),
      endpoint("target-coto", model.original.targetCotoId),
      v.div(v.className := "buttons")(actions(model))
    ), Some(() => dispatch(Modal.Msg.CloseModal(classOf[Modal.EditIto]))), model.error)
  }

  def apply(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    Modal.view(
      dialogClasses = "edit-ito",
      closeButton = Some((classOf[Modal.EditIto], dispatch)),
      error = model.error
    )(
      if (context.repo.isPin(model.original))
        Fragment(
          Modal.spanTitleIcon(Ito.PinIconName),
          context.i18n.text.Pin
        )
      else
        Fragment(
          Modal.spanTitleIcon(Ito.IconName),
          context.i18n.text.Ito
        )
    )(
      section(className := "source-coto")(
        context.repo.cotos.get(model.original.sourceCotoId).map(articleCoto)
      ),
      if (cotoami.subparts.PanelBuild.dialogs)
        PartsIto.sectionDescription(
          model.descriptionInput,
          model.validate,
          value => dispatch(Msg.DescriptionInput(value))
        )
      else sectionIto(model),
      section(className := "target-coto")(
        context.repo.cotos.get(model.original.targetCotoId).map(articleCoto)
      ),
      if (cotoami.subparts.PanelBuild.dialogs) marubinotto.react.VDomHost("buttons", actions(model))
      else div(className := "buttons")(
        button(
          className := "disconnect contrast outline",
          disabled := !model.readyToDisconnect,
          aria - "busy" := model.disconnecting.toString(),
          onClick := (_ =>
            dispatch(
              Modal.Msg.OpenModal(
                Modal.Confirm(
                  context.i18n.text.ModalEditIto_confirmDisconnect,
                  Msg.Disconnect(model.original.id)
                )
              )
            )
          )
        )(
          materialSymbol("content_cut"),
          span(className := "label")(context.i18n.text.ModalEditIto_disconnect)
        ),
        button(
          className := "save",
          disabled := !model.readyToSave,
          aria - "busy" := model.saving.toString(),
          onClick := (_ => dispatch(Msg.Save))
        )(context.i18n.text.Save)
      )
    )

  private def actions(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    import marubinotto.vdom.html as v
    val text = context.i18n.text
    v.group()(
      v.button(
        v.className := "disconnect contrast outline",
        v.disabled := !model.readyToDisconnect,
        v.ariaBusy := model.disconnecting.toString,
        v.onClick := (_ => if (model.readyToDisconnect) dispatch(Modal.Msg.OpenModal(
          Modal.Confirm(text.ModalEditIto_confirmDisconnect, Msg.Disconnect(model.original.id))
        )))
      )(
        cotoami.subparts.PanelNodes.icon("content_cut"),
        v.span(v.className := "label")(text.ModalEditIto_disconnect)
      ),
      v.button(
        v.className := "save",
        v.disabled := !model.readyToSave,
        v.ariaBusy := model.saving.toString,
        v.onClick := (_ => if (model.readyToSave) dispatch(Msg.Save))
      )(text.Save)
    )
  }

  private def sectionIto(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "ito")(
      div(className := "ito-icon")(
        materialSymbol("arrow_downward")
      ),
      PartsIto.inputDescription(
        model.descriptionInput,
        model.validate,
        value => dispatch(Msg.DescriptionInput(value))
      )
    )

  private def articleCoto(coto: Coto)(using context: Context): ReactNode =
    article(className := "coto embedded")(
      div(className := "body")(
        ScrollArea()(
          PartsCoto.divContentPreview(coto)
        )
      )
    )
}
