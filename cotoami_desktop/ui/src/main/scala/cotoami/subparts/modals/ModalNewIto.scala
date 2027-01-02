package cotoami.subparts.modals

import scala.util.chaining._
import com.softwaremill.quicklens._
import marubinotto.react.{ReactNode, VDomHost}
import marubinotto.vdom.html as v
import marubinotto.react.html._

import marubinotto.fui.Cmd
import cats.effect.IO
import marubinotto.fui.toCmd
import marubinotto.Validation
import marubinotto.components.{materialSymbol, ScrollArea}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, Id, Ito}
import cotoami.repository.{Cotos, Itos, Root}
import cotoami.backend.{ErrorJson, ItoBackend}
import cotoami.subparts.{Modal, PanelBuild, PartsCoto, PartsIto}

object ModalNewIto {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      cotoId: Id[Coto],
      toSelection: Boolean = true,
      descriptionInput: String = "",
      clearSelection: Boolean = true,
      connecting: Boolean = false,
      error: Option[String] = None
  ) {
    def description: Option[String] =
      Option.when(!descriptionInput.isBlank())(descriptionInput.trim)

    val validate: Validation.Result =
      description
        .map(Ito.validateDescription)
        .map(Validation.Result(_))
        .getOrElse(Validation.Result.notYetValidated)

    def readyToConnect: Boolean = !validate.failed && !connecting

    def connect(repo: Root): (Model, Cmd.One[AppMsg]) = {
      val acc: IO[Either[ErrorJson, Seq[Ito]]] = IO.pure(Right(Seq.empty))
      val cmd = repo.cotos.selectedIds
        .foldLeft(acc) { (cmd, selectedId) =>
          cmd.flatMap {
            case Right(itos) => {
              if (alreadyConnected(selectedId, repo.itos))
                IO.pure(Right(itos))
              else
                createIto(selectedId).map(_.map(itos :+ _))
            }
            case Left(e) => IO.pure(Left(e))
          }
        }
        .map(Msg.Connected(_).into).toCmd
      (copy(connecting = true), cmd)
    }

    private def alreadyConnected(selectedId: Id[Coto], itos: Itos): Boolean =
      if (toSelection)
        itos.connected(cotoId, selectedId)
      else
        itos.connected(selectedId, cotoId)

    private def createIto(
        selectedId: Id[Coto]
    ): IO[Either[ErrorJson, Ito]] =
      ItoBackend.create(
        if (toSelection) cotoId else selectedId,
        if (toSelection) selectedId else cotoId,
        description,
        None,
        None
      )
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.NewItoMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case object Reverse extends Msg
    case class DescriptionInput(description: String) extends Msg
    object ClearSelectionToggled extends Msg
    object Connect extends Msg
    case class Connected(result: Either[ErrorJson, Seq[Ito]]) extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Cotos, Cmd[AppMsg]) = {
    val default = (model, context.repo.cotos, Cmd.none)
    msg match {
      case Msg.Reverse =>
        default.copy(_1 = model.modify(_.toSelection).using(!_))

      case Msg.DescriptionInput(description) =>
        default.copy(_1 = model.copy(descriptionInput = description))

      case Msg.ClearSelectionToggled =>
        default.copy(_1 = model.modify(_.clearSelection).using(!_))

      case Msg.Connect =>
        model.connect(context.repo).pipe { case (model, cmd) =>
          default.copy(_1 = model, _3 = cmd)
        }

      case Msg.Connected(Right(_)) =>
        default.copy(
          _1 = model.copy(connecting = false),
          _2 =
            if (model.clearSelection)
              context.repo.cotos.clearSelection
            else
              context.repo.cotos,
          _3 = Modal.close(classOf[Modal.NewIto])
        )

      case Msg.Connected(Left(e)) =>
        default.copy(
          _1 = model.copy(connecting = false, error = Some(e.default_message)),
          _3 = cotoami.error("Couldn't create itos.", e)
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
    val cotos = context.repo.cotos
    val count = cotos.selectedIds.size
    def endpoint(css: String, selection: Boolean) =
      v.section(v.className := css)(
        if (selection) v.div(v.className := "selection")(
          if (count == 1) v.group()(cotos.selected.headOption.map(lists.embedded(_)))
          else v.button(v.className := "selection default",
            v.onClick := (_ => dispatch(Modal.Msg.OpenModal(Modal.Selection(false)))))(
            s"${text.ModalSelection_title} ($count)")
        )
        else v.group()(cotos.get(model.cotoId).map(lists.embedded(_)))
      )
    Modal.Dialog("new-ito", Ito.NewIconName, text.ModalNewIto_title, v.group()(
      v.div(v.className := "buttons reverse")(
        v.button(v.`type` := "button", v.className := "reverse contrast outline",
          v.onClick := (_ => dispatch(Msg.Reverse)))(text.ModalNewIto_reverse)),
      endpoint("source", !model.toSelection),
      v.section(v.className := "ito")(PartsIto.descriptionView(model.descriptionInput,
        model.validate, value => dispatch(Msg.DescriptionInput(value)), count == 1)),
      endpoint("target", model.toSelection),
      v.div(v.className := "buttons connect")(controls(model))
    ), Some(() => dispatch(Modal.Msg.CloseModal(classOf[Modal.NewIto]))), model.error)
  }

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode = {
    val coto = context.repo.cotos.get(model.cotoId)
    Modal.view(
      dialogClasses = "new-ito",
      closeButton = Some((classOf[Modal.NewIto], dispatch)),
      error = model.error
    )(
      Modal.spanTitleIcon(Ito.NewIconName),
      context.i18n.text.ModalNewIto_title
    )(
      if (PanelBuild.dialogs)
        VDomHost("buttons reverse",
          v.button(
            v.`type` := "button",
            v.className := "reverse contrast outline",
            v.onClick := (_ => dispatch(Msg.Reverse))
          )(context.i18n.text.ModalNewIto_reverse)
        )
      else
        div(className := "buttons reverse")(
          button(
            `type` := "button",
            className := "reverse contrast outline",
            onClick := (_ => dispatch(Msg.Reverse))
          )(context.i18n.text.ModalNewIto_reverse)
        ),
      section(className := "source")(
        if (model.toSelection)
          coto.map(articleCoto)
        else
          divSelection
      ),
      if (PanelBuild.dialogs)
        PartsIto.sectionDescription(
          model.descriptionInput,
          model.validate,
          value => dispatch(Msg.DescriptionInput(value)),
          showInput = context.repo.cotos.selectedIds.size == 1
        )
      else sectionIto(model),
      section(className := "target")(
        if (model.toSelection)
          divSelection
        else
          coto.map(articleCoto)
      ),
      if (PanelBuild.dialogs)
        VDomHost("buttons connect", controls(model))
      else
        div(className := "buttons connect")(
          button(
            `type` := "button",
            className := "connect",
            disabled := !model.readyToConnect,
            aria - "busy" := model.connecting.toString(),
            onClick := (_ => dispatch(Msg.Connect))
          )(context.i18n.text.ModalNewIto_connect),
          label(className := "clear-selection", htmlFor := "clear-selection")(
            input(
              `type` := "checkbox",
              id := "clear-selection",
              checked := model.clearSelection,
              disabled := model.connecting,
              onChange := (_ => dispatch(Msg.ClearSelectionToggled))
            ),
            context.i18n.text.ModalNewIto_clearSelection
          )
        )
    )
  }

  private def controls(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode =
    v.group()(
      v.button(
        v.`type` := "button",
        v.className := "connect",
        v.disabled := !model.readyToConnect,
        v.ariaBusy := model.connecting.toString,
        v.onClick := (_ => dispatch(Msg.Connect))
      )(context.i18n.text.ModalNewIto_connect),
      v.label(v.className := "clear-selection", v.htmlFor := "clear-selection")(
        v.input(
          v.`type` := "checkbox",
          v.id := "clear-selection",
          v.checked := model.clearSelection,
          v.disabled := model.connecting,
          v.onChange := (_ => dispatch(Msg.ClearSelectionToggled))
        ),
        context.i18n.text.ModalNewIto_clearSelection
      )
    )

  private def sectionIto(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "ito")(
      div(className := "ito-icon")(
        materialSymbol("arrow_downward")
      ),
      Option.when(context.repo.cotos.selectedIds.size == 1) {
        PartsIto.inputDescription(
          model.descriptionInput,
          model.validate,
          value => dispatch(Msg.DescriptionInput(value))
        )
      }
    )

  private def articleCoto(coto: Coto)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    article(className := "coto embedded")(
      header()(
        PartsCoto.addressRemoteAuthor(coto)
      ),
      div(className := "body")(
        ScrollArea()(
          PartsCoto.divContentPreview(coto)
        )
      )
    )

  private def divSelection(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode = {
    val count = context.repo.cotos.selectedIds.size
    if (count == 1)
      div(className := "selection")(context.repo.cotos.selected.headOption.map(articleCoto))
    else {
      val title = s"${context.i18n.text.ModalSelection_title} ($count)"
      def open(): Unit = dispatch(Modal.Msg.OpenModal(Modal.Selection(false)))
      if (PanelBuild.dialogs)
        VDomHost("selection", v.button(
          v.className := "selection default",
          v.onClick := (_ => open())
        )(title))
      else
        div(className := "selection")(
          button(className := "selection default", onClick := (_ => open()))(title)
        )
    }
  }
}
