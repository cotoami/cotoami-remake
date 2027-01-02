package cotoami.subparts

import marubinotto.fui.toCmd

import scala.util.chaining._
import org.scalajs.dom
import com.softwaremill.quicklens._

import marubinotto.react._
import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.Hooks._
import marubinotto.react.html._
import marubinotto.react.SyntheticMouseEvent

import marubinotto.fui.{Browser, Cmd}
import marubinotto.Validation
import marubinotto.components.{
  materialSymbol,
  toolButton,
  MarkdownEditor,
  ScrollArea,
  SplitPane
}

import cotoami.Context
import cotoami.models.{Coto, Cotonoma, DateTimeRange, Geolocation, Id, Node}
import cotoami.backend.{CotoInput, CotonomaBackend, ErrorJson}
import cotoami.subparts.SectionGeomap.{Model => Geomap}

object EditorCoto {
  // React state drives debouncing. The ref also sees composition boundaries
  // synchronously when the shortcut arrives before the next render.
  private def useDraftIme() = {
    val (active, setActive) = useState(false)
    val composing = useRef(false)
    def change(value: Boolean): Unit = {
      composing.current = value
      setActive(value)
    }
    def submit(e: SyntheticKeyboardEvent[?]): Boolean =
      !composing.current && detectCtrlEnter(e)
    (active, change, submit)
  }

  // Record edits synchronously so blur and IME confirmation see the last
  // input even before React renders. Keep the focused DOM node across visits.
  private def useField(visit: Long, value: String) = {
    val previous = useRef(visit)
    val field = useRef(new DraftEditor.Field(value))
    val (draft, setDraft) = useState(value)
    useLayoutEffect(
      () => {
        if (previous.current != visit) {
          previous.current = visit
          field.current = new DraftEditor.Field(value)
        } else field.current.receive(value)
        if (field.current.draft != draft) setDraft(field.current.draft)
      },
      Seq(visit.toString, value)
    )
    def edit(next: String): Unit = {
      field.current.draft = next
      setDraft(next)
    }
    (draft, edit, field)
  }

  private var serial = 0L
  private[subparts] def freshId(): Long = {
    serial += 1
    serial
  }

  sealed trait Form {
    def visit: Long
    def hasContents: Boolean
    def hasValidContents: Boolean
  }

  /////////////////////////////////////////////////////////////////////////////
  // CotoForm
  /////////////////////////////////////////////////////////////////////////////

  object CotoForm {
    private val DraftSyncDelayMs = 300

    case class Model(
        isCotonoma: Boolean = false,
        inPreview: Boolean = false,
        summaryInput: String = "",
        contentInput: String = "",
        dateTimeRange: Option[DateTimeRange] = None,
        geolocation: Option[Geolocation] = None,
        mediaBlob: Option[dom.Blob] = None,
        encodingMedia: Boolean = false,
        mediaBase64: Option[(String, String)] = None,
        mediaDateTime: Option[DateTimeRange] = None,
        mediaLocation: Option[Geolocation] = None,
        visit: Long = freshId(),
        mediaRevision: Long = 0
    ) extends Form {
      def hasContents: Boolean =
        !summaryInput.isBlank || !contentInput.isBlank || mediaBase64.isDefined

      def summary: Option[String] =
        Option.when(!summaryInput.isBlank())(summaryInput.trim)

      def content: String = contentInput.trim

      def validate: Validation.Result =
        if (summaryInput.isBlank && contentInput.isBlank)
          Validation.Result.notYetValidated
        else {
          val errors =
            summary.map(Coto.validateSummary).getOrElse(Seq.empty) ++
              Coto.validateContent(content, isCotonoma)
          Validation.Result(errors)
        }

      private def tagged(msg: Msg): Msg =
        Msg.MediaResponse(visit, mediaRevision, msg)

      def scanMediaMetadata: Cmd[Msg] =
        mediaBlob.map(blob =>
          Geolocation.fromExif(blob).map {
            case Right(location) =>
              Msg.ExifLocationDetected(Right(location))
            case Left(t) => Msg.ExifLocationDetected(Left(t.toString))
          } ++
            DateTimeRange.fromExif(blob).map {
              case Right(timeRange) =>
                Msg.ExifDateTimeDetected(Right(timeRange))
              case Left(t) => Msg.ExifDateTimeDetected(Left(t.toString))
            }
        ).getOrElse(Cmd.none).map(tagged)

      def encodeMedia: (Model, Cmd[Msg]) =
        mediaBlob.map { blob =>
          (
            copy(encodingMedia = true),
            Browser.encodeAsBase64(blob, true).toCmd.map {
              case Right(base64) =>
                Msg.MediaContentEncoded(Right((base64, blob.`type`)))
              case Left(_) =>
                Msg.MediaContentEncoded(
                  Left("Media content encoding error.")
                )
            }.map(tagged)
          )
        }.getOrElse((this, Cmd.none))

      def hasValidContents: Boolean =
        // validate.validated is not necessarily required for a media-only coto.
        hasContents && !validate.failed

      def isMediaDateTimeNotUsed: Boolean =
        mediaDateTime.isDefined && dateTimeRange != mediaDateTime

      def isMediaLocationNotUsed: Boolean =
        mediaLocation.isDefined && geolocation != mediaLocation

      def isGeomapLocationNotUsed(map: Geomap): Boolean =
        map.focusedLocation.isDefined && geolocation != map.focusedLocation

      def toBackendInput: CotoInput =
        CotoInput(content, summary, mediaBase64, geolocation, dateTimeRange)
    }

