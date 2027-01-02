package cotoami.subparts

import scala.scalajs.js
import marubinotto.vdom.{VNode, Root, html as v}
import org.scalajs.dom
import marubinotto.components.materialSymbol
import marubinotto.react.*
import marubinotto.react.Hooks.*
import marubinotto.react.html.*
import cotoami.Context
import cotoami.models.{Cotonoma, Id, Node}

object SelectCotonoma {
  // Reference identity distinguishes repeated queries, even across modal sessions.
  final class Search(val query: String)

  sealed trait CotonomaOption {
    def key: String
    def label: String
    def isDisabled: Boolean
  }

  final class ExistingCotonoma(
      val cotonoma: Cotonoma,
      val isDisabled: Boolean = false
  ) extends CotonomaOption {
    val key = s"existing:${cotonoma.id}"
    val label = cotonoma.name
  }

  final class NewCotonoma(val name: String, val targetNodeId: Id[Node])
      extends CotonomaOption {
    val key = s"new:$targetNodeId:$name"
    val label = name
    val isDisabled = false
  }

  def apply(
      options: Seq[CotonomaOption],
      value: Option[CotonomaOption],
      placeholder: String,
      onChange: Option[CotonomaOption] => Unit,
      className: String = "",
      query: String = "",
      onQuery: Option[String => Unit] = None,
      emptyText: String = "",
      showRootMark: Boolean = false,
      rootMarkLabel: Option[String] = None,
      currentCotonomaId: Option[Id[Cotonoma]] = None,
      currentMarkLabel: Option[String] = None,
      isLoading: Boolean = false,
      isClearable: Boolean = false,
      autoFocus: Boolean = false,
      openAbove: Boolean = false
  )(using context: Context): ReactNode =
    component(Props(
      options, value, placeholder, onChange, className, query, onQuery,
      emptyText, isLoading, isClearable, autoFocus, openAbove,
      context.i18n.text.Clear, context.i18n.text.SelectCotonoma_loading,
      option => divOptionLabel(option, showRootMark, rootMarkLabel,
        currentCotonomaId, currentMarkLabel),
      option => optionNode(option, showRootMark, rootMarkLabel,
        currentCotonomaId, currentMarkLabel)
    ))

  def view(
      options: Seq[CotonomaOption],
      value: Option[CotonomaOption],
      placeholder: String,
      onChange: Option[CotonomaOption] => Unit,
      className: String = "",
      query: String = "",
      onQuery: Option[String => Unit] = None,
      emptyText: String = "",
      showRootMark: Boolean = false,
      rootMarkLabel: Option[String] = None,
      currentCotonomaId: Option[Id[Cotonoma]] = None,
      currentMarkLabel: Option[String] = None,
      isLoading: Boolean = false,
      isClearable: Boolean = false,
      autoFocus: Boolean = false,
      openAbove: Boolean = false
  )(using context: Context): VNode = {
    val props = Props(
      options, value, placeholder, onChange, className, query, onQuery,
      emptyText, isLoading, isClearable, autoFocus, openAbove,
      context.i18n.text.Clear, context.i18n.text.SelectCotonoma_loading,
      option => divOptionLabel(option, showRootMark, rootMarkLabel,
        currentCotonomaId, currentMarkLabel),
      option => optionNode(option, showRootMark, rootMarkLabel,
        currentCotonomaId, currentMarkLabel)
    )
    v.div(v.className := s"cotonoma-select $className", controller.bind(props)(_ => ()))()
  }

  private case class Props(
      options: Seq[CotonomaOption],
      selected: Option[CotonomaOption],
      placeholder: String,
      select: Option[CotonomaOption] => Unit,
      css: String,
      query: String,
      edit: Option[String => Unit],
      emptyText: String,
      loading: Boolean,
      clearable: Boolean,
      autofocus: Boolean,
      above: Boolean,
      clearText: String,
      loadingText: String,
      render: CotonomaOption => ReactNode,
      node: CotonomaOption => VNode
  )

  private[subparts] case class Menu(
      open: Boolean = false,
      highlighted: Option[String] = None
  ) {
    def active(keys: Seq[String]): Option[String] =
      if (open) highlighted.filter(keys.contains).orElse(keys.headOption)
      else None

    def move(keys: Seq[String], direction: String): Menu = {
      val index = active(keys).map(keys.indexOf(_)).getOrElse(0)
      val last = keys.size - 1
      val next = direction match {
        case "Home" => 0
        case "End" => last
        case "PageUp" => (index - 5).max(0)
        case "PageDown" => (index + 5).min(last)
        case "ArrowUp" => if (index == 0) last else index - 1
        case _ => if (index == last) 0 else index + 1
      }
      Menu(true, keys.lift(next))
    }
  }

