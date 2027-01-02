package cotoami.subparts.modeless

import marubinotto.fui.toCmd
import scala.util.chaining._

import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.fui.{Browser, Cmd}
import marubinotto.components.{materialSymbol, ScrollArea}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, Cotonoma, Id, Ito}
import cotoami.backend.{CotoBackend, ErrorJson}
import cotoami.subparts.{PartsCoto, SelectCotonoma}
import cotoami.subparts.EditorCoto._
import cotoami.subparts.SelectCotonoma.ExistingCotonoma
import cotoami.subparts.SectionGeomap.{Model => Geomap}

object ModelessSubcoto {

  val DialogId = ModelessDialogId.Subcoto

  case class Model(
      sourceCotoId: Id[Coto],
      targetCotonomas: Seq[ExistingCotonoma],
      postTo: Option[ExistingCotonoma],
      order: Option[Int] = None,
      cotoForm: CotoForm.Model = CotoForm.Model(),
      posting: Boolean = false,
      error: Option[String] = None
  ) {
    def readyToPost: Boolean =
      !posting && postTo.isDefined && cotoForm.hasValidContents

    def post: (Model, Cmd[AppMsg]) =
      (
        copy(posting = true),
        postTo
          .map(target =>
            CotoBackend.postSubcoto(
              sourceCotoId,
              cotoForm.toBackendInput,
              target.cotonoma.id,
              order
            ).toCmd
          )
          .getOrElse(Cmd.none)
          .map(Msg.Posted(cotoForm.visit, _).into)
      )
  }