    object Model {
      def forUpdate(original: Coto): Model =
        CotoForm.Model(
          isCotonoma = original.isCotonoma,
          summaryInput = original.summary.getOrElse(""),
          contentInput = original.content.getOrElse(""),
          dateTimeRange = original.dateTimeRange,
          geolocation = original.geolocation,
          mediaBlob = original.mediaBlob.map(_._1),
          // The content of `mediaBase64` will be used only if the media content has been
          // changed, so let's set dummy data here to avoid the cost of base64-encoding
          // `mediaBlob` and just to denote that the coto has some media content
          // (cf. `CotoForm.Model.hasContents`).
          mediaBase64 = original.mediaBlob.map { case (_, t) => ("", t) }
        )
    }

    sealed trait Msg

    object Msg {
      case class MediaResponse(visit: Long, revision: Long, result: Msg)
          extends Msg
      case object TogglePreview extends Msg
      case class SummaryInput(summary: String) extends Msg
      case class ContentInput(content: String) extends Msg
      case class FileInput(file: dom.Blob) extends Msg
      case class ExifLocationDetected(
          result: Either[String, Option[Geolocation]]
      ) extends Msg
      case class ExifDateTimeDetected(
          result: Either[String, Option[DateTimeRange]]
      ) extends Msg
      case class MediaContentEncoded(result: Either[String, (String, String)])
          extends Msg
      case object DeleteMediaContent extends Msg
      case object DeleteDateTimeRange extends Msg
      case object DeleteGeolocation extends Msg
      case object UseMediaDateTime extends Msg
      case object UseGeomapLocation extends Msg
      case object UseMediaLocation extends Msg
    }

    def update(msg: Msg, model: Model)(using
        context: Context
    ): (Model, Geomap, Cmd[Msg]) = {
      val default = (model, context.geomap, Cmd.none)
      msg match {
        case Msg.MediaResponse(visit, revision, result) =>
          if (visit == model.visit && revision == model.mediaRevision)
            update(result, model)
          else default

        case Msg.TogglePreview =>
          default.copy(_1 = model.modify(_.inPreview).using(!_))

        case Msg.SummaryInput(summary) =>
          default.copy(_1 = model.copy(summaryInput = summary))

        case Msg.ContentInput(content) =>
          default.copy(_1 = model.copy(contentInput = content))

        case Msg.FileInput(file) =>
          model
            .copy(mediaRevision = model.mediaRevision + 1)
            .modify(_.mediaBlob).setTo(Some(file))
            .modify(_.mediaLocation).setTo(None)
            .encodeMedia
            .pipe { case (model, encodeMedia) =>
              default.copy(
                _1 = model,
                _3 = model.scanMediaMetadata ++ encodeMedia
              )
            }

        case Msg.ExifLocationDetected(Right(location)) =>
          default.copy(
            _1 = model.copy(
              mediaLocation = location,
              geolocation = model.geolocation.orElse(location)
            ),
            _2 = (location, context.geomap.focusedLocation) match {
              case (Some(location), None) => context.geomap.focus(location)
              case _                      => context.geomap
            }
          )

        case Msg.ExifLocationDetected(Left(error)) => {
          println(s"Location detection error: ${error}")
          default
        }

        case Msg.ExifDateTimeDetected(Right(dateTime)) =>
          default.copy(
            _1 = model.copy(
              mediaDateTime = dateTime,
              dateTimeRange = model.dateTimeRange.orElse(dateTime)
            )
          )

        case Msg.ExifDateTimeDetected(Left(error)) => {
          println(s"DateTime detection error: ${error}")
          default
        }

        case Msg.MediaContentEncoded(Right(mediaBase64)) =>
          default.copy(
            _1 = model.copy(
              encodingMedia = false,
              mediaBase64 = Some(mediaBase64)
            )
          )

        case Msg.MediaContentEncoded(Left(e)) => {
          println(e)
          update(Msg.DeleteMediaContent, model)
        }

        case Msg.DeleteMediaContent =>
          default.copy(
            _1 = model.copy(
              mediaRevision = model.mediaRevision + 1,
              mediaBlob = None,
              encodingMedia = false,
              mediaBase64 = None,
              mediaLocation = None,
              mediaDateTime = None
            ),
            _2 = context.geomap.unfocus
          )

        case Msg.DeleteDateTimeRange =>
          default.copy(_1 = model.copy(dateTimeRange = None))

        case Msg.DeleteGeolocation =>
          default.copy(_1 = model.copy(geolocation = None))

        case Msg.UseMediaDateTime =>
          default.copy(_1 = model.copy(dateTimeRange = model.mediaDateTime))

        case Msg.UseGeomapLocation =>
          default.copy(_1 =
            model.copy(geolocation = context.geomap.focusedLocation)
          )

        case Msg.UseMediaLocation =>
          default.copy(
            _1 = model.copy(geolocation = model.mediaLocation),
            _2 = model.mediaLocation match {
              case Some(location) => context.geomap.focus(location)
              case None           => context.geomap
            }
          )
      }
    }

