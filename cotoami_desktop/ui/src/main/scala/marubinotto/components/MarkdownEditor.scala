package marubinotto.components

import scala.scalajs.js
import org.scalajs.dom

import marubinotto.optionalClasses
import marubinotto.react._
import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.Hooks._
import marubinotto.react.SyntheticKeyboardEvent
import marubinotto.react.html._

object MarkdownEditor {
  private final val IndentUnit = "    "

  case class Props(
      value: String,
      showLineNumbers: Boolean = true,
      onChange: String => Unit = _ => (),
      onFocus: () => Unit = () => (),
      onBlur: () => Unit = () => (),
      onCompositionStart: () => Unit = () => (),
      onCompositionEnd: () => Unit = () => (),
      onKeyDown: SyntheticKeyboardEvent[dom.HTMLTextAreaElement] => Unit =
        _ => ()
  )

  private case class Token(text: String, className: Option[String] = None)
  private case class HighlightState(
      codeBlockState: Option[CodeBlockState] = None,
      listContentIndent: Option[Int] = None
  )
  private sealed trait CodeBlockState
  private case class FencedCodeBlock(
      markerChar: Char,
      markerLength: Int
  ) extends CodeBlockState
  private case object IndentedCodeBlock extends CodeBlockState
  private case class SelectionEdit(
      value: String,
      selectionStart: Int,
      selectionEnd: Int
  )
  private case class LineContext(
      lineStart: Int,
      lineEnd: Int,
      line: String
  )
  private case class ListItem(
      indent: String,
      marker: String,
      padding: String,
      body: String,
      nextMarker: String
  ) {
    def prefix: String = indent + marker + padding
    def nextPrefix: String = indent + nextMarker + padding
    def isBlank: Boolean = body.isBlank
  }

  def apply(
      value: String,
      showLineNumbers: Boolean = true,
      onChange: String => Unit = _ => (),
      onFocus: () => Unit = () => (),
      onBlur: () => Unit = () => (),
      onCompositionStart: () => Unit = () => (),
      onCompositionEnd: () => Unit = () => (),
      onKeyDown: SyntheticKeyboardEvent[dom.HTMLTextAreaElement] => Unit =
        _ => ()
  ): ReactNode =
    component(
      Props(
        value = value,
        showLineNumbers = showLineNumbers,
        onChange = onChange,
        onFocus = onFocus,
        onBlur = onBlur,
        onCompositionStart = onCompositionStart,
        onCompositionEnd = onCompositionEnd,
        onKeyDown = onKeyDown
      )
    )