  private var serial = 0

  private val component = FunctionalComponent[Props] { p =>
    val (listId, _) = useState {
      serial += 1
      s"cotonoma-list-$serial"
    }
    val field = useDomRef[dom.html.Input]()
    val list = useDomRef[dom.html.Div]()
    val composing = useRef(false)
    val (menu, setMenu) = useState(Menu())
    // The app processes messages asynchronously. Keep the input synchronous
    // for caret and IME updates, hiding previous results until the caller catches up.
    val (text, setText) = useState(p.query)
    val state = new State(p, menu, text, m => setMenu(m), t => setText(t),
      () => composing.current, () => field.value, listId)
    import state.*
    // The popup is conditional. Mount its rows before measuring or scrolling it.
    if (PanelBuild.lists) {
      val root = useRef(Option.empty[Root])
      useLayoutEffect(() => {
        root.current = list.value.map(element => new Root(element))
        () => {
          root.current.foreach(_.unmount())
          root.current = None
        }
      }, Seq(menu.open))
      useLayoutEffect(() => root.current.foreach(_.render(rows)))
    }

    useLayoutEffect(() => {
      val reposition: js.Function1[dom.Event, Unit] = _ =>
        for (anchor <- field.value; popup <- list.value)
          positionMenu(anchor, popup, p.above)
      if (menu.open) {
        dom.window.addEventListener("resize", reposition)
        dom.window.addEventListener("scroll", reposition, true)
      }
      () => {
        dom.window.removeEventListener("resize", reposition)
        dom.window.removeEventListener("scroll", reposition, true)
      }
    }, Seq(menu.open, p.above))

    useLayoutEffect(() => {
      for (anchor <- field.value; popup <- list.value)
        positionMenu(anchor, popup, p.above)
      ()
    })
    useLayoutEffect(() => {
      for {
        popup <- list.value
        rowId <- activeId
        row <- Option(dom.document.getElementById(rowId)).map(_.asInstanceOf[dom.HTMLElement])
      } {
        if (row.offsetTop < popup.scrollTop) popup.scrollTop = row.offsetTop
        else if (row.offsetTop + row.offsetHeight > popup.scrollTop + popup.clientHeight)
          popup.scrollTop = row.offsetTop + row.offsetHeight - popup.clientHeight
      }
    }, Seq(activeId.orNull, active.orNull))

    div(className := s"cotonoma-select ${p.css}")(
      div(
        className := "select-field",
        onMouseDown := (e => {
          if (e.target != field.value.orNull) e.preventDefault()
        }),
        onClick := (_ => {
          field.value.foreach(_.focus())
          if (!menu.open) show()
          else if (p.edit.isEmpty || text.isEmpty) dismiss()
        })
      )(
        p.selected.filter(_ => text.isEmpty).map(p.render),
        input(
          ref := field,
          role := "combobox",
          aria - "label" := p.placeholder,
          aria - "describedby" := s"$listId-status",
          aria - "expanded" := menu.open.toString,
          aria - "controls" := Option.when(menu.open)(listId),
          aria - "activedescendant" := activeId,
          aria - "autocomplete" := (if (p.edit.isDefined) "list" else "none"),
          AttrPair("autoComplete", "off"),
          autoFocus := p.autofocus,
          readOnly := p.edit.isEmpty,
          value := text,
          placeholder := Option.when(p.selected.isEmpty)(p.placeholder),
          onCompositionStart := (_ => composing.current = true),
          onCompositionEnd := (_ => composing.current = false),
          onKeyDown := (e => handleKey(e.nativeEvent, () => e.stopPropagation())),
          onInput := (e => {
            setText(e.currentTarget.value)
            p.edit.foreach(_(e.currentTarget.value))
            setMenu(Menu(true))
          }),
          onBlur := (_ => dismiss())
        ),
        Option.when(canClear)(
          button(
            className := "select-clear",
            `type` := "button",
            tabIndex := -1,
            aria - "label" := p.clearText,
            onClick := (e => {
              e.stopPropagation()
              field.value.foreach(_.focus())
              choose(None)
            })
          )("×")
        ),
        span(className := "select-arrow", aria - "hidden" := "true")(
          if (loading) "…" else materialSymbol("expand_more")
        )
      ),
      span(id := s"$listId-status", className := "select-status", role := "status")(
        if (loading) p.loadingText
        else if (menu.open && options.isEmpty) p.emptyText
        else if (menu.open) options.size.toString
        else p.selected.fold("")(_.label)
      ),
      Option.when(menu.open)(
        div(
          id := listId,
          ref := list,
          role := "listbox",
          AttrPair("popover", "manual"),
          aria - "label" := p.placeholder,
          aria - "busy" := loading.toString,
          className := "select-menu",
          onMouseDown := (_.preventDefault())
        )(
          if (PanelBuild.lists) None else Some(Fragment(
            Option.when(options.isEmpty)(
              div(className := "select-empty")(if (loading) p.loadingText else p.emptyText)
            ),
            options.zipWithIndex.map { case (option, i) =>
              div(
                key := option.key,
                id := s"$listId-$i",
                role := "option",
                aria - "selected" := p.selected.exists(_.key == option.key).toString,
                aria - "disabled" := option.isDisabled.toString,
                className := (if (active.contains(option.key)) "highlighted" else ""),
                onMouseMove := (_ => {
                  if (!option.isDisabled && !active.contains(option.key))
                    setMenu(Menu(true, Some(option.key)))
                }),
                onClick := (_ => if (!option.isDisabled) choose(Some(option)))
              )(p.render(option))
            }
          ))
        )
      )
    )
  }