    def apply(
        form: Model,
        onCtrlEnter: Option[() => Unit] = None,
        onFocus: Option[() => Unit] = None,
        vertical: Boolean = false
    )(using
        context: Context,
        dispatch: Msg => Unit
    ): ReactNode = {
      val editor = Fragment(
        sectionEditorOrPreview(
          form,
          onCtrlEnter,
          onFocus,
          showLineNumbers = true
        ),
        ulAttributes(form),
        sectionValidationError(form)
      )
      div(className := "coto-form")(
        sectionMediaPreview(form) match {
          case Some(mediaPreview) =>
            SplitPane(
              vertical = vertical,
              initialPrimarySize = 300,
              primary = SplitPane.Primary.Props()(mediaPreview),
              secondary = SplitPane.Secondary.Props()(editor)
            )
          case None => editor
        }
      )
    }

    private val previewImage = new marubinotto.vdom.Controller.Kind[dom.Blob, Unit]((img, _, _) =>
      new marubinotto.vdom.Controller.Instance[dom.Blob] {
        private var current = Option.empty[(dom.Blob, String)]
        def mount(blob: dom.Blob): Unit = update(blob)
        def update(blob: dom.Blob): Unit = if (!current.exists(_._1 eq blob)) {
          dispose()
          val url = dom.URL.createObjectURL(blob)
          current = Some(blob -> url)
          img.setAttribute("src", url)
        }
        def dispose(): Unit = {
          current.foreach(pair => dom.URL.revokeObjectURL(pair._2))
          current = None
        }
      }
    )

    private[subparts] def editorView(form: Model, lists: ArticleLists,
        onCtrlEnter: Option[() => Unit], onFocus: Option[() => Unit],
        promoting: Boolean, numbers: Boolean
    )(using context: Context, dispatch: Msg => Unit): marubinotto.vdom.VNode = {
      import marubinotto.vdom.{VNode, html as v}
      val text = context.i18n.text
        if (form.inPreview)
          v.section(v.className := "coto-preview fill")(ScrollArea.view(v.group()(
            form.summary.filter(_ => !form.isCotonoma).map(s => v.section(v.className := "summary")(s)),
            v.div(v.className := "content")(lists.editorPreview(form.content))
          )))
        else
          v.section(v.className := "coto-editor fill")(
            DraftEditor.view(LocalDraftTextInputs.Props(form, text.EditorCoto_placeholder_summary,
              if (form.isCotonoma) text.EditorCoto_placeholder_cotonomaContent else text.EditorCoto_placeholder_coto,
              onCtrlEnter, onFocus, None, numbers, dispatch)),
            Option.when(!promoting)(v.div(v.className := "input-image")(
              InputFile.view(VNode.Text(text.EditorCoto_inputImage), file => dispatch(Msg.FileInput(file)))))
          )
    }

    private[subparts] def withMedia(form: Model, editor: marubinotto.vdom.VNode,
        vertical: Boolean = false, promoting: Boolean = false, css: String = ""
    )(using dispatch: Msg => Unit): marubinotto.vdom.VNode = {
      import marubinotto.vdom.html as v
      import marubinotto.components.SplitView
      form.mediaBlob match {
        case None => editor
        case Some(blob) =>
          val media = v.section(v.className := "media-preview fill")(
            v.div(v.className := "media-content")(
              v.img(previewImage.bind(blob)(_ => ()))(),
              Option.when(!promoting)(PanelNodes.tool("delete", "close", "Delete", form.encodingMedia)(
                dispatch(Msg.DeleteMediaContent)))
            ))
          SplitView(SplitView.Layout(vertical, 300, css = css), SplitView.Pane(media), SplitView.Pane(editor))
      }
    }

    private[subparts] def view(form: Model, lists: ArticleLists,
        onCtrlEnter: Option[() => Unit] = None, onFocus: Option[() => Unit] = None,
        vertical: Boolean = false, promoting: Boolean = false
    )(using context: Context, dispatch: Msg => Unit): marubinotto.vdom.VNode = {
      import marubinotto.vdom.html as v
      val content = editorView(form, lists, onCtrlEnter, onFocus, promoting, true)
      val editor = v.group()(content,
        if (promoting) None else attributeView(form).map(rows => v.ul(v.className := "attributes")(rows)),
        form.validate.firstError.map(e => v.section(v.className := "validation-error")(e.defaultMessage)))
      v.div(v.className := "coto-form")(withMedia(form, editor, vertical, promoting))
    }

    def sectionEditorOrPreview(
        form: Model,
        onCtrlEnter: Option[() => Unit] = None,
        onFocus: Option[() => Unit] = None,
        onBlur: Option[() => Unit] = None,
        enableImageInput: Boolean = true,
        showLineNumbers: Boolean = true
    )(using context: Context, dispatch: Msg => Unit): ReactNode =
      if (form.inPreview)
        sectionPreview(form)
      else
        sectionEditor(
          form,
          onCtrlEnter,
          onFocus,
          onBlur,
          enableImageInput,
          showLineNumbers
        )