  lazy val component = FunctionalComponent[Props] { props =>
    val textareaRef = useDomRef[dom.HTMLTextAreaElement]()
    val highlightRef = useDomRef[dom.HTMLPreElement]()
    val lineNumbersRef = useDomRef[dom.HTMLDivElement]()
    val editorSurfaceRef = useDomRef[dom.HTMLDivElement]()
    val measureRef = useDomRef[dom.HTMLDivElement]()
    val pendingSelectionRef = useRef(Option.empty[(Int, Int)])
    val imeComposingRef = useRef(false)
    val compositionEndTimerRef = useRef(Option.empty[Int])
    val (lineHeights, setLineHeights) = useState(Seq.empty[Double])
    val (measureVersion, setMeasureVersion) = useState(0)

    def syncScroll(): Unit = {
      val textarea = textareaRef.value.orNull
      val highlight = highlightRef.value.orNull
      val lineNumbers = lineNumbersRef.value.orNull

      def scaledScrollTop(
          source: dom.HTMLElement,
          target: dom.HTMLElement
      ): Double = {
        val sourceMaxScrollTop = source.scrollHeight - source.clientHeight
        val targetMaxScrollTop = target.scrollHeight - target.clientHeight

        if (sourceMaxScrollTop <= 0 || targetMaxScrollTop <= 0) 0.0
        else {
          // The textarea is the only real scrolling surface. Sync the mirrored
          // layers by scroll ratio instead of raw scrollTop so they stay aligned
          // even when their total scrollable heights differ slightly.
          val scaled = source.scrollTop / sourceMaxScrollTop * targetMaxScrollTop
          math.max(0.0, math.min(targetMaxScrollTop, scaled))
        }
      }

      if (textarea == null) return

      if (highlight != null) {
        highlight.scrollTop = scaledScrollTop(textarea, highlight)
        highlight.scrollLeft = textarea.scrollLeft
      }
      if (lineNumbers != null)
        lineNumbers.scrollTop = scaledScrollTop(textarea, lineNumbers)
    }

    def clearCompositionEndTimer(): Unit = {
      compositionEndTimerRef.current.foreach(dom.window.clearTimeout)
      compositionEndTimerRef.current = None
    }

    useEffect(
      () => {
        syncScroll()
      },
      Seq(props.value, lineHeights)
    )
    useEffect(
      () => {
        pendingSelectionRef.current.foreach { (start, end) =>
          val textarea = textareaRef.value.orNull
          if (textarea != null) {
            textarea.setSelectionRange(start, end)
            pendingSelectionRef.current = None
          }
        }
      },
      Seq(props.value)
    )

    val lines = props.value.split("\n", -1).toSeq
    val lineCount = lines.length
    val renderedLines = tokenizeLines(lines)

    useEffect(
      () => {
        val measureRoot = measureRef.value.orNull
        if (measureRoot != null) {
          val measured =
            (0 until measureRoot.children.length).map { i =>
              // Preserve subpixel heights for wrapped lines. Integer rounding here
              // accumulates across many lines and makes the caret/line-number
              // overlay drift near the bottom of the editor.
              measureRoot.children(i).asInstanceOf[dom.HTMLElement].getBoundingClientRect().height
            }
          if (measured != lineHeights)
            setLineHeights(measured)
        }
      },
      Seq(props.value, measureVersion, lineCount)
    )
    useEffect(
      () => {
        val editorSurface = editorSurfaceRef.value.orNull
        if (editorSurface == null) () => ()
        else {
          val observer = new dom.ResizeObserver((_, _) =>
            setMeasureVersion.update(current => current + 1)
          )
          observer.observe(editorSurface)
          () => observer.disconnect()
        }
      },
      Seq.empty
    )
    useEffect(
      () => () => clearCompositionEndTimer(),
      Seq.empty
    )

    def applyEdit(edit: SelectionEdit): Unit = {
      pendingSelectionRef.current = Some((edit.selectionStart, edit.selectionEnd))
      props.onChange(edit.value)
    }

    def isImeConfirmingEnter(
        e: SyntheticKeyboardEvent[dom.HTMLTextAreaElement]
    ): Boolean = {
      val nativeEvent = e.nativeEvent.asInstanceOf[js.Dynamic]
      val isComposing =
        nativeEvent
          .selectDynamic("isComposing")
          .asInstanceOf[js.UndefOr[Boolean]]
          .getOrElse(false)
      val keyCode =
        nativeEvent
          .selectDynamic("keyCode")
          .asInstanceOf[js.UndefOr[Int]]
          .getOrElse(0)

      imeComposingRef.current || isComposing || keyCode == 229
    }

    def handleCompositionStart(): Unit = {
      clearCompositionEndTimer()
      imeComposingRef.current = true
      props.onCompositionStart()
    }

    def handleCompositionEnd(): Unit = {
      clearCompositionEndTimer()
      // Keep the composing flag for the current event loop so IME-confirm Enter
      // does not trigger list auto-continuation on browsers that end composition first.
      compositionEndTimerRef.current = Some(
        dom.window.setTimeout(
          () => {
            imeComposingRef.current = false
            compositionEndTimerRef.current = None
          },
          0.0
        )
      )
      props.onCompositionEnd()
    }

    def handleEditorKeyDown(
        e: SyntheticKeyboardEvent[dom.HTMLTextAreaElement]
    ): Unit = {
      val textarea = textareaRef.value.orNull
      if (textarea == null) {
        props.onKeyDown(e)
        return
      }

      val selectionStart = textarea.selectionStart
      val selectionEnd = textarea.selectionEnd

      val handled =
        if (
          e.key == "Enter" &&
          !e.ctrlKey &&
          !e.metaKey &&
          !e.altKey &&
          !isImeConfirmingEnter(e)
        )
          editOnEnter(props.value, selectionStart, selectionEnd)
        else if (e.key == "Tab")
          editOnTab(props.value, selectionStart, selectionEnd, e.shiftKey)
        else None

      handled match {
        case Some(edit) =>
          e.preventDefault()
          applyEdit(edit)
        case None =>
          props.onKeyDown(e)
      }
    }

    div(
      className := optionalClasses(
        Seq(
          ("markdown-editor", true),
          ("with-line-numbers", props.showLineNumbers)
        )
      )
    )(
      Option.when(props.showLineNumbers) {
        div(className := "line-numbers", ref := lineNumbersRef)(
          lines.zipWithIndex.map { case (_, index) =>
            div(
              key := s"line-number-$index",
              className := "line-number",
              style := js.Dynamic.literal(
                height = lineHeights.lift(index).getOrElse(24.0).toString + "px"
              )
            )(index + 1)
          }*
        )
      },
      div(className := "editor-surface", ref := editorSurfaceRef)(
        pre(className := "highlight-layer", ref := highlightRef)(
          renderedLines.zipWithIndex.map { case (lineTokens, lineIndex) =>
            val rendered = renderLine(lineTokens, lineIndex)
            Fragment(
              (if (lineIndex == lineCount - 1) rendered
               else rendered :+ br(key := s"line-break-$lineIndex"))*
            )
          }*
        ),
        div(className := "measure-layer", ref := measureRef)(
          renderedLines.zipWithIndex.map { case (lineTokens, lineIndex) =>
            div(
              key := s"measure-line-$lineIndex",
              className := "measure-line"
            )(
              renderMeasureLine(lineTokens, lineIndex)
            )
          }*
        ),
        textarea(
          ref := textareaRef,
          value := props.value,
          spellCheck := false,
          onFocus := (_ => props.onFocus()),
          onBlur := (_ => {
            clearCompositionEndTimer()
            imeComposingRef.current = false
            props.onBlur()
          }),
          onChange := (e => props.onChange(e.currentTarget.value)),
          onCompositionStart := (_ => handleCompositionStart()),
          onCompositionEnd := (_ => handleCompositionEnd()),
          onKeyDown := (e => handleEditorKeyDown(e)),
          onScroll := (_ => syncScroll())
        )
      )
    )
  }