  private final class State(p: Props, menu: Menu, text: String,
      setMenu: Menu => Unit, setText: String => Unit, composing: () => Boolean,
      field: () => Option[dom.html.Input], listId: String) {
    val options = if (text == p.query) p.options else Seq.empty
    val loading = p.loading || text != p.query
    val keys = options.filterNot(_.isDisabled).map(_.key)
    val active = menu.active(keys)
    val activeIndex = options.indexWhere(o => active.contains(o.key))
    val current = options.lift(activeIndex)
    val activeId = current.map(_ => s"$listId-$activeIndex")
    val canClear = p.clearable && p.selected.nonEmpty

    def show(up: Boolean = false): Unit =
      setMenu(Menu(true, p.selected.map(_.key).filter(keys.contains)
        .orElse(if (up) keys.lastOption else keys.headOption)))

    def dismiss(): Unit = {
      if (text.nonEmpty) {
        setText("")
        p.edit.foreach(_(""))
      }
      setMenu(Menu())
    }

    def choose(option: Option[CotonomaOption]): Unit = {
      setText("")
      setMenu(Menu())
      p.select(option)
    }

    def handleKey(e: dom.KeyboardEvent, stop: () => Unit): Unit = {
      if (composing() || e.keyCode == 229 || e.isComposing) {
        stop()
        return
      }
      def consume(): Unit = {
        e.preventDefault()
        stop()
      }
      e.key match {
        case "ArrowDown" | "ArrowUp" if !menu.open =>
          consume()
          show(e.key == "ArrowUp")
        case "ArrowDown" | "ArrowUp" | "Home" | "End" | "PageDown" | "PageUp"
            if menu.open =>
          consume()
          setMenu(menu.move(keys, e.key))
        case "Escape" if menu.open =>
          consume()
          dismiss()
        case "Tab" if menu.open && !e.shiftKey && current.nonEmpty &&
            !p.selected.exists(o => active.contains(o.key)) =>
          consume()
          choose(current)
        case "Enter" if menu.open =>
          consume()
          current.foreach(o => choose(Some(o)))
        case " " if text.isEmpty =>
          consume()
          if (menu.open) current.foreach(o => choose(Some(o))) else show()
        case "Enter" if p.edit.isEmpty =>
          consume()
          show()
        case "Backspace" | "Delete" if canClear && text.isEmpty =>
          consume()
          choose(None)
        case _ =>
      }
    }

    def rows: VNode = v.group()(
          Option.when(options.isEmpty)(
            v.div(v.className := "select-empty")(if (loading) p.loadingText else p.emptyText)
          ),
          options.zipWithIndex.map { case (option, i) =>
            v.div(
              v.key := option.key,
              v.id := s"$listId-$i",
              v.role := "option",
              v.attr("aria-selected") := p.selected.exists(_.key == option.key).toString,
              v.attr("aria-disabled") := option.isDisabled.toString,
              v.className := (if (active.contains(option.key)) "highlighted" else ""),
              v.onMouseMove := (_ => {
                if (!option.isDisabled && !active.contains(option.key))
                  setMenu(Menu(true, Some(option.key)))
              }),
              v.onClick := (_ => if (!option.isDisabled) choose(Some(option)))
            )(p.node(option))
          }
    )

    def content(compose: Boolean => Unit): VNode = v.group()(
      v.div(
        v.className := "select-field",
        v.onMouseDown := (e => {
          if (e.target != field().orNull) e.preventDefault()
        }),
        v.onClick := (_ => {
          field().foreach(_.focus())
          if (!menu.open) show()
          else if (p.edit.isEmpty || text.isEmpty) dismiss()
        })
      )(
        p.selected.filter(_ => text.isEmpty).map(p.node),
        v.input(
          v.role := "combobox",
          v.attr("aria-label") := p.placeholder,
          v.attr("aria-describedby") := s"$listId-status",
          v.attr("aria-expanded") := menu.open.toString,
          v.attr("aria-controls").optional(Option.when(menu.open)(listId)),
          v.attr("aria-activedescendant").optional(activeId),
          v.attr("aria-autocomplete") := (if (p.edit.isDefined) "list" else "none"),
          v.attr("autocomplete") := "off",
          v.autoFocus := p.autofocus,
          v.readOnly := p.edit.isEmpty,
          v.value := text,
          v.placeholder.optional(Option.when(p.selected.isEmpty)(p.placeholder)),
          v.onCompositionStart := (_ => compose(true)),
          v.onCompositionEnd := (_ => compose(false)),
          v.onKeyDown := (e => handleKey(e, () => e.stopPropagation())),
          v.onInput := (e => {
            setText(e.currentTarget.asInstanceOf[dom.html.Input].value)
            p.edit.foreach(_(e.currentTarget.asInstanceOf[dom.html.Input].value))
            setMenu(Menu(true))
          }),
          v.onBlur := (_ => dismiss())
        ),
        Option.when(canClear)(
          v.button(
            v.className := "select-clear",
            v.`type` := "button",
            v.tabIndex := -1,
            v.attr("aria-label") := p.clearText,
            v.onClick := (e => {
              e.stopPropagation()
              field().foreach(_.focus())
              choose(None)
            })
          )("×")
        ),
        v.span(v.className := "select-arrow", v.attr("aria-hidden") := "true")(
          if (loading) "…" else PanelNodes.icon("expand_more")
        )
      ),
      v.span(v.id := s"$listId-status", v.className := "select-status", v.role := "status")(
        if (loading) p.loadingText
        else if (menu.open && options.isEmpty) p.emptyText
        else if (menu.open) options.size.toString
        else p.selected.fold("")(_.label)
      ),
      Option.when(menu.open)(
        v.div(
          v.id := listId,
          v.role := "listbox",
          v.attr("popover") := "manual",
          v.attr("aria-label") := p.placeholder,
          v.attr("aria-busy") := loading.toString,
          v.className := "select-menu",
          v.onMouseDown := (_.preventDefault())
        )(
          rows
        )
      )
    )
  }