    def sectionEditor(
        form: Model,
        onCtrlEnter: Option[() => Unit] = None,
        onFocus: Option[() => Unit] = None,
        onBlur: Option[() => Unit] = None,
        enableImageInput: Boolean = true,
        showLineNumbers: Boolean = true
    )(using context: Context, dispatch: Msg => Unit): ReactNode =
      section(className := "coto-editor fill")(
        LocalDraftTextInputs(
          form = form,
          summaryPlaceholder = context.i18n.text.EditorCoto_placeholder_summary,
          contentPlaceholder =
            if (form.isCotonoma)
              context.i18n.text.EditorCoto_placeholder_cotonomaContent
            else context.i18n.text.EditorCoto_placeholder_coto,
          onCtrlEnter = onCtrlEnter,
          onFocus = onFocus,
          onBlur = onBlur,
          showLineNumbers = showLineNumbers,
          onDraftCommitted = dispatch
        ),
        Option.when(enableImageInput) {
          val message = context.i18n.text.EditorCoto_inputImage
          val select = (file: dom.Blob) => dispatch(Msg.FileInput(file))
          if (PanelBuild.editor)
            marubinotto.react.VDomHost(
              "input-image",
              InputFile.view(marubinotto.vdom.VNode.Text(message), select)
            )
          else div(className := "input-image")(InputFile(message, select))
        }
      )

    def sectionPreview(form: Model)(using context: Context): ReactNode =
      section(className := "coto-preview fill")(
        ScrollArea()(
          Option.when(!form.isCotonoma) {
            form.summary.map(section(className := "summary")(_))
          },
          div(className := "content")(
            PartsCoto.sectionTextContent(Some(form.content))
          )
        )
      )

    object LocalDraftTextInputs {
      case class Props(
          form: Model,
          summaryPlaceholder: String,
          contentPlaceholder: String,
          onCtrlEnter: Option[() => Unit],
          onFocus: Option[() => Unit],
          onBlur: Option[() => Unit],
          showLineNumbers: Boolean,
          onDraftCommitted: Msg => Unit
      )

      def apply(
          form: Model,
          summaryPlaceholder: String,
          contentPlaceholder: String,
          onCtrlEnter: Option[() => Unit],
          onFocus: Option[() => Unit],
          onBlur: Option[() => Unit],
          showLineNumbers: Boolean,
          onDraftCommitted: Msg => Unit
      ) =
        view(
          Props(
            form,
            summaryPlaceholder,
            contentPlaceholder,
            onCtrlEnter,
            onFocus,
            onBlur,
            showLineNumbers,
            onDraftCommitted
          )
        )

      private def view(p: Props): ReactNode =
        if (PanelBuild.editor) DraftEditor(p) else component(p)

      val component = FunctionalComponent[Props] { props =>
        val (summaryDraft, setSummaryDraft, summaryField) =
          useField(props.form.visit, props.form.summaryInput)
        val (contentDraft, setContentDraft, contentField) =
          useField(props.form.visit, props.form.contentInput)
        val (imeActive, setImeActive, submitShortcut) = useDraftIme()

        val syncTimerRef = useRef(Option.empty[Int])

        val localForm = props.form.copy(
          summaryInput = summaryDraft,
          contentInput = contentDraft
        )

        def clearScheduledSync(): Unit = {
          syncTimerRef.current.foreach(dom.window.clearTimeout)
          syncTimerRef.current = None
        }

        def syncDraftToModel(): Unit = {
          if (!props.form.isCotonoma)
            summaryField.current.flush(s => props.onDraftCommitted(Msg.SummaryInput(s)))
          contentField.current.flush(s => props.onDraftCommitted(Msg.ContentInput(s)))
        }

        def flushDraft(): Unit = {
          clearScheduledSync()
          syncDraftToModel()
        }

        // Debounced sync while typing.
        useLayoutEffect(
          () => {
            clearScheduledSync()
            if (!imeActive) {
              syncTimerRef.current = Some(
                dom.window.setTimeout(
                  () => {
                    syncTimerRef.current = None
                    syncDraftToModel()
                  },
                  DraftSyncDelayMs.toDouble
                )
              )
            }
          },
          Seq(summaryDraft, contentDraft, imeActive)
        )

        // Prevent stale timer callbacks after unmount.
        useLayoutEffect(
          () => () => clearScheduledSync(),
          Seq.empty
        )

        Fragment(
          Option.when(!props.form.isCotonoma) {
            input(
              className := "summary",
              `type` := "text",
              placeholder := props.summaryPlaceholder,
              value := summaryDraft,
              onFocus := (_ => props.onFocus.foreach(_())),
              onChange := (e => setSummaryDraft(e.currentTarget.value)),
              onBlur := (_ => {
                setImeActive(false)
                flushDraft()
                props.onBlur.foreach(_())
              }),
              onCompositionStart := (_ => setImeActive(true)),
              onCompositionEnd := (_ => {
                setImeActive(false)
                flushDraft()
              }),
              onKeyDown := (e =>
                if (localForm.hasValidContents && submitShortcut(e)) {
                  flushDraft()
                  props.onCtrlEnter.map(_())
                }
              )
            )
          },
          MarkdownEditor(
            value = contentDraft,
            showLineNumbers = props.showLineNumbers,
            onFocus = () => props.onFocus.foreach(_()),
            onChange = content => setContentDraft(content),
            onBlur = () => {
              setImeActive(false)
              flushDraft()
              props.onBlur.foreach(_())
            },
            onCompositionStart = () => setImeActive(true),
            onCompositionEnd = () => {
              setImeActive(false)
              flushDraft()
            },
            onKeyDown = e =>
              if (localForm.hasValidContents && submitShortcut(e)) {
                flushDraft()
                props.onCtrlEnter.map(_())
              }
          )
        )
      }
    }

