package cotoami.subparts.modeless

import scala.util.chaining._

import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import cats.effect.IO
import marubinotto.fui.{toCmd, Browser, Cmd}
import marubinotto.components.materialSymbol

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, Cotonoma, DateTimeRange, Geolocation, Node}
import cotoami.repository.Cotonomas
import cotoami.backend.{CotoBackend, CotonomaBackend, ErrorJson}
import cotoami.subparts.EditorCoto._
import cotoami.subparts.SectionGeomap.{Model => Geomap}

object ModelessEditCoto {

  val DialogId = ModelessDialogId.EditCoto

  case class Model(
      original: Coto,
      cotoForm: CotoForm.Model,
      cotonomaForm: CotonomaForm.Model,
      mediaContentChanged: Boolean = false,
      saving: Boolean = false,
      error: Option[String] = None
  ) {
    lazy val edited: Boolean =
      cotoFormEdited || (original.isCotonoma && cotonomaForm.edited)

    lazy val cotoFormEdited: Boolean =
      diffSummary.isDefined ||
        diffContent.isDefined ||
        diffMediaContent.isDefined ||
        diffDateTimeRange.isDefined ||
        diffGeolocation.isDefined

    def diffSummary: Option[Option[String]] =
      Option.when(cotoForm.summary != original.summary)(cotoForm.summary)

    def diffContent: Option[String] =
      Option.when(cotoForm.content != original.content.getOrElse(""))(
        cotoForm.content
      )

    def diffMediaContent: Option[Option[(String, String)]] =
      Option.when(mediaContentChanged)(cotoForm.mediaBase64)

    def diffDateTimeRange: Option[Option[DateTimeRange]] =
      Option.when(cotoForm.dateTimeRange != original.dateTimeRange)(
        cotoForm.dateTimeRange
      )

    def diffGeolocation: Option[Option[Geolocation]] =
      Option.when(cotoForm.geolocation != original.geolocation)(
        cotoForm.geolocation
      )

    lazy val readyToSave: Boolean =
      edited && !saving && cotoForm.hasValidContents &&
        (!original.isCotonoma || cotonomaForm.hasValidContents)

    def save(cotonomas: Cotonomas): (Model, Cmd.One[AppMsg]) =
      (
        copy(saving = true),
        (if (original.isCotonoma) saveCotonoma(cotonomas) else saveCoto)
          .map(Msg.Saved(cotoForm.visit, _).into).toCmd
      )

    private def saveCoto: IO[Either[ErrorJson, Coto]] =
      if (cotoFormEdited)
        CotoBackend.edit(
          original.id,
          diffContent,
          diffSummary,
          diffMediaContent,
          diffGeolocation,
          diffDateTimeRange
        )
      else
        IO.pure(Right(original))

    private def saveCotonoma(
        cotonomas: Cotonomas
    ): IO[Either[ErrorJson, Coto]] =
      (cotonomaForm.edited, cotonomas.asCotonoma(original)) match {
        case (true, Some(cotonoma)) =>
          CotonomaBackend.rename(cotonoma.id, cotonomaForm.name)
            .flatMap {
              case Right(_)    => saveCoto
              case Left(error) => IO.pure(Left(error))
            }
        case _ => saveCoto
      }
  }

