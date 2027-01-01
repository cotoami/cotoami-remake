package marubinotto.vdom

import org.scalajs.dom

sealed trait VNode {
  def key: Option[String]
}

object VNode {
  case object Empty extends VNode { val key = None }
  final case class Text(content: String) extends VNode { val key = None }
  final case class Group(key: Option[String], children: Vector[VNode]) extends VNode
  final case class Element(tag: String, fields: Fields, children: Vector[VNode])
      extends VNode {
    def key = fields.key
  }

  final case class Fields(
      key: Option[String] = None,
      attrs: Map[String, String] = Map.empty,
      styles: Map[String, String] = Map.empty,
      value: Option[String] = None,
      checked: Option[Boolean] = None,
      part: Option[Controller.Part[?]] = None,
      controller: Option[Controller.Binding[?,?]] = None,
      events: Map[String, dom.Event => Unit] = Map.empty
  )
}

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
  }
  val key = Field[String]((f, k) => f.copy(key = Some(k)))
  def attr(name: String) = Field[String]((f, s) =>
    f.copy(attrs = f.attrs.updated(name, s)))
  val className = attr("class")
  val disabled = Field[Boolean]((f, b) =>
    f.copy(attrs = if (b) f.attrs.updated("disabled", "") else f.attrs - "disabled"))
  def style(name: String) = Field[String]((f, s) =>
    f.copy(styles = f.styles.updated(name, s)))
  val value = Field[String]((f, s) => f.copy(value = Some(s)))
  val checked = Field[Boolean]((f, b) => f.copy(checked = Some(b)))
  private def handler(name: String) = Field[dom.Event => Unit]((f, h) =>
    f.copy(events = f.events.updated(name, h)))
  val onDoubleClick = handler("dblclick")
  val onMouseDown = handler("mousedown")
  val onPointerDown = handler("pointerdown")
  val onWheel = handler("wheel")
  val onKeyDown = handler("keydown")
  val onClick = handler("click")
  val onMouseOver = handler("mouseover")
  val onInput = handler("input")
  val onChange = handler("change")

  def group(k: Option[String] = None)(items: Child*): VNode =
    Group(k, children(items))
  private def fields(mods: Seq[Mod]) = mods.foldLeft(Fields())((f, m) => m(f))
  final class Tag(name: String) {
    def apply(mods: Mod*)(items: Child*): VNode =
      Element(name, fields(mods), children(items))
  }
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

/** Presentation only. The caller supplies an enqueue-only destination. */
object Local {
  type Submit[S] = (S => S) => Unit
  final class Work private[Local] (val run: () => Unit)

  final class Kind[S] {
    def apply(initial: => S, enqueue: Work => Unit, key: Option[String] = None)(
        view: (S, Submit[S]) => VNode
    ): VNode = new Boundary(this, key, () => initial, enqueue, view)
  }

  private[vdom] final class Boundary[S] private[Local] (
      val kind: Kind[S], val key: Option[String], val initial: () => S,
      val enqueue: Work => Unit, val view: (S, Submit[S]) => VNode
  ) extends VNode

  // A retained submitter or queued work holds only this disconnected target
  // after teardown. Never capture the mounted tree in the delivery closure.
  private final class Target[S] {
    var enqueue: Option[Work => Unit] = None
    var deliver: Option[Submit[S]] = None
    def submit(f: S => S): Unit =
      enqueue.foreach(_(new Work(() => deliver.foreach(_(f)))))
  }

  private[vdom] trait Cell {
    def build(next: Boundary[?]): VNode
    def close(): Unit
  }

  private[vdom] def start[S](first: Boundary[S], commit: (() => Boolean) => Unit): Cell =
    create(first.kind, first.initial(), commit)

  private def create[S](kind: Kind[S], initial: S, commit: (() => Boolean) => Unit): Cell =
    new Cell {
      private val target = new Target[S]
      private var state = initial
      target.deliver = Some(f => commit(() => {
        val next = f(state)
        val changed = state != next
        if (changed) state = next
        changed
      }))
      def build(next: Boundary[?]): VNode = {
        require(next.kind eq kind)
        val current = next.asInstanceOf[Boundary[S]]
        target.enqueue = Some(current.enqueue)
        val destination = target
        current.view(state, destination.submit)
      }
      def close(): Unit = {
        target.enqueue = None
        target.deliver = None
      }
    }
}

/** A stable view identity. Equality must cover every observable dependency,
  * including callbacks. Live DOM properties needing repair on every render
  * belong outside a skipped subtree.
  */
object Memo {
  final class Kind[A](equal: (A, A) => Boolean)(view: A => VNode) {
    def apply(input: A, key: Option[String] = None): VNode =
      new Boundary(this, key, input)

    private[Memo] def render(input: A): VNode = view(input)
    private[Memo] def same(a: A, b: A): Boolean = equal(a, b)
  }

  private[vdom] final class Boundary[A] private[Memo] (
      val kind: Kind[A], val key: Option[String], private val input: A
  ) extends VNode {
    def build(): VNode = kind.render(input)
    def accepts(next: Boundary[?]): Boolean =
      (kind eq next.kind) && kind.same(input, next.asInstanceOf[Boundary[A]].input)
  }
}