    def previewButtonView(form: Model)(using
        context: Context,
        dispatch: Msg => Unit
    ): marubinotto.vdom.VNode = {
      import marubinotto.vdom.html as v
      v.button(
        v.className := "preview contrast outline",
        v.disabled := !form.validate.validated,
        v.onClick := (_ => dispatch(Msg.TogglePreview))
      )(if (form.inPreview) context.i18n.text.Edit else context.i18n.text.Preview)
    }

    def buttonPreview(
        form: Model
    )(using context: Context, dispatch: Msg => Unit): ReactNode =
      button(
        className := "preview contrast outline",
        disabled := !form.validate.validated,
        onClick := (_ => dispatch(Msg.TogglePreview))
      )(
        if (form.inPreview)
          context.i18n.text.Edit
        else
          context.i18n.text.Preview
      )

    private[subparts] def actionView(
        form: Model, ready: Boolean, busy: Boolean,
        css: String, label: String, submit: () => Unit
    )(using context: Context, dispatch: Msg => Unit): marubinotto.vdom.VNode = {
      val shortcut = "(Ctrl + Enter)"
      import marubinotto.vdom.html as v
      v.group()(
        previewButtonView(form),
        v.button(
          v.className := css, v.`type` := "button",
          v.disabled := !ready, v.ariaBusy := busy.toString,
          v.onClick := (_ => if (ready) submit())
        )(label, v.span(v.className := "shortcut-help")(shortcut))
      )
    }

    private[subparts] def actions(
        form: Model, ready: Boolean, busy: Boolean,
        css: String, label: String, submit: () => Unit, inline: Boolean = false
    )(using context: Context, dispatch: Msg => Unit): ReactNode = {
      val shortcut = "(Ctrl + Enter)"
      if (PanelBuild.editor) {
        VDomHost(if (inline) "inline-editor-actions" else "buttons",
          actionView(form, ready, busy, css, label, submit))
      } else {
        val controls = Fragment(
          buttonPreview(form),
          button(
            className := css, `type` := "button",
            disabled := !ready, aria - "busy" := busy.toString,
            onClick := (_ => submit())
          )(label, span(className := "shortcut-help")(shortcut))
        )
        if (inline) controls else div(className := "buttons")(controls)
      }
    }

    private case class Media(blob: dom.Blob, delete: Boolean, encoding: Boolean, send: Msg => Unit)

    private lazy val media = FunctionalComponent[Media] { p =>
      import marubinotto.vdom.html as v
      val (url, setUrl) = useState(Option.empty[String])
      useLayoutEffect(() => {
        val preview = dom.URL.createObjectURL(p.blob)
        setUrl(Some(preview))
        () => dom.URL.revokeObjectURL(preview)
      }, Seq(p.blob))
      PanelNodes.sectionHost(("media-preview fill", v.div(v.className := "media-content")(
        url.map(src => v.img(v.src := src)()),
        Option.when(p.delete)(
          PanelNodes.tool("delete", "close", "Delete", p.encoding)(
            p.send(Msg.DeleteMediaContent)
          )
        )
      )))
    }

    def sectionMediaPreview(
        form: Model,
        enableDelete: Boolean = true
    )(using dispatch: Msg => Unit): Option[ReactNode] =
      form.mediaBlob.map { blob =>
        if (PanelBuild.editor) media(Media(blob, enableDelete, form.encodingMedia, dispatch))
        else reactMedia(blob, enableDelete, form.encodingMedia)
      }

    private def reactMedia(blob: dom.Blob, enableDelete: Boolean, encoding: Boolean)(
        using dispatch: Msg => Unit
    ): ReactNode = {
      val url = dom.URL.createObjectURL(blob)
      section(className := "media-preview fill")(
        div(className := "media-content")(
          img(
            src := url,
            onLoad := (_ => dom.URL.revokeObjectURL(url))
          ),
          Option.when(enableDelete) {
            toolButton(
              symbol = "close",
              tip = Some("Delete"),
              classes = "delete",
              disabled = encoding,
              onClick = _ => dispatch(Msg.DeleteMediaContent)
            )
          }
        )
      )
    }
    def sectionValidationError(form: Model): ReactNode =
      validationError(form.validate)

