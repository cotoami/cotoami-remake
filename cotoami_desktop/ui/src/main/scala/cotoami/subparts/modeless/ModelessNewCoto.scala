package cotoami.subparts.modeless

import marubinotto.fui.toCmd

import scala.util.chaining._

import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.fui.{Browser, Cmd}
import marubinotto.components.materialSymbol

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, Cotonoma}
import cotoami.backend.{CotoBackend, ErrorJson}
import cotoami.subparts.EditorCoto._
import cotoami.subparts.Modal
import cotoami.subparts.SectionFlowInput
import cotoami.subparts.SectionGeomap.{Model => Geomap}

object ModelessNewCoto {

  val DialogId = ModelessDialogId.NewCoto

  case class Model(
      cotoForm: CotoForm.Model = CotoForm.Model(),
      posting: Boolean = false,
      error: Option[String] = None
  ) {
    def readyToPost: Boolean =
      !posting && cotoForm.hasValidContents

    def post(postTo: Cotonoma): (Model, Cmd.One[AppMsg]) =
      (
        copy(posting = true),
        CotoBackend.post(cotoForm.toBackendInput, postTo.id).toCmd
          .map(Msg.Posted(cotoForm.visit, _).into)
      )

    def save: Cmd.One[AppMsg] =
      Cmd.exec(
        Browser.setLocalStorage(
          SectionFlowInput.DraftStorageKey,
          cotoForm.contentInput
        )
      )

    def restore: Cmd.One[AppMsg] =
      Browser.getLocalStorage(SectionFlowInput.DraftStorageKey).toCmd
        .map(Msg.ContentRestored(cotoForm.visit, _).into)
  }