  /** Native surface shares the tokenizer and editing rules with the React view.
    */
  def nativeView(
      text: String,
      numbers: Boolean,
      events: Seq[marubinotto.vdom.html.Mod],
      confirming: () => Boolean,
      change: String => Unit,
      shortcut: dom.KeyboardEvent => Unit
  ): marubinotto.vdom.VNode = {
    import marubinotto.vdom.html as v
    val lines = tokenizeLines(text.split("\n", -1).toSeq)
    val tokens = lines.map { line =>
      if (line.forall(_.text.isEmpty)) Seq(v.span()("\u00a0"))
      else
        line.map(t => v.span(v.className := t.className.getOrElse(""))(t.text))
    }
    def keyDown(e: dom.KeyboardEvent): Unit = {
      val area = e.currentTarget.asInstanceOf[dom.HTMLTextAreaElement]
      val start = area.selectionStart
      val end = area.selectionEnd
      val edit =
        if (confirming() || nativeComposing(e)) None
        else if (e.key == "Enter" && !e.ctrlKey && !e.metaKey && !e.altKey)
          editOnEnter(area.value, start, end)
        else if (e.key == "Tab") editOnTab(area.value, start, end, e.shiftKey)
        else None
      edit match {
        case Some(value) =>
          e.preventDefault()
          change(value.value)
          area.setSelectionRange(value.selectionStart, value.selectionEnd)
        case None => shortcut(e)
      }
    }
    v.div(
      v.className := (if (numbers) "markdown-editor with-line-numbers"
                      else "markdown-editor")
    )(
      Option.when(numbers) {
        v.div(v.className := "line-numbers")(
          lines.indices.map(i => v.div(v.className := "line-number")(i + 1))
        )
      },
      v.div(v.className := "editor-surface")(
        v.pre(v.className := "highlight-layer")(
          tokens.zipWithIndex.flatMap((line, i) =>
            if (i == tokens.size - 1) line else line :+ v.br()()
          )
        ),
        v.div(v.className := "measure-layer")(
          tokens.map(line => v.div(v.className := "measure-line")(line))
        ),
        v.textarea(
          (events ++ Seq(
            v.value := text,
            v.spellCheck := false,
            v.onKeyDown := keyDown,
            v.onScroll := (e =>
              syncNative(e.currentTarget.asInstanceOf[dom.HTMLTextAreaElement])
            )
          ))*
        )()
      )
    )
  }