    private[subparts] def validationError(result: Validation.Result): ReactNode =
      if (PanelBuild.editor)
        result.firstError.map(e => PanelNodes.sectionHost((
          "validation-error", marubinotto.vdom.VNode.Text(e.defaultMessage)
        )))
      else Validation.sectionValidationError(result)

    def ulAttributes(
        form: Model
    )(using
        context: Context,
        dispatch: CotoForm.Msg => Unit
    ): Option[ReactNode] =
      if (PanelBuild.editor) attributeView(form).map(attributeHost(_))
      else Seq(
        liAttributeDateTimeRange(form),
        liAttributeGeolocation(form)
      ).flatten match {
        case Seq()      => None
        case attributes =>
          Some(ul(className := "attributes")(attributes*))
      }

    private lazy val attributeHost = FunctionalComponent[marubinotto.vdom.VNode] { view =>
      ul(className := "attributes", ref := VDomHost.useHost[dom.HTMLElement](view))()
    }

    private[subparts] def attributeView(form: Model)(using
        context: Context, dispatch: Msg => Unit
    ): Option[marubinotto.vdom.VNode] = {
      import marubinotto.vdom.{VNode, html as v}
      val text = context.i18n.text
      val mapOpen = context.uiState.exists(_.geomapOpened)
      val focused = context.geomap.focusedLocation
      def action(css: String, icon: String, tip: String, msg: Msg) =
        PanelNodes.tool(css, icon, tip, placement = "left")(dispatch(msg))
      def row(css: String, icon: String, label: String, content: Option[VNode],
          remove: Option[Msg])(buttons: v.Child*) =
        v.li(v.className := s"attribute $css")(
          v.div(v.className := "attribute-name")(PanelNodes.icon(icon), label),
          v.div(v.className := "attribute-value")(content),
          v.div(v.className := "from-buttons")(buttons*),
          remove.map(msg => v.div(v.className := "attribute-delete")(
            action("delete", "close", text.Delete, msg)
          ))
        )
      def coordinate(name: String, value: Double) =
        v.div(v.className := name)(
          v.span(v.className := "label")(s"$name:"),
          v.span(v.className := s"value $name")(value.toString)
        )
      val date = Option.when(form.dateTimeRange.isDefined || form.mediaDateTime.isDefined) {
        row("time-range", "calendar_month", text.EditorCoto_date,
          form.dateTimeRange.map(r => VNode.Text(context.time.formatDateTime(r.start))),
          form.dateTimeRange.map(_ => Msg.DeleteDateTimeRange))(
          Option.when(form.isMediaDateTimeNotUsed)(
            action("from-image", "image", "From Image", Msg.UseMediaDateTime)
          )
        )
      }
      val location = Option.when(mapOpen || focused.isDefined ||
          form.geolocation.isDefined || form.mediaLocation.isDefined) {
        val content = form.geolocation.map(g => v.group()(
          coordinate("longitude", g.longitude), coordinate("latitude", g.latitude)
        )).orElse(Option.when(mapOpen && focused.isEmpty)(
          v.span(v.className := "help")(text.EditorCoto_help_selectLocation)
        ))
        row("geolocation", "location_on", text.EditorCoto_location, content,
          form.geolocation.map(_ => Msg.DeleteGeolocation))(
          Option.when(form.isGeomapLocationNotUsed(context.geomap))(
            action("from-map", "public", "From Map", Msg.UseGeomapLocation)
          ),
          Option.when(form.isMediaLocationNotUsed)(
            action("from-image", "image", "From Image", Msg.UseMediaLocation)
          )
        )
      }
      Option.when(date.isDefined || location.isDefined)(v.group()(date, location))
    }

    private def liAttributeDateTimeRange(form: Model)(using
        context: Context,
        dispatch: CotoForm.Msg => Unit
    ): Option[ReactNode] =
      Option.when(
        form.dateTimeRange.isDefined || form.mediaDateTime.isDefined
      ) {
        li(className := "attribute time-range")(
          div(className := "attribute-name")(
            materialSymbol("calendar_month"),
            context.i18n.text.EditorCoto_date
          ),
          div(className := "attribute-value")(
            form.dateTimeRange.map(range =>
              context.time.formatDateTime(range.start)
            )
          ),
          div(className := "from-buttons")(
            Option.when(form.isMediaDateTimeNotUsed) {
              toolButton(
                classes = "from-image",
                symbol = "image",
                tip = Some("From Image"),
                tipPlacement = "left",
                onClick = _ => dispatch(CotoForm.Msg.UseMediaDateTime)
              )
            }
          ),
          Option.when(form.dateTimeRange.isDefined) {
            divAttributeDelete(_ => dispatch(CotoForm.Msg.DeleteDateTimeRange))
          }
        )
      }

