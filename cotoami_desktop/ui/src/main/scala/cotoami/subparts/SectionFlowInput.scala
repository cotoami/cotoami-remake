package cotoami.subparts

import marubinotto.fui.toCmd
import scala.util.chaining._
import scala.annotation.unused
import scala.scalajs.js

import org.scalajs.dom
import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import com.softwaremill.quicklens._

import marubinotto.optionalClasses
import marubinotto.fui._
import marubinotto.components.{materialSymbol, SplitPane}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{
  Coto,
  Cotonoma,
  Geolocation,
  Id,
  WaitingPost,
  WaitingPosts
}
import cotoami.backend.{CotoBackend, CotonomaBackend, ErrorJson}
import cotoami.subparts.EditorCoto._
import cotoami.subparts.modeless.ModelessCoto
import cotoami.subparts.modeless.ModelessNewCoto
import cotoami.subparts.SectionGeomap.{Model => Geomap}

object SectionFlowInput {
  import marubinotto.vdom.html as v
  import marubinotto.react.VDomHost

  final val DraftStorageKey = "NewCotoDraft"

  case class Options(
      showOpenNewCotoModal: Boolean = true,
      allowCotonomaForm: Boolean = true,
      showPostTo: Boolean = true,
      persistDraft: Boolean = true
  )

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      form: Form = CotoForm.Model(),
      folded: Boolean = true,
      focused: Boolean = false,
      interacting: Boolean = false,
      posting: Boolean = false,
      persistDraft: Boolean = true,
      pendingPost: Option[String] = None
  ) {
    def finishPost(id: String): Model =
      if (pendingPost.contains(id)) copy(posting = false, pendingPost = None)
      else this

    def onFocusChange: Model =
      copy(posting = false).pipe { model =>
        form match {
          case form: CotoForm.Model if form.hasContents => model
          case _                                        =>
            model.copy(
              form = CotoForm.Model(),
              folded = true
            )
        }
      }

    def hasContents: Boolean = form.hasContents

    def readyToPost: Boolean = !posting && form.hasValidContents

    def setGeolocation(location: Option[Geolocation]): Model =
      copy(
        form = form match {
          case form: CotoForm.Model     => form.copy(geolocation = location)
          case form: CotonomaForm.Model => form
        }
      )

    def clear: Model =
      copy(
        form = form match {
          case form: CotoForm.Model     => CotoForm.Model()
          case form: CotonomaForm.Model => CotonomaForm.Model()
        },
        interacting = false,
        folded = !focused
      )

    def save: Cmd[AppMsg] =
      if (persistDraft)
        form match {
          case form: CotoForm.Model =>
            Cmd.exec(
              Browser.setLocalStorage(DraftStorageKey, form.contentInput)
            )
          case _ => Cmd.none
        }
      else
        Cmd.none

    def restore: Cmd[AppMsg] =
      if (persistDraft)
        form match {
          case form: CotoForm.Model =>
            Browser.getLocalStorage(DraftStorageKey).toCmd.map(
              Msg.ContentRestored(form.visit, _).into
            )
          case _ => Cmd.none
        }
      else
        Cmd.none
  }

  def init(persistDraft: Boolean = true): (Model, Cmd[AppMsg]) = {
    val model = Model(persistDraft = persistDraft)
    (model, model.restore)
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.FlowInputMsg(this)
  }

  object Msg {
    case object SetCotoForm extends Msg
    case object SetCotonomaForm extends Msg
    case object OpenNewCotoModal extends Msg
    case class CotoFormMsg(submsg: CotoForm.Msg) extends Msg
    case class CotonomaFormMsg(submsg: CotonomaForm.Msg) extends Msg
    case class ContentRestored(visit: Long, content: Option[String]) extends Msg
    case class ReplaceCotoDraft(content: String, preview: Boolean) extends Msg
    case class SetFolded(folded: Boolean) extends Msg
    case object Focus extends Msg
    case object Blur extends Msg
    case class AfterInteraction(visit: Long, action: Msg) extends Msg
    case object InteractionStart extends Msg
    case object InteractionEnd extends Msg
    case object Clear extends Msg
    case object Post extends Msg
    case class PostCoto(
        form: CotoForm.Model,
        mediaContent: Option[(String, String)]
    ) extends Msg
    case class CotoPosted(postId: String, result: Either[ErrorJson, Coto])
        extends Msg
    case class CotonomaPosted(
        postId: String,
        result: Either[ErrorJson, (Cotonoma, Coto)]
    ) extends Msg
  }

  def update(
      msg: Msg,
      currentModel: Model,
      waitingPosts: WaitingPosts,
      persistDraft: Option[Boolean] = None
  )(using
      context: Context
  ): (Model, Geomap, WaitingPosts, Cmd[AppMsg]) = {
    val model =
      currentModel.copy(
        persistDraft = persistDraft.getOrElse(currentModel.persistDraft)
      )
    val default = (model, context.geomap, waitingPosts, Cmd.none)
    (msg, model.form, context.repo.currentCotonoma) match {
      case (Msg.AfterInteraction(visit, action), _, _) =>
        if (model.form.visit == visit) update(action, model, waitingPosts)
        else default

      case (Msg.SetCotoForm, _, _) =>
        model.copy(form = CotoForm.Model(), interacting = false) match {
          case model =>
            default.copy(
              _1 = model,
              _4 = model.restore ++
                Browser.send(
                  SectionTimeline.Msg.SetOnlyCotonomas(false).into
                )
            )
        }

      case (Msg.SetCotonomaForm, cotoForm: CotoForm.Model, _) =>
        default.copy(
          _1 = model.copy(form = CotonomaForm.Model(), interacting = false),
          _2 =
            // If the focused location has been set by EXIF info,
            // Swithcing to CotonomaForm will abandon the focused location
            // as well as the media content.
            if (context.geomap.focusedLocation == cotoForm.mediaLocation)
              context.geomap.copy(focusedLocation = None)
            else
              context.geomap,
          _4 = Browser.send(
            SectionTimeline.Msg.SetOnlyCotonomas(true).into
          )
        )

      case (Msg.OpenNewCotoModal, form: CotoForm.Model, Some(_)) =>
        val cleared =
          model.copy(focused = false, interacting = false).clear
        default.copy(
          _1 = cleared,
          _4 = ModelessNewCoto.open(form) ++
            cleared.save
        )

      case (Msg.CotoFormMsg(submsg), cotoForm: CotoForm.Model, _) => {
        val (form, geomap, subcmd) = CotoForm.update(submsg, cotoForm)
        model
          .modify(_.form).setTo(form)
          .modify(_.folded).using(folded =>
            if (submsg.isInstanceOf[CotoForm.Msg.ContentInput])
              false
            else
              folded
          )
          .pipe { model =>
            default.copy(
              _1 = model,
              _2 = geomap,
              _4 = submsg match {
                case CotoForm.Msg.ContentInput(_) => model.save
                case _ => subcmd.map(Msg.CotoFormMsg.apply).map(_.into)
              }
            )
          }
      }

      case (
            Msg.CotonomaFormMsg(submsg),
            cotonomaForm: CotonomaForm.Model,
            _
          ) => {
        val (form, subcmd) = CotonomaForm.update(submsg, cotonomaForm)
        model
          .modify(_.form).setTo(form)
          .modify(_.folded).using(folded =>
            if (submsg.isInstanceOf[CotonomaForm.Msg.CotonomaNameInput])
              false
            else
              folded
          )
          .pipe { model =>
            default.copy(
              _1 = model,
              _4 = subcmd.map(Msg.CotonomaFormMsg.apply).map(_.into)
            )
          }
      }

      case (Msg.ContentRestored(visit, Some(content)), form: CotoForm.Model, _)
          if visit == form.visit =>
        default.copy(
          _1 =
            if (form.contentInput.isBlank)
              model.copy(
                form = form.copy(contentInput = content),
                folded = content.isBlank
              )
            else
              model.copy(folded = false)
        )

      case (Msg.ReplaceCotoDraft(content, preview), _, _) => {
        val updated =
          model.copy(
            form = CotoForm.Model(
              inPreview = preview,
              contentInput = content
            ),
            folded = false,
            focused = true,
            interacting = false,
            posting = false
          )
        default.copy(_1 = updated, _4 = updated.save)
      }

      case (Msg.SetFolded(folded), _, _) =>
        default.copy(_1 = model.copy(folded = folded))

      case (Msg.Focus, _, _) =>
        default.copy(_1 =
          model.copy(folded = false, focused = true)
            .setGeolocation(context.geomap.focusedLocation)
        )

      case (Msg.Blur, _, _) =>
        if (model.interacting)
          default
        else
          default.copy(_1 =
            model.copy(focused = false, folded = !model.hasContents)
          )

      case (Msg.InteractionStart, _, _) =>
        default.copy(_1 =
          model.copy(folded = false, focused = true, interacting = true)
        )

      case (Msg.InteractionEnd, _, _) =>
        default.copy(_1 = model.copy(interacting = false))

      case (Msg.Clear, _, _) => {
        val cleared =
          model.copy(focused = false, interacting = false).clear
        default.copy(
          _1 = cleared,
          _2 = context.geomap.copy(focusedLocation = None),
          _4 = cleared.save
        )
      }

      case (Msg.Post, _, _) if PanelBuild.editor && !model.readyToPost =>
        default

      case (Msg.Post, form: CotoForm.Model, Some(cotonoma)) => {
        val postId = s"${WaitingPost.newPostId()}-${form.visit}"
        model
          .copy(
            posting = true,
            pendingPost = Some(postId),
            focused = model.focused && !form.inPreview
          )
          .clear
          .pipe { model =>
            default.copy(
              _1 = model,
              _2 = context.geomap.copy(focusedLocation = None),
              _3 = waitingPosts.addCoto(
                postId,
                form.content,
                form.summary,
                form.mediaBlob.map(blob => (blob, blob.`type`)),
                cotonoma
              ),
              _4 = postCoto(postId, form, cotonoma.id) ++
                model.save
            )
          }
      }

      case (Msg.Post, form: CotonomaForm.Model, Some(cotonoma)) => {
        val postId = s"${WaitingPost.newPostId()}-${form.visit}"
        model.copy(posting = true, pendingPost = Some(postId)).clear match {
          case model =>
            default.copy(
              _1 = model,
              _2 = context.geomap.copy(focusedLocation = None),
              _3 = waitingPosts.addCotonoma(postId, form.name, cotonoma),
              _4 = postCotonoma(postId, form, cotonoma.id)
            )
        }
      }

      case (Msg.CotoPosted(postId, Right(_)), _, _) =>
        default.copy(
          _1 = model.finishPost(postId),
          _3 = waitingPosts.remove(postId)
        )

      case (Msg.CotoPosted(postId, Left(e)), _, _) => {
        default.copy(
          _1 = model.finishPost(postId),
          _3 = waitingPosts.setError(
            postId,
            s"Couldn't post this coto: ${js.JSON.stringify(e)}"
          ),
          _4 = cotoami.error("Couldn't post a coto.", e)
        )
      }

      case (Msg.CotonomaPosted(postId, Right((_, _))), _, _) =>
        default.copy(
          _1 = model.finishPost(postId),
          _3 = waitingPosts.remove(postId)
        )

      case (Msg.CotonomaPosted(postId, Left(e)), _, _) => {
        val error = js.JSON.stringify(e)
        default.copy(
          _1 = model.finishPost(postId),
          _3 = waitingPosts.setError(
            postId,
            s"Couldn't post this cotonoma: ${error}"
          ),
          _4 = cotoami.error("Couldn't post a cotonoma.", Some(error))
        )
      }

      case _ => default
    }
  }

  private def postCoto(
      postId: String,
      form: CotoForm.Model,
      postTo: Id[Cotonoma]
  ): Cmd.One[AppMsg] =
    CotoBackend.post(form.toBackendInput, postTo).toCmd
      .map(Msg.CotoPosted(postId, _).into)

  private def postCotonoma(
      postId: String,
      form: CotonomaForm.Model,
      postTo: Id[Cotonoma]
  ): Cmd.One[AppMsg] =
    CotonomaBackend.post(form.name, None, None, postTo).toCmd
      .map(Msg.CotonomaPosted(postId, _).into)

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  private def headerView(
      model: Model,
      currentCotonoma: Cotonoma,
      options: Options
  )(using context: Context, dispatch: Into[AppMsg] => Unit): marubinotto.vdom.VNode = {
    def switchButton(
        css: String,
        icon: String,
        label: String,
        active: Boolean,
        msg: Msg
    ) =
      v.button(
        v.className := css,
        v.disabled := active,
        v.onClick := (_ => dispatch(msg))
      )(
        v.span(v.className := "label")(
          v.span(v.className := "material-symbols")(icon),
          label
        )
      )
    v.group()(
      Option.when(options.showPostTo) {
        v.section(
          v.className := "posting-to",
          v.onDoubleClick := (_ =>
            context.repo.cotos.get(currentCotonoma.cotoId)
              .foreach(coto => dispatch(ModelessCoto.Msg.Open(coto)))
          )
        )(
          context.repo.nodes.get(currentCotonoma.nodeId).map(node =>
            v.img(
              v.className := "node-icon",
              v.alt := node.name,
              v.src := node.iconUrl
            )()
          ),
          currentCotonoma.name
        )
      },
      Option.when(options.allowCotonomaForm) {
        val allowed = context.repo.canPostCotonoma
        v.section(
          v.className := (if (allowed) "coto-type-switch"
                          else "coto-type-switch cotonoma-disabled")
        )(
          switchButton(
            "new-coto default",
            Coto.IconName,
            context.i18n.text.Coto,
            model.form.isInstanceOf[CotoForm.Model],
            Msg.SetCotoForm
          ),
          Option.when(allowed)(
            switchButton(
              "new-cotonoma default",
              Cotonoma.IconName,
              context.i18n.text.Cotonoma,
              model.form.isInstanceOf[CotonomaForm.Model],
              Msg.SetCotonomaForm
            )
          )
        )
      }
    )
  }

  private def buttonsView(model: Model, form: Option[CotoForm.Model])(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode =
    v.group()(
      v.button(
        v.className := "clear contrast outline",
        v.disabled := (model.posting || !model.hasContents),
        v.onClick := (_ => dispatch(Msg.Clear))
      )(context.i18n.text.Clear),
      v.div(v.className := "primary-buttons")(
        form.map(f =>
          CotoForm.previewButtonView(f)(using
            context,
            submsg => dispatch(Msg.CotoFormMsg(submsg))
          )
        ),
        v.button(
          v.className := "post",
          v.disabled := !model.readyToPost,
          v.ariaBusy := model.posting.toString,
          v.onClick := (_ => dispatch(Msg.Post))
        )(
          context.i18n.text.Post,
          v.span(v.className := "shortcut-help")("(Ctrl + Enter)")
        )
      )
    )

  private def openView(
      model: Model,
      classes: String
  )(using context: Context, dispatch: Into[AppMsg] => Unit): marubinotto.vdom.VNode =
    v.button(
      v.className := classes,
      v.title := context.i18n.text.ModelessNewCoto_title,
      v.disabled := model.posting,
      v.onMouseDown := (e => {
        val editor = e.currentTarget.asInstanceOf[dom.Element].closest(".flow-input-editor-shell")
        val active = dom.document.activeElement
        if (editor != null && editor.contains(active))
          active.asInstanceOf[dom.HTMLElement].blur()
        e.preventDefault()
        e.stopPropagation()
      }),
      v.onClick := (_ => dispatch(Msg.OpenNewCotoModal))
    )(PanelNodes.icon("open_in_new"))

  private[cotoami] def view(model: Model, currentCotonoma: Cotonoma, lists: ArticleLists,
      editorHeight: Int, onEditorHeightChanged: Int => Unit, options: Options = Options()
  )(using context: Context, dispatch: Into[AppMsg] => Unit): marubinotto.vdom.VNode = {
    import marubinotto.components.SplitView
    def submit(): Unit = dispatch(Msg.Post)
    def edit(msg: CotoForm.Msg): Unit = dispatch(Msg.CotoFormMsg(msg))
    def post(validation: marubinotto.Validation.Result, form: Option[CotoForm.Model]) =
      v.div(v.className := "post")(
        validation.firstError.map(e => v.section(v.className := "validation-error")(e.defaultMessage)),
        v.section(v.className := "post")(v.div(v.className := "buttons")(buttonsView(model, form))))
    def finishInteraction(): Unit =
      dom.window.setTimeout(
        () =>
          dispatch(Msg.AfterInteraction(model.form.visit, Msg.InteractionEnd)),
        0
      )

    v.section(
      v.className := optionalClasses(
        Seq(
          ("flow-input", true),
          ("folded", model.folded)
        )
      ),
      v.onFocusIn := (_ => dispatch(Msg.Focus)),
      v.onFocusOut := (e => {
        val container = e.currentTarget.asInstanceOf[dom.Element]
        dom.window.setTimeout(
          () =>
            dom.document.activeElement match {
              case active: dom.Node if container.contains(active) =>
              case _ if dom.document.contains(container)          =>
                dispatch(Msg.AfterInteraction(model.form.visit, Msg.Blur))
              case _ => ()
            },
          0
        )
      }),
      v.onMouseDown := (_ => dispatch(Msg.InteractionStart)),
      v.onMouseUp := (_ => finishInteraction()),
      v.onClick := (_ => finishInteraction())
    )(
      Option.when(options.showPostTo || options.allowCotonomaForm) {
        v.header()(headerView(model, currentCotonoma, options))
      },
      model.form match {
        case form: CotoForm.Model =>
          val editor = SplitView(SplitView.Layout(false, editorHeight, resizable = !model.folded,
            onPrimarySizeChanged = onEditorHeightChanged),
            SplitView.Pane(v.div(v.className := "flow-input-editor-shell")(
              CotoForm.editorView(form, lists, Some(submit), None, false, false)(using context, edit),
              Option.when(!form.inPreview && options.showOpenNewCotoModal)(
                v.div(v.className := "inline-editor-actions")(openView(model, "default open-new-coto-modal overlay")))
            ), "coto-form-pane"),
            SplitView.Pane(v.group()(
              CotoForm.attributeView(form)(using context, edit).map(rows => v.ul(v.className := "attributes")(rows)),
              post(form.validate, Some(form)))))
          CotoForm.withMedia(form, editor, css = "coto-form-with-media")(using edit)
        case form: CotonomaForm.Model =>
          v.group()(v.div(v.className := "cotonoma-form")(
            DraftEditor.view(CotonomaForm.LocalDraftNameInput.Props(form,
              context.i18n.text.EditorCoto_placeholder_newCotonomaName, None, None, Some(submit),
              msg => dispatch(Msg.CotonomaFormMsg(msg))))),
            post(form.validation, None))
      }
    )
  }

  def apply(
      model: Model,
      currentCotonoma: Cotonoma,
      @unused _geomap: Geomap,
      editorHeight: Int,
      onEditorHeightChanged: Int => Unit,
      options: Options = Options()
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    def finishInteraction(): Unit =
      dom.window.setTimeout(
        () =>
          dispatch(Msg.AfterInteraction(model.form.visit, Msg.InteractionEnd)),
        0
      )

    section(
      className := optionalClasses(
        Seq(
          ("flow-input", true),
          ("folded", model.folded)
        )
      ),
      onFocus := (_ => dispatch(Msg.Focus)),
      onBlur := (e => {
        val container = e.currentTarget.asInstanceOf[dom.Element]
        dom.window.setTimeout(
          () =>
            dom.document.activeElement match {
              case active: dom.Node if container.contains(active) =>
              case _ if dom.document.contains(container)          =>
                dispatch(Msg.AfterInteraction(model.form.visit, Msg.Blur))
              case _ => ()
            },
          0
        )
      }),
      onMouseDown := (_ => dispatch(Msg.InteractionStart)),
      onMouseUp := (_ => finishInteraction()),
      onClick := (_ => finishInteraction())
    )(
      Option.when(options.showPostTo || options.allowCotonomaForm) {
        header(model, currentCotonoma, options)
      },
      model.form match {
        case form: CotoForm.Model => {
          val divForm = formCoto(
            form,
            model,
            editorHeight,
            onEditorHeightChanged,
            options
          )

          CotoForm.sectionMediaPreview(form)(using
            submsg => dispatch(Msg.CotoFormMsg(submsg))
          ) match {
            case Some(mediaPreview) =>
              SplitPane(
                vertical = false,
                initialPrimarySize = 300,
                className = Some("coto-form-with-media"),
                primary = SplitPane.Primary.Props()(mediaPreview),
                secondary = SplitPane.Secondary.Props()(divForm)
              )

            case None => divForm
          }
        }

        case form: CotonomaForm.Model =>
          formCotonoma(form, model)
      }
    )
  }

  private def header(
      model: Model,
      currentCotonoma: Cotonoma,
      options: Options
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    if (PanelBuild.editor) VDomHost.header(headerView(model, currentCotonoma, options))
    else
      marubinotto.react.html.header()(
        Option.when(options.showPostTo) {
          section(
            className := "posting-to",
            onDoubleClick := (_ =>
              context.repo.cotos.get(currentCotonoma.cotoId)
                .foreach(coto => dispatch(ModelessCoto.Msg.Open(coto)))
            )
          )(
            context.repo.nodes.get(currentCotonoma.nodeId)
              .map(PartsNode.imgNode(_)),
            currentCotonoma.name
          )
        },
        Option.when(options.allowCotonomaForm) {
          section(
            className := optionalClasses(
              Seq(
                ("coto-type-switch", true),
                ("cotonoma-disabled", !context.repo.canPostCotonoma)
              )
            )
          )(
            button(
              className := "new-coto default",
              disabled := model.form.isInstanceOf[CotoForm.Model],
              onClick := (_ => dispatch(Msg.SetCotoForm))
            )(
              span(className := "label")(
                materialSymbol(Coto.IconName),
                context.i18n.text.Coto
              )
            ),
            Option.when(context.repo.canPostCotonoma) {
              button(
                className := "new-cotonoma default",
                disabled := model.form.isInstanceOf[CotonomaForm.Model],
                onClick := (_ => dispatch(Msg.SetCotonomaForm))
              )(
                span(className := "label")(
                  materialSymbol(Cotonoma.IconName),
                  context.i18n.text.Cotonoma
                )
              )
            }
          )
        }
      )

  private def formCoto(
      form: CotoForm.Model,
      model: Model,
      editorHeight: Int,
      onEditorHeightChanged: Int => Unit,
      options: Options
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    SplitPane(
      vertical = false,
      initialPrimarySize = editorHeight,
      resizable = !model.folded,
      onPrimarySizeChanged = Some(onEditorHeightChanged),
      primary = SplitPane.Primary.Props(className = Some("coto-form-pane"))(
        div(className := "flow-input-editor-shell")(
          CotoForm.sectionEditorOrPreview(
            form = form,
            onCtrlEnter = Some(() => dispatch(Msg.Post)),
            showLineNumbers = false
          )(using context, submsg => dispatch(Msg.CotoFormMsg(submsg))),
          Option.when(!form.inPreview && options.showOpenNewCotoModal) {
            buttonOpenNewCotoModal(
              model = model,
              classes = "default open-new-coto-modal overlay"
            )
          }
        )
      ),
      secondary = SplitPane.Secondary.Props()(
        CotoForm.ulAttributes(form)(using
          context,
          submsg => dispatch(Msg.CotoFormMsg(submsg))
        ),
        div(className := "post")(
          CotoForm.sectionValidationError(form),
          section(className := "post")(
            buttons(model, Some(form))
          )
        )
      )
    )

  private def formCotonoma(
      form: CotonomaForm.Model,
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    Fragment(
      div(className := "cotonoma-form")(
        CotonomaForm.inputName(
          model = form,
          onCtrlEnter = Some(() => dispatch(Msg.Post))
        )(using context, submsg => dispatch(Msg.CotonomaFormMsg(submsg)))
      ),
      div(className := "post")(
        CotoForm.validationError(form.validation),
        section(className := "post")(
          buttons(model, None)
        )
      )
    )

  private def buttons(model: Model, form: Option[CotoForm.Model])(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    if (PanelBuild.editor) VDomHost("buttons", buttonsView(model, form))
    else
      div(className := "buttons")(
        buttonClear(model),
        div(className := "primary-buttons")(
          form.map(f =>
            CotoForm.buttonPreview(f)(using
              context,
              submsg => dispatch(Msg.CotoFormMsg(submsg))
            )
          ),
          buttonPost(model)
        )
      )

  private def buttonClear(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    button(
      className := "clear contrast outline",
      disabled := model.posting || !model.hasContents,
      onClick := (_ => dispatch(Msg.Clear))
    )(
      context.i18n.text.Clear
    )

  private def buttonPost(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    button(
      className := "post",
      disabled := !model.readyToPost,
      aria - "busy" := model.posting.toString(),
      onClick := (_ => dispatch(Msg.Post))
    )(
      context.i18n.text.Post,
      span(className := "shortcut-help")("(Ctrl + Enter)")
    )

  private def buttonOpenNewCotoModal(
      model: Model,
      classes: String
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    if (PanelBuild.editor) VDomHost("inline-editor-actions", openView(model, classes))
    else button(
      className := classes,
      title := context.i18n.text.ModelessNewCoto_title,
      disabled := model.posting,
      onMouseDown := (e => {
        e.preventDefault()
        e.stopPropagation()
      }),
      onClick := (_ => dispatch(Msg.OpenNewCotoModal))
    )(
      materialSymbol("open_in_new")
    )
}
