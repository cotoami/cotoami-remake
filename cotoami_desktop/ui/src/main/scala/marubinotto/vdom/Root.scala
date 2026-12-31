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
    unmount()
    current = Vector(mount(host, node, null))
  }

  def unmount(): Unit = {
    current.foreach(remove)
    current = Vector.empty
  }

  private def remove(m: Mounted): Unit = {
    m.children.foreach(remove)
    m.first.parentNode.removeChild(m.first)
    if (m.last ne m.first) m.last.parentNode.removeChild(m.last)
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
        val m = single(el)
        m.children = items.map(mount(el, _, null))
        m
    }
  }
}