    private def liAttributeGeolocation(
        form: Model
    )(using
        context: Context,
        dispatch: CotoForm.Msg => Unit
    ): Option[ReactNode] = {
      val geomapOpened = context.uiState.map(_.geomapOpened).getOrElse(false)
      Option.when(
        geomapOpened ||
          form.geolocation.isDefined ||
          form.mediaLocation.isDefined ||
          context.geomap.focusedLocation.isDefined
      ) {
        li(className := "attribute geolocation")(
          div(className := "attribute-name")(
            materialSymbol("location_on"),
            context.i18n.text.EditorCoto_location
          ),
          div(className := "attribute-value")(
            form.geolocation
              .map(location =>
                Fragment(
                  div(className := "longitude")(
                    span(className := "label")("longitude:"),
                    span(className := "value longitude")(location.longitude)
                  ),
                  div(className := "latitude")(
                    span(className := "label")("latitude:"),
                    span(className := "value latitude")(location.latitude)
                  )
                ): ReactNode
              )
              .getOrElse(
                Option.when(
                  geomapOpened && context.geomap.focusedLocation.isEmpty
                ) {
                  span(className := "help")(
                    context.i18n.text.EditorCoto_help_selectLocation
                  )
                }
              )
          ),
          div(className := "from-buttons")(
            Option.when(form.isGeomapLocationNotUsed(context.geomap)) {
              toolButton(
                classes = "from-map",
                symbol = "public",
                tip = Some("From Map"),
                tipPlacement = "left",
                onClick = _ => dispatch(CotoForm.Msg.UseGeomapLocation)
              )
            },
            Option.when(form.isMediaLocationNotUsed) {
              toolButton(
                classes = "from-image",
                symbol = "image",
                tip = Some("From Image"),
                tipPlacement = "left",
                onClick = _ => dispatch(CotoForm.Msg.UseMediaLocation)
              )
            }
          ),
          Option.when(form.geolocation.isDefined) {
            divAttributeDelete(_ => dispatch(CotoForm.Msg.DeleteGeolocation))
          }
        )
      }
    }

    private def divAttributeDelete(
        onClick: SyntheticMouseEvent[?] => Unit
    )(using context: Context): ReactNode =
      div(className := "attribute-delete")(
        toolButton(
          symbol = "close",
          tip = Some(context.i18n.text.Delete),
          tipPlacement = "left",
          classes = "delete",
          onClick = onClick
        )
      )
  }

  /////////////////////////////////////////////////////////////////////////////
  // CotonomaForm
  /////////////////////////////////////////////////////////////////////////////

  object CotonomaForm {
    private val DraftSyncDelayMs = 300

    case class Model(
        originalName: Option[String] = None,
        nameInput: String = "",
        imeActive: Boolean = false,
        validation: Validation.Result = Validation.Result.notYetValidated,
        error: Option[String] = None,
        visit: Long = freshId(),
        validationRevision: Long = 0
    ) extends Form {
      def hasContents: Boolean = !nameInput.isBlank

      def name: String = nameInput.trim

      def isNew: Boolean = originalName.isEmpty

      def edited: Boolean = originalName match {
        case Some(original) => name != original
        case None           => !name.isEmpty()
      }

      def validate(nodeId: Id[Node]): (Model, Cmd[Msg]) = {
        val next = validationRevision + 1
        val (validation, cmd) =
          if (edited)
            Cotonoma.validateName(name) match {
              case Seq() =>
                (
                  // Now that the local validation has passed,
                  // wait for backend validation to be done.
                  Validation.Result.notYetValidated,
                  CotonomaBackend.fetchByName(name, nodeId).toCmd
                    .map(Msg.CotonomaByName(visit, next, name, _))
                )
              case errors =>
                (Validation.Result(errors), Cmd.none)
            }
          else
            (
              Validation.Result.notYetValidated,
              Cmd.none
            )

        (
          copy(
            validation = validation,
            validationRevision = next,
            error = None
          ),
          cmd
        )
      }

      def hasValidContents: Boolean =
        hasContents && (Some(name) == originalName || validation.validated)

      // CotonomaForm doesn't support media input
      val mediaDateTime: Option[DateTimeRange] = None
      val mediaLocation: Option[Geolocation] = None
    }

    object Model {
      def forUpdate(originalName: String): Model = Model(
        originalName = Some(originalName),
        nameInput = originalName
      )

      def withDefault(
          defaultName: String,
          nodeId: Id[Node]
      ): (Model, Cmd[Msg]) =
        Model(originalName = None, nameInput = defaultName)
          .validate(nodeId)
    }

    sealed trait Msg

    object Msg {
      case class CotonomaNameInput(name: String) extends Msg
      case object ImeCompositionStart extends Msg
      case object ImeCompositionEnd extends Msg
      case class CotonomaByName(
          visit: Long,
          revision: Long,
          name: String,
          result: Either[ErrorJson, Cotonoma]
      ) extends Msg
    }