  object Model {
    def apply(
        sourceCotoId: Id[Coto],
        order: Option[Int],
        defaultCotonomaId: Option[Id[Cotonoma]]
    )(using context: Context): Model = {
      val repo = context.repo
      val postedInIds =
        repo.cotos.get(sourceCotoId).map(_.postedInIds).getOrElse(Seq.empty)

      var targetCotonomaIds =
        repo.cotonomas.getByCotoId(sourceCotoId) match {
          case Some(sourceCotonoma) =>
            (sourceCotonoma.id +: postedInIds) ++ repo.currentCotonomaId
          case None =>
            repo.currentCotonomaId match {
              case Some(current) =>
                if (postedInIds.contains(current)) current +: postedInIds
                else postedInIds :+ current
              case None => postedInIds
            }
        }
      targetCotonomaIds =
        (defaultCotonomaId ++ targetCotonomaIds).toSeq.distinct

      val targetCotonomas =
        targetCotonomaIds.map(repo.cotonomas.get).flatten.map(cotonoma =>
          new ExistingCotonoma(
            cotonoma,
            !repo.canPostCotoTo(cotonoma) ||
              !repo.nodes.canEditItosIn(cotonoma.nodeId)
          )
        )

      Model(
        sourceCotoId = sourceCotoId,
        targetCotonomas = targetCotonomas,
        postTo = targetCotonomas.find(!_.isDisabled),
        order = order
      )
    }
  }

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.ModelessSubcotoMsg(this)
  }

  object Msg {
    case class Open(
        sourceCotoId: Id[Coto],
        order: Option[Int],
        defaultCotonomaId: Option[Id[Cotonoma]]
    ) extends Msg
    case object Focus extends Msg
    case object Close extends Msg
    case class CotoFormMsg(submsg: CotoForm.Msg) extends Msg
    case class TargetCotonomaSelected(dest: Option[ExistingCotonoma])
        extends Msg
    case object Post extends Msg
    case class Posted(visit: Long, result: Either[ErrorJson, (Coto, Ito)]) extends Msg
  }

  def dialogOrderAction(msg: Msg): Option[ModelessDialogOrder.Action] =
    msg match {
      case Msg.Open(_, _, _) => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Focus         => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Close         => Some(ModelessDialogOrder.Action.Close)
      case _                 => None
    }

  def open(
      sourceCotoId: Id[Coto],
      order: Option[Int],
      defaultCotonomaId: Option[Id[Cotonoma]]
  ): Cmd.One[AppMsg] =
    Browser.send(Msg.Open(sourceCotoId, order, defaultCotonomaId).into)

  def close: Cmd.One[AppMsg] =
    Browser.send(Msg.Close.into)

  def update(msg: Msg, model: Option[Model])(using
      context: Context
  ): (Option[Model], Geomap, Cmd[AppMsg]) = {
    val default = (model, context.geomap, Cmd.none)

    (msg, model) match {
      case (Msg.Open(sourceCotoId, order, defaultCotonomaId), _) =>
        (
          Some(Model(sourceCotoId, order, defaultCotonomaId)),
          context.geomap,
          Cmd.none
        )

      case (Msg.Focus, _) =>
        default

      case (Msg.Close, _) =>
        default.copy(_1 = None)

      case (_, None) =>
        default

      case (Msg.CotoFormMsg(submsg), Some(current)) =>
        val (form, geomap, subcmd) = CotoForm.update(submsg, current.cotoForm)
        (
          Some(current.copy(cotoForm = form)),
          geomap,
          subcmd.map(Msg.CotoFormMsg.apply).map(_.into)
        )

      case (Msg.TargetCotonomaSelected(target), Some(current)) =>
        default.copy(_1 = Some(current.copy(postTo = target)))

      case (Msg.Post, Some(current)) if !current.readyToPost =>
        default

      case (Msg.Post, Some(current)) =>
        current.post.pipe { case (updated, cmd) =>
          default.copy(_1 = Some(updated), _3 = cmd)
        }

      case (Msg.Posted(visit, _), Some(current)) if visit != current.cotoForm.visit =>
        default

      case (Msg.Posted(_, Right(_)), Some(current)) =>
        (Some(current.copy(posting = false)), context.geomap, close)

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
    import cotoami.subparts.PanelNodes
    val text = context.i18n.text
    val form = model.cotoForm
    def edit(msg: CotoForm.Msg): Unit = dispatch(Msg.CotoFormMsg(msg))
    def submit(): Unit = dispatch(Msg.Post)
    val heading = v.group()(v.span(v.className := "title-icon")(
      v.span(v.className := "material-symbols arrow")("subdirectory_arrow_right"),
      PanelNodes.icon(Coto.IconName)), text.ModelessSubcoto_title)
    val before = v.group()(
      v.section(v.className := "source")(context.repo.cotos.get(model.sourceCotoId).map(lists.embedded(_))),
      v.section(v.className := "ito")(v.div(v.className := "ito-icon")(PanelNodes.icon("arrow_downward"))))
    val actions = CotoForm.actionView(form, model.readyToPost, model.posting,
      "post", text.Post, submit)(using context, edit)
    val after = v.section(v.className := "post")(
      v.div(v.className := "post-to")(
        v.div(v.className := "label")(s"${text.PostTo}:"),
        SelectCotonoma.view(placeholder = s"${text.PostTo}...", openAbove = true,
          options = model.targetCotonomas, currentCotonomaId = context.repo.currentCotonomaId,
          currentMarkLabel = Some("current"), value = model.postTo,
          onChange = option => dispatch(Msg.TargetCotonomaSelected(
            option.collect { case selected: ExistingCotonoma => selected }))),
        v.div(v.className := "space")()),
      v.div(v.className := "inline-editor-actions")(actions))
    val css = "modeless-subcoto" + (if (form.mediaBlob.isDefined) " with-media-content" else "")
    ModelessDialogFrame.layer(css, heading, ModelessDialogFrame.ArticleWidth, DialogId,
      () => dispatch(Msg.Focus), () => dispatch(Msg.Close), model.error)(
      v.group()(before, CotoForm.view(form, lists, Some(submit), vertical = true)(using context, edit), after))
  }

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    ModelessDialogFrame.editor(lists => view(model, lists)).getOrElse(legacy(model))

  private def legacy(model: Model)(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val sourceCoto = context.repo.cotos.get(model.sourceCotoId)
    ModelessDialogFrame(
      dialogClasses = Seq(
        "modeless-subcoto" -> true,
        "with-media-content" -> model.cotoForm.mediaBlob.isDefined
      ),
      title = Fragment(
        span(className := "title-icon")(
          materialSymbol("subdirectory_arrow_right", "arrow"),
          materialSymbol(Coto.IconName)
        ),
        context.i18n.text.ModelessSubcoto_title
      ),
      onClose = () => dispatch(Msg.Close),
      onFocus = () => dispatch(Msg.Focus),
      zIndex = context.modeless.dialogZIndex(DialogId),
      initialWidth =
        "min(calc(var(--max-article-width) + (var(--block-spacing-horizontal) * 2)), calc(100vw - 32px))",
      error = model.error
    )(
      section(className := "source")(
        sourceCoto.map(articleCoto)
      ),
      section(className := "ito")(
        div(className := "ito-icon")(
          materialSymbol("arrow_downward")
        )
      ),
      CotoForm(
        form = model.cotoForm,
        vertical = true,
        onCtrlEnter = Some(() => dispatch(Msg.Post))
      )(using
        context,
        (submsg: CotoForm.Msg) => dispatch(Msg.CotoFormMsg(submsg))
      ),
      sectionPost(model)
    )
  }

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

  private def sectionPost(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "post")(
      div(className := "post-to")(
        div(className := "label")(s"${context.i18n.text.PostTo}:"),
        SelectCotonoma(
          placeholder = s"${context.i18n.text.PostTo}...",
          openAbove = true,
          options = model.targetCotonomas,
          currentCotonomaId = context.repo.currentCotonomaId,
          currentMarkLabel = Some("current"),
          value = model.postTo,
          onChange = option => {
            dispatch(
              Msg.TargetCotonomaSelected(
                option.collect { case option: ExistingCotonoma =>
                  option
                }
              )
            )
          }
        ),
        div(className := "space")()
      ),
      CotoForm.actions(
        model.cotoForm, model.readyToPost, model.posting,
        "post", context.i18n.text.Post, () => dispatch(Msg.Post), inline = true
      )(using context, submsg => dispatch(Msg.CotoFormMsg(submsg)))
    )

}