  def nativeComposing(e: dom.KeyboardEvent): Boolean =
    e.asInstanceOf[js.Dynamic].isComposing.asInstanceOf[js.UndefOr[
      Boolean
    ]].getOrElse(false) ||
      e.keyCode == 229

  def syncNative(area: dom.HTMLTextAreaElement): Unit = {
    val editor = area.closest(".markdown-editor")
    if (editor != null) {
      val range = area.scrollHeight - area.clientHeight
      def sync(selector: String): Unit = {
        val layer = editor.querySelector(selector).asInstanceOf[dom.HTMLElement]
        if (layer != null) {
          layer.scrollTop =
            if (range <= 0) 0
            else
              area.scrollTop / range * math.max(
                0,
                layer.scrollHeight - layer.clientHeight
              )
          if (selector == ".highlight-layer") layer.scrollLeft = area.scrollLeft
        }
      }
      sync(".highlight-layer")
      sync(".line-numbers")
    }
  }

  private def renderLine(
      lineTokens: Seq[Token],
      lineIndex: Int
  ): Seq[ReactNode] =
    renderTokens(lineTokens, lineIndex, s"line-empty-$lineIndex")

  private def renderMeasureLine(
      lineTokens: Seq[Token],
      lineIndex: Int
  ): Seq[ReactNode] =
    renderTokens(lineTokens, lineIndex, s"measure-empty-$lineIndex")

  private def renderTokens(
      lineTokens: Seq[Token],
      lineIndex: Int,
      emptyKey: String
  ): Seq[ReactNode] =
    if (lineTokens.forall(_.text.isEmpty))
      // Trailing blank lines must still occupy visual height in both the
      // highlight and measure layers. Otherwise line numbers advance while the
      // visible text/caret appear to stay on the previous line.
      Seq(span(key := emptyKey)("\u00a0"))
    else
      lineTokens.zipWithIndex.map { case (token, tokenIndex) =>
        span(
          key := s"$lineIndex-$tokenIndex",
          className := token.className.getOrElse("")
        )(token.text)
      }

  private def tokenizeLines(lines: Seq[String]): Seq[Seq[Token]] = {
    val rendered = Seq.newBuilder[Seq[Token]]
    var state = HighlightState()

    lines.foreach { line =>
      val (tokens, nextState) = tokenizeLine(line, state)
      rendered += tokens
      state = nextState
    }

    rendered.result()
  }