    def update(msg: Msg, model: Model)(using
        context: Context
    ): (Model, Cmd[Msg]) =
      (msg, context.repo.currentCotonoma) match {
        case (Msg.CotonomaNameInput(name), Some(cotonoma)) =>
          val next = model.copy(nameInput = name)
          if (PanelBuild.editor && model.imeActive)
            (
              next.copy(validation = Validation.Result.notYetValidated),
              Cmd.none
            )
          else next.validate(cotonoma.nodeId)

        case (Msg.ImeCompositionStart, _) =>
          (model.copy(imeActive = true), Cmd.none)

        case (Msg.ImeCompositionEnd, currentCotonoma) =>
          model.copy(imeActive = false).pipe(model =>
            currentCotonoma match {
              case Some(cotonoma) => model.validate(cotonoma.nodeId)
              case None           => (model, Cmd.none)
            }
          )

        case (Msg.CotonomaByName(visit, revision, name, _), _)
            if visit != model.visit || revision != model.validationRevision || name != model.name =>
          (model, Cmd.none)

        case (Msg.CotonomaByName(_, _, name, Right(cotonoma)), _) =>
          if (cotonoma.name == model.name)
            (
              model.modify(_.validation).setTo(
                Validation.Error(
                  "cotonoma-already-exists",
                  context.i18n.text.EditorCoto_cotonomaAlreadyExists(
                    cotonoma.name
                  ),
                  Map("name" -> cotonoma.name, "id" -> cotonoma.id.uuid)
                ).toResult
              ),
              Cmd.none
            )
          else
            (model, Cmd.none)

        case (Msg.CotonomaByName(_, _, name, Left(error)), _) =>
          if (name == model.name && error.code == "not-found")
            (model.copy(validation = Validation.Result.validated), Cmd.none)
          else
            (
              model.copy(error =
                Some(s"Validation system error: ${error.default_message}")
              ),
              Cmd.none
            )

        case _ => (model, Cmd.none)
      }

    def inputName(
        model: Model,
        onFocus: Option[() => Unit] = None,
        onBlur: Option[() => Unit] = None,
        onCtrlEnter: Option[() => Unit] = None
    )(using context: Context, dispatch: Msg => Unit): ReactNode =
      LocalDraftNameInput(
        model = model,
        placeholder =
          if (model.isNew)
            context.i18n.text.EditorCoto_placeholder_newCotonomaName
          else
            context.i18n.text.EditorCoto_placeholder_cotonomaName,
        onFocus = onFocus,
        onBlur = onBlur,
        onCtrlEnter = onCtrlEnter,
        onDraftCommitted = dispatch
      )

    object LocalDraftNameInput {
      case class Props(
          model: Model,
          placeholder: String,
          onFocus: Option[() => Unit],
          onBlur: Option[() => Unit],
          onCtrlEnter: Option[() => Unit],
          onDraftCommitted: Msg => Unit
      )

      def apply(
          model: Model,
          placeholder: String,
          onFocus: Option[() => Unit],
          onBlur: Option[() => Unit],
          onCtrlEnter: Option[() => Unit],
          onDraftCommitted: Msg => Unit
      ) =
        view(
          Props(
            model,
            placeholder,
            onFocus,
            onBlur,
            onCtrlEnter,
            onDraftCommitted
          )
        )

      private def view(p: Props): ReactNode =
        if (PanelBuild.editor) DraftEditor(p) else component(p)

      val component = FunctionalComponent[Props] { props =>
        val (nameDraft, setNameDraft, nameField) =
          useField(props.model.visit, props.model.nameInput)
        val (imeActive, setImeActive, submitShortcut) = useDraftIme()

        val syncTimerRef = useRef(Option.empty[Int])

        val localModel = props.model.copy(nameInput = nameDraft)

        def clearScheduledSync(): Unit = {
          syncTimerRef.current.foreach(dom.window.clearTimeout)
          syncTimerRef.current = None
        }

        def syncDraftToModel(): Unit = {
          nameField.current.flush(s => props.onDraftCommitted(Msg.CotonomaNameInput(s)))
        }

        def flushDraft(): Unit = {
          clearScheduledSync()
          syncDraftToModel()
        }

        useLayoutEffect(
          () => {
            clearScheduledSync()
            if (!imeActive) {
              syncTimerRef.current = Some(
                dom.window.setTimeout(
                  () => {
                    syncTimerRef.current = None
                    syncDraftToModel()
                  },
                  DraftSyncDelayMs.toDouble
                )
              )
            }
          },
          Seq(nameDraft, imeActive)
        )

        useLayoutEffect(
          () => () => clearScheduledSync(),
          Seq.empty
        )

        input(
          className := "cotonoma-name",
          `type` := "text",
          placeholder := props.placeholder,
          value := nameDraft,
          Validation.ariaInvalid(props.model.validation),
          marubinotto.react.html.onFocus := props.onFocus,
          marubinotto.react.html.onBlur := (_ => {
            setImeActive(false)
            flushDraft()
            props.onBlur.map(_())
          }),
          onChange := (e => setNameDraft(e.currentTarget.value)),
          onCompositionStart := (_ => {
            setImeActive(true)
            props.onDraftCommitted(Msg.ImeCompositionStart)
          }),
          onCompositionEnd := (_ => {
            setImeActive(false)
            flushDraft()
            props.onDraftCommitted(Msg.ImeCompositionEnd)
          }),
          onKeyDown := (e =>
            if (localModel.hasValidContents && submitShortcut(e)) {
              flushDraft()
              props.onCtrlEnter.map(_())
            }
          )
        )
      }
    }
  }
}