  object Model {
    def apply(cotoForm: CotoForm.Model): (Model, Cmd[AppMsg]) =
      new Model(cotoForm = cotoForm).pipe { model =>
        (
          model,
          model.restore ++
            cotoForm.scanMediaMetadata.map(Msg.CotoFormMsg.apply).map(_.into)
        )
      }
  }

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.ModelessNewCotoMsg(this)
  }

  object Msg {
    case class Open(cotoForm: CotoForm.Model) extends Msg
    case object Focus extends Msg
    case object RequestClose extends Msg
    case object Close extends Msg
    case class CotoFormMsg(submsg: CotoForm.Msg) extends Msg
    case class ContentRestored(visit: Long, content: Option[String]) extends Msg
    case object Post extends Msg
    case class Posted(visit: Long, result: Either[ErrorJson, Coto]) extends Msg
  }

  def dialogOrderAction(msg: Msg): Option[ModelessDialogOrder.Action] =
    msg match {
      case Msg.Open(_) => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Focus   => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Close   => Some(ModelessDialogOrder.Action.Close)
      case _           => None
    }

  def open(cotoForm: CotoForm.Model): Cmd.One[AppMsg] =
    Browser.send(Msg.Open(cotoForm).into)

  def close: Cmd.One[AppMsg] =
    Browser.send(Msg.Close.into)

  private def clearDraft: Cmd.One[AppMsg] =
    Cmd.exec(Browser.removeLocalStorage(SectionFlowInput.DraftStorageKey))

  def update(msg: Msg, model: Option[Model])(using
      context: Context
  ): (Option[Model], Geomap, Cmd[AppMsg]) = {
    val default = (model, context.geomap, Cmd.none)

    (msg, model) match {
      case (Msg.Open(cotoForm), _) =>
        Model(cotoForm).pipe { case (opened, cmd) =>
          (Some(opened), context.geomap, cmd)
        }

      case (Msg.Focus, _) =>
        default

      case (Msg.RequestClose, Some(current)) =>
        if (current.cotoForm.hasContents)
          default.copy(
            _3 = Modal.open(
              Modal.Confirm(
                context.i18n.text.ModelessNewCoto_confirmDiscardDraft,
                Msg.Close
              )
            )
          )
        else
          default.copy(_1 = None, _3 = clearDraft)

      case (Msg.RequestClose, None) =>
        default

      case (Msg.Close, _) =>
        default.copy(_1 = None, _3 = clearDraft)

      case (_, None) =>
        default

      case (Msg.CotoFormMsg(submsg), Some(current)) =>
        val (form, geomap, subcmd) = CotoForm.update(submsg, current.cotoForm)
        current.copy(cotoForm = form).pipe { updated =>
          (
            Some(updated),
            geomap,
            submsg match {
              case CotoForm.Msg.ContentInput(_) => updated.save
              case _ => subcmd.map(Msg.CotoFormMsg.apply).map(_.into)
            }
          )
        }

      case (Msg.ContentRestored(visit, _), Some(current))
          if visit != current.cotoForm.visit =>
        default

      case (Msg.ContentRestored(_, Some(content)), Some(current)) =>
        current.cotoForm.pipe { form =>
          if (form.contentInput.isBlank)
            default.copy(
              _1 =
                Some(current.copy(cotoForm = form.copy(contentInput = content)))
            )
          else
            default
        }

      case (Msg.ContentRestored(_, None), Some(_)) =>
        default

      case (Msg.Post, Some(current)) if !current.readyToPost =>
        default

      case (Msg.Post, Some(current)) =>
        context.repo.currentCotonoma match {
          case Some(cotonoma) =>
            current.post(cotonoma).pipe { case (updated, cmd) =>
              default.copy(_1 = Some(updated), _3 = cmd)
            }
          case None => default
        }

      case (Msg.Posted(visit, _), Some(current))
          if visit != current.cotoForm.visit =>
        default

      case (Msg.Posted(_, Right(_)), Some(current)) =>
        (
          Some(current.copy(posting = false)),
          context.geomap,
          close
        )

      case (Msg.Posted(_, Left(e)), Some(current)) =>
        default.copy(
          _1 =
            Some(current.copy(posting = false, error = Some(e.default_message)))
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
    def submit(): Unit = dispatch(Msg.Post)
    val heading = title(Coto.IconName, text.ModelessNewCoto_title)
    val before = context.repo.currentCotonoma.map(room =>
      v.section(v.className := "post-to")(
        v.span(v.className := "label")(s"${text.PostTo}:"),
        v.span(v.className := "name")(room.name)))
    val actions = CotoForm.actionView(form, model.readyToPost, model.posting,
      "post", text.Post, submit)(using context, edit)
    val after = v.div(v.className := "buttons")(actions)
    val css = "modeless-new-coto" + (if (form.mediaBlob.isDefined) " with-media-content" else "")
    ModelessDialogFrame.layer(css, heading, ModelessDialogFrame.Defaults.Width, DialogId,
      () => dispatch(Msg.Focus), () => dispatch(Msg.RequestClose), model.error)(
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
        "modeless-new-coto" -> true,
        "with-media-content" -> model.cotoForm.mediaBlob.isDefined
      ),
      title = Fragment(
        span(className := "title-icon")(materialSymbol(Coto.IconName)),
        context.i18n.text.ModelessNewCoto_title
      ),
      onClose = () => dispatch(Msg.RequestClose),
      onFocus = () => dispatch(Msg.Focus),
      zIndex = context.modeless.dialogZIndex(DialogId),
      error = model.error
    )(
      context.repo.currentCotonoma.map(sectionPostTo),
      CotoForm(
        form = model.cotoForm,
        onCtrlEnter = Some(() => dispatch(Msg.Post))
      )(using
        context,
        (submsg: CotoForm.Msg) => dispatch(Msg.CotoFormMsg(submsg))
      ),
      CotoForm.actions(
        model.cotoForm, model.readyToPost, model.posting,
        "post", context.i18n.text.Post, () => dispatch(Msg.Post)
      )(using context, submsg => dispatch(Msg.CotoFormMsg(submsg)))
    )

  private def sectionPostTo(cotonoma: Cotonoma)(using
      context: Context
  ): ReactNode =
    if (cotoami.subparts.PanelBuild.editor) {
      import marubinotto.vdom.html as v
      cotoami.subparts.PanelNodes.sectionHost(("post-to", v.group()(
        v.span(v.className := "label")(s"${context.i18n.text.PostTo}:"),
        v.span(v.className := "name")(cotonoma.name)
      )))
    } else section(className := "post-to")(
      span(className := "label")(s"${context.i18n.text.PostTo}:"),
      span(className := "name")(cotonoma.name)
    )
}