  private def tokenizeLine(
      line: String,
      state: HighlightState
  ): (Seq[Token], HighlightState) = {
    val heading = raw"^(\s{0,3}#{1,6})(\s+)(.*)$$".r
    val blockquote = raw"^(\s{0,3}>\s?)(.*)$$".r
    val unorderedList = raw"^(\s*)([-+*])(\s+)(.*)$$".r
    val orderedList = raw"^(\s*)(\d+\.)(\s+)(.*)$$".r
    val thematicBreak = raw"^\s{0,3}(?:([-*_])\s*){3,}$$".r

    def nextState(codeBlockState: Option[CodeBlockState]): HighlightState =
      HighlightState(
        codeBlockState = codeBlockState,
        listContentIndent = nextListContentIndent(line, state.listContentIndent)
      )

    state.codeBlockState match {
      case Some(openFence) =>
        openFence match {
          case fenced: FencedCodeBlock =>
            parseFence(line) match {
              case Some((marker, rest)) if isClosingFence(marker, rest, fenced) =>
                (
                  Seq(
                    Token(marker, Some("syntax fence")),
                    Token(rest, Option.when(rest.nonEmpty)("syntax info-string"))
                  ),
                  nextState(None)
                )
              case _ =>
                (
                  Seq(Token(line, Some("code-block-text"))),
                  nextState(state.codeBlockState)
                )
            }
          case IndentedCodeBlock =>
            if (isIndentedCodeLine(line, state.listContentIndent) || line.isBlank)
              (
                Seq(Token(line, Some("code-block-text"))),
                nextState(Some(IndentedCodeBlock))
              )
            else
              tokenizeLine(line, state.copy(codeBlockState = None))
        }
      case None =>
        parseFence(line) match {
          case Some((marker, rest)) =>
            (
              Seq(
                Token(marker, Some("syntax fence")),
                Token(rest, Option.when(rest.nonEmpty)("syntax info-string"))
              ),
              nextState(Some(FencedCodeBlock(marker.last, marker.trim.length)))
            )
          case _ if isIndentedCodeLine(line, state.listContentIndent) =>
            (
              Seq(Token(line, Some("code-block-text"))),
              nextState(Some(IndentedCodeBlock))
            )
          case _ =>
            line match {
              case heading(marker, space, rest) =>
                (
                  Seq(Token(marker, Some("syntax heading-marker"))) ++
                    Seq(Token(space)) ++
                    tokenizeInline(rest, Some("heading-text")),
                  nextState(None)
                )
              case blockquote(marker, rest) =>
                (
                  Seq(Token(marker, Some("syntax quote-marker"))) ++
                    tokenizeInline(rest, Some("quote-text")),
                  nextState(None)
                )
              case unorderedList(indent, marker, space, rest) =>
                (
                  Seq(
                    Token(indent),
                    Token(marker, Some("syntax list-marker")),
                    Token(space)
                  ) ++ tokenizeInline(rest),
                  nextState(None)
                )
              case orderedList(indent, marker, space, rest) =>
                (
                  Seq(
                    Token(indent),
                    Token(marker, Some("syntax list-marker")),
                    Token(space)
                  ) ++ tokenizeInline(rest),
                  nextState(None)
                )
              case thematicBreak() =>
                (Seq(Token(line, Some("syntax thematic-break"))), nextState(None))
              case _ =>
                (tokenizeInline(line), nextState(None))
            }
        }
    }
  }

  private def isIndentedCodeLine(
      line: String,
      listContentIndent: Option[Int]
  ): Boolean = {
    val indentWidth = leadingIndentWidth(line)
    val minimumIndent =
      listContentIndent.map(_ + IndentUnit.length).getOrElse(IndentUnit.length)

    indentWidth >= minimumIndent && parseListItem(line).isEmpty
  }

  private def nextListContentIndent(
      line: String,
      currentIndent: Option[Int]
  ): Option[Int] =
    if (line.isBlank) currentIndent
    else
      parseListItem(line)
        .map(_.prefix.length)
        .orElse(currentIndent.filter(leadingIndentWidth(line) >= _))

  private def parseFence(line: String): Option[(String, String)] = {
    val trimmed = line.dropWhile(_ == ' ')
    val indentLength = line.length - trimmed.length

    if (indentLength > 3 || trimmed.isEmpty) None
    else {
      val markerChar = trimmed.head
      if (markerChar != '`' && markerChar != '~') None
      else {
        val markerLength = trimmed.takeWhile(_ == markerChar).length
        if (markerLength < 3) None
        else {
          val marker = line.take(indentLength + markerLength)
          Some((marker, line.drop(indentLength + markerLength)))
        }
      }
    }
  }

  private def isClosingFence(
      marker: String,
      rest: String,
      openFence: FencedCodeBlock
  ): Boolean =
    marker.last == openFence.markerChar &&
      marker.trim.length >= openFence.markerLength &&
      rest.trim.isEmpty

