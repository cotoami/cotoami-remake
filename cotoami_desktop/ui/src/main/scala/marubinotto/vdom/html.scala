package marubinotto.vdom

import org.scalajs.dom

object html {
  import VNode.*
  type Child = VNode | String | Int | Double | Option[VNode] | Seq[VNode]
  private def children(items: Seq[Child]): Vector[VNode] = {
    val out = Vector.newBuilder[VNode]
    items.foreach {
      case n: VNode     => out += n
      case opt: Option[?] => out += opt.getOrElse(Empty).asInstanceOf[VNode]
      case seq: Seq[?] => out ++= seq.asInstanceOf[Seq[VNode]]
      case scalar => out += Text(scalar.toString)
    }
    out.result()
  }

  type Mod = Fields => Fields
  final class Field[A](set: (Fields, A) => Fields) {
    def :=(a: A): Mod = f => set(f, a)
    def optional(a: Option[A]): Mod = a.fold(skip)(this := _)
  }
  private val skip: Mod = fields => fields
  def when(condition: Boolean)(mod: => Mod): Mod =
    if (condition) mod else skip

  private def presence(name: String) = Field[Boolean] { (f, enabled) =>
    f.copy(attrs = if (enabled) f.attrs.updated(name, "") else f.attrs - name)
  }
  val key = Field[String]((f, k) => f.copy(key = Some(k)))
  def attr(name: String) = Field[String]((f, s) =>
    f.copy(attrs = f.attrs.updated(name, s)))
  val className = attr("class")
  val disabled = presence("disabled")
  val hidden = presence("hidden")
  val open = presence("open")
  val readOnly = presence("readonly")
  val autoFocus = presence("autofocus")
  val draggable = Field[Boolean]((f, b) => f.copy(attrs = f.attrs.updated("draggable", b.toString)))
  val spellCheck = Field[Boolean]((f, b) => f.copy(attrs = f.attrs.updated("spellcheck", b.toString)))
  val tabIndex = Field[Int]((f, n) => f.copy(attrs = f.attrs.updated("tabindex", n.toString)))
  private def limit(name: String) = Field[String | Double]((f, n) =>
    f.copy(attrs = f.attrs.updated(name, n.toString)))
  val min = limit("min")
  val max = limit("max")
  // Attribute for progress, distinct from the controlled input property.
  val valueAttr = attr("value")
  val alt = attr("alt")
  val href = attr("href")
  val id = attr("id")
  val name = attr("name")
  val placeholder = attr("placeholder")
  val role = attr("role")
  val src = attr("src")
  val title = attr("title")
  val accept = attr("accept")
  val target = attr("target")
  val rel = attr("rel")
  val start = attr("start")
  val htmlFor = attr("for")
  val `type` = attr("type")
  val ariaBusy = attr("aria-busy")
  val ariaLabel = attr("aria-label")
  val ariaInvalid = attr("aria-invalid")
  val ariaPressed = attr("aria-pressed")
  val ariaHasPopup = attr("aria-haspopup")
  val dataTooltip = attr("data-tooltip")
  val dataPlacement = attr("data-placement")

  def style(name: String) = Field[String]((f, s) =>
    f.copy(styles = f.styles.updated(name, s)))
  val textAlign = style("text-align")
  val transform = style("transform")
  val zIndex = style("z-index")
  val left = style("left")
  val top = style("top")

  val value = Field[String]((f, s) => f.copy(value = Some(s)))
  val checked = Field[Boolean]((f, b) => f.copy(checked = Some(b)))

  // Each native event name fixes the callback type. Store the original
  // function so the renderer can replace it without another forwarding closure.
  private def handler[E <: dom.Event](name: String) = Field[E => Unit]((f, h) =>
    f.copy(events = f.events.updated(name, h.asInstanceOf[dom.Event => Unit])))
  val onClick = handler[dom.MouseEvent]("click")
  val onDoubleClick = handler[dom.MouseEvent]("dblclick")
  val onMouseDown = handler[dom.MouseEvent]("mousedown")
  val onMouseUp = handler[dom.MouseEvent]("mouseup")
  val onMouseOver = handler[dom.MouseEvent]("mouseover")
  val onMouseMove = handler[dom.MouseEvent]("mousemove")
  val onMouseEnter = handler[dom.MouseEvent]("mouseenter")
  val onMouseLeave = handler[dom.MouseEvent]("mouseleave")
  val onPointerDown = handler[dom.PointerEvent]("pointerdown")
  val onPointerUp = handler[dom.PointerEvent]("pointerup")
  val onPointerMove = handler[dom.PointerEvent]("pointermove")
  val onPointerCancel = handler[dom.PointerEvent]("pointercancel")
  val onLostPointerCapture = handler[dom.PointerEvent]("lostpointercapture")
  val onWheel = handler[dom.WheelEvent]("wheel")
  val onKeyDown = handler[dom.KeyboardEvent]("keydown")
  val onFocusIn = handler[dom.FocusEvent]("focusin")
  val onFocusOut = handler[dom.FocusEvent]("focusout")
  val onFocus = handler[dom.FocusEvent]("focus")
  val onBlur = handler[dom.FocusEvent]("blur")
  val onCompositionStart = handler[dom.CompositionEvent]("compositionstart")
  val onCompositionEnd = handler[dom.CompositionEvent]("compositionend")
  val onDragEnter = handler[dom.DragEvent]("dragenter")
  val onDragLeave = handler[dom.DragEvent]("dragleave")
  val onDragOver = handler[dom.DragEvent]("dragover")
  val onDrop = handler[dom.DragEvent]("drop")
  val onInput = handler[dom.Event]("input")
  val onChange = handler[dom.Event]("change")
  val onLoad = handler[dom.Event]("load")
  val onError = handler[dom.Event]("error")
  val onCancel = handler[dom.Event]("cancel")
  val onScroll = handler[dom.Event]("scroll")
  val onSubmit = handler[dom.Event]("submit")

  def group(k: Option[String] = None)(items: Child*): VNode =
    Group(k, children(items))
  private def fields(mods: Seq[Mod]) = mods.foldLeft(Fields())((f, m) => m(f))
  final class Tag(name: String) {
    def apply(mods: Mod*)(items: Child*): VNode =
      Element(name, fields(mods), children(items))
  }
  val a = Tag("a")
  val address = Tag("address")
  val blockquote = Tag("blockquote")
  val br = Tag("br")
  val code = Tag("code")
  val details = Tag("details")
  val dialog = Tag("dialog")
  val footer = Tag("footer")
  val form = Tag("form")
  val h1 = Tag("h1")
  val h2 = Tag("h2")
  val header = Tag("header")
  val i = Tag("i")
  val img = Tag("img")
  val label = Tag("label")
  val li = Tag("li")
  val main = Tag("main")
  val nav = Tag("nav")
  val ol = Tag("ol")
  val p = Tag("p")
  val pre = Tag("pre")
  val progress = Tag("progress")
  val small = Tag("small")
  val strong = Tag("strong")
  val summary = Tag("summary")
  val time = Tag("time")
  val ul = Tag("ul")
  val div = Tag("div")
  val section = Tag("section")
  val article = Tag("article")
  val button = Tag("button")
  val span = Tag("span")
  val textarea = Tag("textarea")
  val select = Tag("select")
  val option = Tag("option")
  def input(mods: Mod*): VNode = Element("input", fields(mods), Vector.empty)
}