  private val controller = new marubinotto.vdom.Controller.Kind[Props, Unit]((host, _, _) =>
    new marubinotto.vdom.Controller.Instance[Props] {
      serial += 1
      private val listId = s"cotonoma-list-$serial"
      private val root = new Root(host)
      private var p: Props = scala.compiletime.uninitialized
      private var menu = Menu()
      private var text = ""
      private var composing = false
      private var previous = Option.empty[(String, String)]
      private def field = Option(host.querySelector("input")).map(_.asInstanceOf[dom.html.Input])
      private def list = Option(host.querySelector(".select-menu")).map(_.asInstanceOf[dom.html.Div])
      val reposition: js.Function1[dom.Event, Unit] = _ =>
        for (anchor <- field; popup <- list)
          positionMenu(anchor, popup, p.above)

      private def listen(open: Boolean): Unit =
        if (open) {
          dom.window.addEventListener("resize", reposition)
          dom.window.addEventListener("scroll", reposition, true)
        } else {
          dom.window.removeEventListener("resize", reposition)
          dom.window.removeEventListener("scroll", reposition, true)
        }

      private def change(next: Menu): Unit = {
        if (next.open != menu.open) listen(next.open)
        menu = next
        render()
      }
      def mount(props: Props): Unit = {
        text = props.query
        update(props)
        if (props.autofocus) field.foreach(_.focus())
      }
      def update(props: Props): Unit = {
        p = props
        render()
      }
      private def render(): Unit = {
        val state = new State(p, menu, text, change, t => text = t, () => composing, () => field, listId)
        root.render(state.content(b => composing = b))
        if (menu.open) reposition(null)
        val next = state.activeId.zip(state.active)
        if (next != previous) for {
          popup <- list
          rowId <- state.activeId
          row <- Option(dom.document.getElementById(rowId)).map(_.asInstanceOf[dom.HTMLElement])
        } {
          if (row.offsetTop < popup.scrollTop) popup.scrollTop = row.offsetTop
          else if (row.offsetTop + row.offsetHeight > popup.scrollTop + popup.clientHeight)
            popup.scrollTop = row.offsetTop + row.offsetHeight - popup.clientHeight
        }
        previous = next
      }
      def dispose(): Unit = {
        listen(false)
        root.unmount()
      }
    }
  )