  private def tokenizeInline(
      text: String,
      defaultClass: Option[String] = None
  ): Seq[Token] = {
    val patterns = Seq(
      ("image", raw"!\[[^\]]*\]\([^)]+\)".r),
      ("link", raw"\[[^\]]+\]\([^)]+\)".r),
      ("code", raw"`[^`]+`".r),
      ("bold", raw"\*\*[^*\n]+\*\*|__[^_\n]+__".r),
      ("strike", raw"~~[^~\n]+~~".r),
      ("italic", raw"\*[^*\n]+\*|_[^_\n]+_".r)
    )

    val tokens = Seq.newBuilder[Token]
    var index = 0

    while (index < text.length) {
      val slice = text.substring(index)
      val found = patterns.flatMap { case (className, regex) =>
        regex.findFirstMatchIn(slice).map(m => (className, m))
      }.sortBy(_._2.start).headOption

      found match {
        case Some((className, matched)) =>
          if (matched.start > 0)
            tokens += Token(
              slice.substring(0, matched.start),
              defaultClass
            )

          tokens += Token(
            matched.matched,
            Some(defaultClass.fold(className)(d => s"$d $className"))
          )
          index += matched.end

        case None =>
          tokens += Token(slice, defaultClass)
          index = text.length
      }
    }

    val built = tokens.result()
    if (built.isEmpty) Seq(Token("", defaultClass)) else built
  }

  private def editOnEnter(
      text: String,
      selectionStart: Int,
      selectionEnd: Int
  ): Option[SelectionEdit] = {
    val context = lineContext(text, selectionStart)
    parseListItem(context.line).map { item =>
      if (item.isBlank) {
        val replacement = item.indent
        SelectionEdit(
          value =
            text.substring(0, context.lineStart) +
              replacement +
              text.substring(context.lineEnd),
          selectionStart = context.lineStart + replacement.length,
          selectionEnd = context.lineStart + replacement.length
        )
      } else {
        val insertion = "\n" + item.nextPrefix
        SelectionEdit(
          value =
            text.substring(0, selectionStart) +
              insertion +
              text.substring(selectionEnd),
          selectionStart = selectionStart + insertion.length,
          selectionEnd = selectionStart + insertion.length
        )
      }
    }
  }

  private def editOnTab(
      text: String,
      selectionStart: Int,
      selectionEnd: Int,
      shiftKey: Boolean
  ): Option[SelectionEdit] = {
    val context = lineContext(text, selectionStart)
    parseListItem(context.line).map { _ =>
      if (shiftKey) {
        val removable = leadingSpaces(context.line).min(IndentUnit.length)
        if (removable == 0)
          SelectionEdit(text, selectionStart, selectionEnd)
        else
          SelectionEdit(
            value =
              text.substring(0, context.lineStart) +
                context.line.drop(removable) +
                text.substring(context.lineEnd),
            selectionStart = math.max(context.lineStart, selectionStart - removable),
            selectionEnd = math.max(context.lineStart, selectionEnd - removable)
          )
      } else
        SelectionEdit(
          value =
            text.substring(0, context.lineStart) +
              IndentUnit +
              context.line +
              text.substring(context.lineEnd),
          selectionStart = selectionStart + IndentUnit.length,
          selectionEnd = selectionEnd + IndentUnit.length
        )
    }.filter(edit => edit.value != text)
  }

  private def lineContext(text: String, cursor: Int): LineContext = {
    val lineStart = text.lastIndexOf('\n', math.max(0, cursor - 1)) + 1
    val lineEnd = text.indexOf('\n', cursor) match {
      case -1  => text.length
      case end => end
    }
    LineContext(lineStart, lineEnd, text.substring(lineStart, lineEnd))
  }

  private def parseListItem(line: String): Option[ListItem] = {
    val unorderedList = raw"^(\s*)([-+*])(\s+)(.*)$$".r
    val orderedList = raw"^(\s*)(\d+\.)(\s+)(.*)$$".r

    line match {
      case unorderedList(indent, marker, padding, body) =>
        Some(
          ListItem(
            indent = indent,
            marker = marker,
            padding = padding,
            body = body,
            nextMarker = marker
          )
        )
      case orderedList(indent, marker, padding, body) =>
        val nextMarker =
          marker.stripSuffix(".").toIntOption.map(_ + 1).map(n => s"$n.").getOrElse(marker)
        Some(
          ListItem(
            indent = indent,
            marker = marker,
            padding = padding,
            body = body,
            nextMarker = nextMarker
          )
        )
      case _ => None
    }
  }

  private def leadingSpaces(text: String): Int =
    text.takeWhile(_ == ' ').length

  private def leadingIndentWidth(text: String): Int =
    if (text.startsWith("\t")) IndentUnit.length else leadingSpaces(text)
}