  object Model {
    def apply(coto: Coto): (Model, Cmd[AppMsg]) = {
      val cotoForm = CotoForm.Model.forUpdate(coto)
      val cotonomaForm =
        CotonomaForm.Model.forUpdate(coto.nameAsCotonoma.getOrElse(""))
      (
        Model(coto, cotoForm, cotonomaForm),
        cotoForm.scanMediaMetadata.map(Msg.CotoFormMsg.apply).map(_.into)
      )
    }
  }

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.ModelessEditCotoMsg(this)
  }

  object Msg {
    case class Open(coto: Coto) extends Msg
    case object Focus extends Msg
    case object Close extends Msg
    case class CotoFormMsg(submsg: CotoForm.Msg) extends Msg
    case class CotonomaFormMsg(submsg: CotonomaForm.Msg) extends Msg
    case object Save extends Msg
    case class Saved(visit: Long, result: Either[ErrorJson, Coto]) extends Msg
  }

  def dialogOrderAction(msg: Msg): Option[ModelessDialogOrder.Action] =
    msg match {
      case Msg.Open(_) => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Focus   => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Close   => Some(ModelessDialogOrder.Action.Close)
      case _           => None
    }

  def open(coto: Coto): Cmd.One[AppMsg] =
    Browser.send(Msg.Open(coto).into)

  def close: Cmd.One[AppMsg] =
    Browser.send(Msg.Close.into)

  def update(msg: Msg, model: Option[Model])(using
      context: Context
  ): (Option[Model], Geomap, Cmd[AppMsg]) = {
    val default = (model, context.geomap, Cmd.none)

    (msg, model) match {
      case (Msg.Open(coto), _) =>
        Model(coto).pipe { case (opened, cmd) =>
          (Some(opened), context.geomap, cmd)
        }

      case (Msg.Focus, _) =>
        default

      case (Msg.Close, _) =>
        default.copy(_1 = None)

      case (_, None) =>
        default

      case (Msg.CotoFormMsg(submsg), Some(current)) =>
        val (form, geomap, subcmd) = CotoForm.update(submsg, current.cotoForm)
        (
          Some(
            current.copy(
              cotoForm = form,
              mediaContentChanged = submsg match {
                case CotoForm.Msg.FileInput(_)       => true
                case CotoForm.Msg.DeleteMediaContent => true
                case _ => current.mediaContentChanged
              }
            )
          ),
          geomap,
          subcmd.map(Msg.CotoFormMsg.apply).map(_.into)
        )

      case (Msg.CotonomaFormMsg(submsg), Some(current)) =>
        val (form, subcmd) = CotonomaForm.update(submsg, current.cotonomaForm)
        (
          Some(current.copy(cotonomaForm = form)),
          context.geomap,
          subcmd.map(Msg.CotonomaFormMsg.apply).map(_.into)
        )

      case (Msg.Save, Some(current)) if !current.readyToSave =>
        default

      case (Msg.Save, Some(current)) =>
        current.save(context.repo.cotonomas).pipe { case (updated, cmd) =>
          default.copy(_1 = Some(updated), _3 = cmd)
        }

      case (Msg.Saved(visit, _), Some(current))
          if visit != current.cotoForm.visit =>
        default

      case (Msg.Saved(_, Right(_)), Some(current)) =>
        (Some(current.copy(saving = false)), context.geomap, close)

      case (Msg.Saved(_, Left(e)), Some(current)) =>
        default.copy(
          _1 =
            Some(current.copy(saving = false, error = Some(e.default_message)))
        )
    }
  }

  private[subparts] def view(model: Model, lists: cotoami.subparts.ArticleLists)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    import marubinotto.vdom.html as v
    import ModelessDialogFrame.title
    val text = context.i18n.text
    val form = model.cotoForm
    def edit(msg: CotoForm.Msg): Unit = dispatch(Msg.CotoFormMsg(msg))
    def submit(): Unit = dispatch(Msg.Save)
    val heading =
      if (!model.original.isCotonoma) title(Coto.IconName, text.Edit(text.Coto))
      else if (context.repo.isNodeRoot(model.original.id)) title(Node.IconName, text.Edit(text.Node_root))
      else title(Cotonoma.IconName, text.Edit(text.Cotonoma))
    val before = Option.when(model.original.isCotonoma) {
      val name = model.cotonomaForm
      v.div(v.className := "cotonoma-form")(
        cotoami.subparts.DraftEditor.view(CotonomaForm.LocalDraftNameInput.Props(name,
          if (name.isNew) text.EditorCoto_placeholder_newCotonomaName else text.EditorCoto_placeholder_cotonomaName,
          None, None, Some(submit), msg => dispatch(Msg.CotonomaFormMsg(msg)))),
        name.validation.firstError.map(e => v.section(v.className := "validation-error")(e.defaultMessage)))
    }
    val actions = CotoForm.actionView(form, model.readyToSave, model.saving,
      "save", text.Save, submit)(using context, edit)
    val after = v.div(v.className := "buttons")(actions)
    val css = "modeless-edit-coto" + (if (form.mediaBlob.isDefined) " with-media-content" else "")
    ModelessDialogFrame.layer(css, heading, ModelessDialogFrame.ArticleWidth, DialogId,
      () => dispatch(Msg.Focus), () => dispatch(Msg.Close), model.error)(
      v.group()(before, CotoForm.view(form, lists, Some(submit), vertical = false)(using context, edit), after))
  }

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    ModelessDialogFrame.editor(lists => view(model, lists)).getOrElse(legacy(model))

  private def legacy(model: Model)(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    ModelessDialogFrame(
      dialogClasses = Seq(
        "modeless-edit-coto" -> true,
        "with-media-content" -> model.cotoForm.mediaBlob.isDefined
      ),
      title = dialogTitle(model.original),
      onClose = () => dispatch(Msg.Close),
      onFocus = () => dispatch(Msg.Focus),
      zIndex = context.modeless.dialogZIndex(DialogId),
      initialWidth =
        "min(calc(var(--max-article-width) + (var(--block-spacing-horizontal) * 2)), calc(100vw - 32px))",
      error = model.error
    )(
      Option.when(model.original.isCotonoma) {
        div(className := "cotonoma-form")(
          CotonomaForm.inputName(
            model = model.cotonomaForm,
            onCtrlEnter = Some(() => dispatch(Msg.Save))
          )(using
            context,
            (submsg: CotonomaForm.Msg) => dispatch(Msg.CotonomaFormMsg(submsg))
          ),
          CotoForm.validationError(model.cotonomaForm.validation)
        )
      },
      CotoForm(
        form = model.cotoForm,
        onCtrlEnter = Some(() => dispatch(Msg.Save))
      )(using
        context,
        (submsg: CotoForm.Msg) => dispatch(Msg.CotoFormMsg(submsg))
      ),
      CotoForm.actions(
        model.cotoForm, model.readyToSave, model.saving,
        "save", context.i18n.text.Save, () => dispatch(Msg.Save)
      )(using context, submsg => dispatch(Msg.CotoFormMsg(submsg)))
    )

  private def dialogTitle(
      original: Coto
  )(using context: Context): ReactNode =
    if (original.isCotonoma)
      if (context.repo.isNodeRoot(original.id))
        Fragment(
          span(className := "title-icon")(materialSymbol(Node.IconName)),
          context.i18n.text.Edit(context.i18n.text.Node_root)
        )
      else
        Fragment(
          span(className := "title-icon")(materialSymbol(Cotonoma.IconName)),
          context.i18n.text.Edit(context.i18n.text.Cotonoma)
        )
    else
      Fragment(
        span(className := "title-icon")(materialSymbol(Coto.IconName)),
        context.i18n.text.Edit(context.i18n.text.Coto)
      )
}
