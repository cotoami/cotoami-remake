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
  val onClick = handler("click")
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
