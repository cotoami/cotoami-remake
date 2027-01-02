package cotoami.subparts

import org.scalajs.dom
import marubinotto.components.MarkdownEditor
import marubinotto.react.{FunctionalComponent, ReactNode}
import marubinotto.react.Hooks.*
import marubinotto.react.html.*
import marubinotto.vdom.{html as v, Root}
import EditorCoto.{CotoForm, CotonomaForm}

/** The host owns one visit. All edits, including a final IME input and a
  * shortcut in the same turn, read the same draft before parent publication.
  */
private[subparts] object DraftEditor {
  type Text = CotoForm.LocalDraftTextInputs.Props
  type Name = CotonomaForm.LocalDraftNameInput.Props
  type Props = Text | Name

  private def visit(p: Props): Long = p match {
    case t: Text => t.form.visit
    case n: Name => n.model.visit
  }

  def apply(p: Props): ReactNode = host(p)

  private val controller = new marubinotto.vdom.Controller.Kind[Props, Unit]((host, _, _) =>
    new marubinotto.vdom.Controller.Instance[Props] {
      private var current = Option.empty[(Long, Session)]
      def mount(p: Props): Unit = update(p)
      def update(p: Props): Unit = current match {
        case Some((id, session)) if id == visit(p) => session.receive(p)
        case _ =>
          val focus = current.flatMap(_._2.focused)
          dispose()
          val session = new Session(host.asInstanceOf[dom.html.Div], p)
          current = Some(visit(p) -> session)
          session.receive(p)
          focus.foreach(session.focus)
      }
      def dispose(): Unit = {
        current.foreach(_._2.dispose())
        current = None
      }
    }
  )

  def view(p: Props): marubinotto.vdom.VNode =
    v.div(v.className := "draft-host", controller.bind(p)(_ => ()))()

  private lazy val host = FunctionalComponent[Props] { p =>
    val element = useDomRef[dom.html.Div]()
    val current = useRef(Option.empty[Session])
    val restoreFocus = useRef(Option.empty[String])
    useLayoutEffect(
      () => {
        val session = new Session(element.value.get, p)
        current.current = Some(session)
        () => {
          restoreFocus.current = session.focused
          current.current = None
          session.dispose()
        }
      },
      Seq(visit(p).toString)
    )
    useLayoutEffect(() =>
      current.current.foreach { session =>
        session.receive(p)
        restoreFocus.current.foreach(session.focus)
        restoreFocus.current = None
      }
    )
    div(ref := element, className := "draft-host")()
  }

  /** Acknowledging an earlier publication must not rewind a later edit. */
  final class Field(initial: String) {
    var draft = initial
    private var observed = initial
    private var published = initial
    def receive(value: String): Unit =
      if (value != observed) {
        // A restore can arrive while the first edit is still debouncing.
        // Preserve that edit, but compare a later undo against the restore.
        if (observed == published) {
          if (draft == published) draft = value
          published = value
        }
        observed = value
      }
    def flush(send: String => Unit): Unit =
      if (draft != published) {
        published = draft
        send(draft)
      }
  }

  private final class Session(el: dom.html.Div, private var props: Props) {
    private val root = Root(el)
    private val first = new Field(props match {
      case t: Text => t.form.summaryInput
      case n: Name => n.model.nameInput
    })
    private val body = new Field(props match {
      case t: Text => t.form.contentInput
      case _       => ""
    })
    private var composing = false
    private var disposed = false
    private var timer = Option.empty[Int]
    private var confirm = Option.empty[Int]
    private var surface = Option.empty[dom.Element]
    private val observer = new dom.ResizeObserver((_, _) => measure())

    def receive(next: Props): Unit = {
      props = next
      next match {
        case t: Text =>
          first.receive(t.form.summaryInput)
          body.receive(t.form.contentInput)
        case n: Name => first.receive(n.model.nameInput)
      }
      render()
    }

    private def cancel(): Unit = {
      timer.foreach(dom.window.clearTimeout)
      timer = None
    }

    private def flush(): Unit = {
      cancel()
      if (!disposed && !composing) props match {
        case t: Text =>
          if (!t.form.isCotonoma)
            first.flush(s => t.onDraftCommitted(CotoForm.Msg.SummaryInput(s)))
          body.flush(s => t.onDraftCommitted(CotoForm.Msg.ContentInput(s)))
        case n: Name =>
          first.flush(s =>
            n.onDraftCommitted(CotonomaForm.Msg.CotonomaNameInput(s))
          )
      }
    }

    private def change(field: Field, value: String): Unit = {
      field.draft = value
      render()
      cancel()
      if (!composing) timer = Some(dom.window.setTimeout(() => flush(), 300))
    }

    private def shortcut(e: dom.KeyboardEvent): Unit =
      if (
        !composing && !MarkdownEditor.nativeComposing(e) && !e.repeat &&
        e.key == "Enter" && (e.ctrlKey || e.metaKey)
      ) {
        flush()
        props match {
          case t: Text
              if t.form.copy(
                summaryInput = first.draft,
                contentInput = body.draft
              ).hasValidContents =>
            t.onCtrlEnter.foreach(_())
          case n: Name
              if n.model.copy(nameInput = first.draft).hasValidContents =>
            n.onCtrlEnter.foreach(_())
          case _ => ()
        }
      }

    private def events(
        field: Field,
        focus: Option[() => Unit],
        blur: Option[() => Unit]
    ) = {
      def read(e: dom.Event): String =
        if (field eq body)
          e.currentTarget.asInstanceOf[dom.HTMLTextAreaElement].value
        else e.currentTarget.asInstanceOf[dom.HTMLInputElement].value
      def finish(e: dom.Event): Unit = {
        val active = composing
        composing = false
        if (read(e) != field.draft) change(field, read(e))
        flush()
        props match {
          case n: Name if active =>
            n.onDraftCommitted(CotonomaForm.Msg.ImeCompositionEnd)
          case _ => ()
        }
      }
      Seq(
        v.onFocus := (_ => focus.foreach(_())),
        v.onInput := (e => change(field, read(e))),
        v.onCompositionStart := (_ => {
          composing = true
          cancel()
          props match {
            case n: Name =>
              n.onDraftCommitted(CotonomaForm.Msg.ImeCompositionStart)
            case _ => ()
          }
        }),
        v.onCompositionEnd := (e => {
          confirm.foreach(dom.window.clearTimeout)
          confirm = Some(dom.window.setTimeout(() => confirm = None, 0))
          finish(e)
        }),
        v.onBlur := (e => { finish(e); blur.foreach(_()) })
      )
    }

    private def render(): Unit = {
      root.render(props match {
        case t: Text =>
          v.group()(
            Option.when(!t.form.isCotonoma) {
              v.input(
                (events(first, t.onFocus, t.onBlur) ++ Seq(
                  v.className := "summary",
                  v.`type` := "text",
                  v.placeholder := t.summaryPlaceholder,
                  v.value := first.draft,
                  v.onKeyDown := shortcut
                ))*
              )
            },
            MarkdownEditor.nativeView(
              body.draft,
              t.showLineNumbers,
              events(body, t.onFocus, t.onBlur),
              () => composing || confirm.nonEmpty,
              s => change(body, s),
              shortcut
            )
          )
        case n: Name =>
          val result = n.model.validation
          v.input(
            (events(first, n.onFocus, n.onBlur) ++ Seq(
              v.className := "cotonoma-name",
              v.`type` := "text",
              v.placeholder := n.placeholder,
              v.value := first.draft,
              v.ariaInvalid := (if (result.notYetValidated) ""
                                else (!result.validated).toString),
              v.onKeyDown := shortcut
            ))*
          )
      })
      if (surface.isEmpty) {
        surface = Option(el.querySelector(".editor-surface"))
        surface.foreach(s => observer.observe(s))
      }
      measure()
    }

    private def measure(): Unit = if (!disposed) surface.foreach { s =>
      val numbers = el.querySelectorAll(".line-number")
      if (numbers.length > 0) {
        val lines = s.querySelectorAll(".measure-line")
        val heights = (0 until lines.length).map(i =>
          lines(i).asInstanceOf[dom.HTMLElement].getBoundingClientRect().height
        )
        heights.indices.foreach(i =>
          numbers(i).asInstanceOf[dom.HTMLElement].style.height =
            heights(i).toString + "px"
        )
      }
      MarkdownEditor.syncNative(
        s.querySelector("textarea").asInstanceOf[dom.HTMLTextAreaElement]
      )
    }

    // Clearing after Ctrl/Cmd+Enter starts a new visit at the same location.
    def focused: Option[String] =
      Seq("textarea", "input.summary", "input.cotonoma-name").find(selector =>
        el.querySelector(selector) == dom.document.activeElement
      )

    def focus(selector: String): Unit =
      Option(el.querySelector(selector)).foreach(
        _.asInstanceOf[dom.HTMLElement].focus()
      )

    def dispose(): Unit = {
      disposed = true
      cancel()
      confirm.foreach(dom.window.clearTimeout)
      observer.disconnect()
      root.unmount()
    }
  }
}
