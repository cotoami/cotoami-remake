package marubinotto.vdom

import org.scalajs.dom
import VNode.*

final class Root(host: dom.Element) {
  private val doc = host.ownerDocument
  private final class Mounted(var node: VNode, val first: dom.Node, val last: dom.Node) {
    var children = Vector.empty[Mounted]
  }

  host.textContent = ""
  private var current = Vector.empty[Mounted]

  def render(node: VNode): Unit = {
    def validate(items: Vector[VNode]): Unit = {
      val seen = scala.collection.mutable.Set.empty[String]
      items.foreach { item =>
        item.key.foreach(k => require(seen.add(k), s"Duplicate sibling key: $k"))
        item match {
          case Element(_, _, children) if children.nonEmpty => validate(children)
          case Group(_, children) => validate(children)
          case _ => ()
        }
      }
    }
    if (scala.scalajs.LinkingInfo.developmentMode) validate(Vector(node))
    current = reconcile(host, current, Vector(node), null)
  }

  def unmount(): Unit = {
    current.foreach(remove)
    current = Vector.empty
  }

  private def remove(m: Mounted): Unit = {
    if (m.first ne m.last) m.children.foreach(remove)
    m.first.parentNode.removeChild(m.first)
    if (m.last ne m.first) m.last.parentNode.removeChild(m.last)
  }

  private def compatible(old: VNode, next: VNode): Boolean = (old, next) match {
    case (Empty, Empty) | (_: Text, _: Text) | (_: Group, _: Group) => true
    case (a: Element, b: Element) => a.tag == b.tag
    case _ => false
  }

  private def reconcile(parent: dom.Node, old: Vector[Mounted],
      items: Vector[VNode], end: dom.Node): Vector[Mounted] = {
    if (old.isEmpty && items.isEmpty) return Vector.empty
    val keyed = scala.collection.mutable.Map.empty[String, Int]
    old.indices.foreach(i => old(i).node.key.foreach(k => keyed(k) = i))
    val keep = Array.fill(old.size)(false)
    val result = new Array[Mounted](items.size)
    items.indices.foreach { i =>
      val node = items(i)
      val j = node.key match {
        case Some(k) => keyed.remove(k).getOrElse(-1)
        case None => if (i < old.size && old(i).node.key.isEmpty) i else -1
      }
      if (j >= 0 && compatible(old(j).node, node)) {
        keep(j) = true
        result(i) = old(j)
      }
    }
    old.indices.foreach(i => if (!keep(i)) remove(old(i)))

    // The suffix is already in final order. Move only non-adjacent ranges.
    var before = end
    items.indices.reverse.foreach { i =>
      if (result(i) == null) result(i) = mount(parent, items(i), before)
      else {
        val m = result(i)
        patch(m, items(i))
        if (m.last.nextSibling != before) {
          var cursor = m.first
          val stop = m.last.nextSibling
          while (cursor != stop) {
            val next = cursor.nextSibling
            parent.insertBefore(cursor, before)
            cursor = next
          }
        }
      }
      before = result(i).first
    }
    result.toVector
  }

  private def patch(m: Mounted, node: VNode): Unit = {
    node match {
      case Empty => ()
      case Text(s) => if (m.node != node) m.first.nodeValue = s
      case Group(_, items) =>
        m.children = reconcile(m.first.parentNode, m.children, items, m.last)
      case Element(_, _, items) =>
        m.children = reconcile(m.first, m.children, items, null)
    }
    m.node = node
  }

  private def mount(parent: dom.Node, node: VNode, before: dom.Node): Mounted = {
    def single(n: dom.Node): Mounted = {
      parent.insertBefore(n, before)
      Mounted(node, n, n)
    }
    node match {
      case Empty => single(doc.createComment(""))
      case Text(s) => single(doc.createTextNode(s))
      case Group(_, items) =>
        val start = doc.createComment("[")
        val end = doc.createComment("]")
        parent.insertBefore(start, before)
        parent.insertBefore(end, before)
        val m = Mounted(node, start, end)
        m.children = items.map(mount(parent, _, end))
        m
      case Element(tag, _, items) =>
        val el = doc.createElement(tag)
        val m = Mounted(node, el, el)
        m.children = items.map(mount(el, _, null))
        parent.insertBefore(el, before)
        m
    }
  }
}