  // Use the top layer to escape scrolling containers inside dialogs.
  private def positionMenu(
      anchor: dom.html.Input,
      popup: dom.html.Div,
      above: Boolean
  ): Unit = {
    val element = popup.asInstanceOf[js.Dynamic]
    if (!js.isUndefined(element.showPopover) && !popup.matches(":popover-open"))
      element.showPopover()
    val rect = anchor.parentElement.getBoundingClientRect()
    val below = dom.window.innerHeight - rect.bottom
    val up = above || (below < 200 && rect.top > below)
    val style = popup.style
    style.width = s"${rect.width}px"
    style.left = s"${rect.left}px"
    style.maxHeight = s"${((if (up) rect.top else below) - 10).max(0).min(300)}px"
    style.top = if (up) "auto" else s"${rect.bottom + 4}px"
    style.bottom = if (up) s"${dom.window.innerHeight - rect.top + 4}px" else "auto"
  }

  private def divOptionLabel(
      option: CotonomaOption,
      showRootMark: Boolean,
      rootMarkLabel: Option[String],
      currentCotonomaId: Option[Id[Cotonoma]],
      currentMarkLabel: Option[String]
  )(using context: Context): ReactNode =
    option match {
      case option: ExistingCotonoma =>
        div(className := "existing-cotonoma")(
          context.repo.nodes.get(option.cotonoma.nodeId).map(
            PartsNode.imgNode(_)
          ),
          span(className := "cotonoma-name")(option.cotonoma.name),
          Option.when(
            showRootMark && context.repo.nodes.isNodeRoot(option.cotonoma)
          ) {
            span(className := "root-mark")(
              rootMarkLabel.map(label => s"(${label})").getOrElse("")
            )
          },
          Option.when(currentCotonomaId.contains(option.cotonoma.id)) {
            span(className := "current-mark")(
              currentMarkLabel.map(label => s"(${label})").getOrElse("")
            )
          }
        )

      case option: NewCotonoma =>
        div(className := "new-cotonoma")(
          span(className := "description")(
            s"${context.i18n.text.SelectCotonoma_newCotonoma}:"
          ),
          context.repo.nodes.get(option.targetNodeId).map(
            PartsNode.imgNode(_)
          ),
          span(className := "cotonoma-name")(option.name)
        )
    }

  private def optionNode(
      option: CotonomaOption,
      showRootMark: Boolean,
      rootMarkLabel: Option[String],
      currentCotonomaId: Option[Id[Cotonoma]],
      currentMarkLabel: Option[String]
  )(using context: Context): VNode =
    option match {
      case option: ExistingCotonoma =>
        v.div(v.className := "existing-cotonoma")(
          context.repo.nodes.get(option.cotonoma.nodeId).map(
            PanelNodes.image(_)
          ),
          v.span(v.className := "cotonoma-name")(option.cotonoma.name),
          Option.when(
            showRootMark && context.repo.nodes.isNodeRoot(option.cotonoma)
          ) {
            v.span(v.className := "root-mark")(
              rootMarkLabel.map(label => s"(${label})").getOrElse("")
            )
          },
          Option.when(currentCotonomaId.contains(option.cotonoma.id)) {
            v.span(v.className := "current-mark")(
              currentMarkLabel.map(label => s"(${label})").getOrElse("")
            )
          }
        )

      case option: NewCotonoma =>
        v.div(v.className := "new-cotonoma")(
          v.span(v.className := "description")(
            s"${context.i18n.text.SelectCotonoma_newCotonoma}:"
          ),
          context.repo.nodes.get(option.targetNodeId).map(
            PanelNodes.image(_)
          ),
          v.span(v.className := "cotonoma-name")(option.name)
        )
    }
}
