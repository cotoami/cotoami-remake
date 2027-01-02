package marubinotto.vdom

import org.scalajs.dom
import VNode.*
import scala.scalajs.js

@js.native
private trait Control extends js.Object {
  var value: String = js.native
  var checked: Boolean = js.native
}

final class Root(private var host: dom.Element) {
  private val doc = host.ownerDocument
  private final class EventBinding(var callback: dom.Event => Unit) {
    val listener: js.Function1[dom.Event, Unit] = e => callback(e)
  }

  private final class Mounted(var node: VNode, val first: dom.Node, val last: dom.Node) {
    acquired += this
    var disposed = false
    var detached = false
    var cell: Option[Local.Cell] = None
    var parts: Option[Controller.Parts] = None
    var live: Option[Controller.Live] = None
    var bindings = Map.empty[String, EventBinding]
    var children = Vector.empty[Mounted]
  }

  host.textContent = ""
  private var current = Vector.empty[Mounted]

  private val readers = scala.collection.mutable.Set.empty[Controller.LayoutReader]
  private var liveCount = 0
  private var hasControllers = false
  // Only new occurrences can be missing from the published tree on failure.
  private val acquired = scala.collection.mutable.ArrayBuffer.empty[Mounted]
  private var failed: Option[Throwable] = None
  private var busy = false
  private def commit(work: => Unit): Unit = {
    require(host != null, "Closed root")
    require(!busy, "Recursive root commit")
    require(failed.isEmpty, "Unmount failed tree before reuse")
    busy = true
    try {
      readers.foreach(_.beforePatch())
      work
      acquired.clear()
    } catch {
      case error: Throwable =>
        failed = Some(error)
        throw error
    } finally busy = false
  }

  private def validate(items: Vector[VNode]): Unit = {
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

  def render(node: VNode): Unit = commit {
    if (scala.scalajs.LinkingInfo.developmentMode) validate(Vector(node))
    hasControllers = false
    current = reconcile(host, current, Vector(node), null)
    if (hasControllers || liveCount > 0) {
      current.foreach(resolve(_, None))
      current.foreach(finish)
    }
  }

  private final class Cleanup(var primary: Option[Throwable]) {
    def attempt(action: => Unit): Unit =
      try action
      catch {
        case error: Throwable => primary match {
          case None => primary = Some(error)
          case Some(first) if first ne error => first.addSuppressed(error)
          case _ => ()
        }
      }
  }

  // A terminal owner may outlive its DOM through pending cleanup closures.
  // Keep unmount reusable for owners that will render into the same host.
  private[marubinotto] def close(): Unit = {
    require(!busy, "Recursive root commit")
    try unmount()
    finally host = null
  }

  def unmount(): Unit = {
    require(!busy, "Recursive root commit")
    busy = true
    val cleanup = new Cleanup(failed)
    try {
      current.foreach(dispose(_, cleanup))
      acquired.foreach(dispose(_, cleanup))
      current.foreach(detach(_, cleanup))
      acquired.foreach(detach(_, cleanup))
      if (failed.isEmpty) cleanup.primary.foreach(throw _)
    } finally {
      current = Vector.empty
      acquired.clear()
      failed = None
      busy = false
    }
  }

  private def remove(m: Mounted): Unit = {
    val cleanup = new Cleanup(None)
    dispose(m, cleanup)
    detach(m, cleanup)
    cleanup.primary.foreach(throw _)
  }

  private def resolve(m: Mounted, outer: Option[Controller.Parts]): Unit = {
    val scope = m.node match {
      case Element(_, fields, _) =>
        fields.part.foreach { part =>
          outer.getOrElse(throw new IllegalArgumentException("Unscoped part"))
            .add(part, m.first.asInstanceOf[dom.HTMLElement])
        }
        if (fields.controller.isDefined) {
          if (m.parts.isEmpty) m.parts = Some(Controller.Parts())
          m.parts.foreach(_.clear())
          m.parts
        } else outer
      case _ => outer
    }
    m.children.foreach(resolve(_, scope))
  }

  private def finish(m: Mounted): Unit = {
    m.children.foreach(finish)
    notifyController(m)
  }

  private def notifyController(m: Mounted): Unit = {
    m.node match {
      case Element(_, fields, _) => fields.controller.foreach { binding =>
        m.live match {
          case Some(live) => live.update(binding)
          case None =>
            val live = binding.start(m.first.asInstanceOf[dom.HTMLElement], m.parts.get)
            m.live = Some(live)
            liveCount += 1
            live.mount(binding)
            live.reader.foreach(readers.add)
        }
      }
      case _ => ()
    }
  }

  private def release(m: Mounted): Unit = m.live.foreach { live =>
    m.live = None
    liveCount -= 1
    live.reader.foreach(readers.remove)
    try live.dispose()
    finally {
      m.parts.foreach(_.clear())
      m.parts = None
    }
  }

  private def dispose(m: Mounted, cleanup: Cleanup): Unit = if (!m.disposed) {
    m.disposed = true
    m.cell.foreach(_.close())
    m.cell = None
    m.children.foreach(dispose(_, cleanup))
    cleanup.attempt(release(m))
    m.parts.foreach(_.clear())
    m.parts = None
    // Do not capture the Mounted subtree in the listener cleanup closure.
    if (m.bindings.nonEmpty) {
      val target = m.first
      val bindings = m.bindings.iterator
      while (bindings.hasNext) {
        val (name, b) = bindings.next()
        b.callback = _ => ()
        cleanup.attempt(target.removeEventListener(name, b.listener))
      }
      m.bindings = Map.empty
    }
  }

  private def detach(m: Mounted, cleanup: Cleanup): Unit = if (!m.detached) {
    m.detached = true
    def drop(n: dom.Node): Unit = cleanup.attempt {
      if (n.parentNode != null) n.parentNode.removeChild(n)
    }
    if (m.first ne m.last) m.children.foreach(detach(_, cleanup))
    // Ranges need their children through detach, never afterwards.
    m.children = Vector.empty
    drop(m.first)
    if (m.last ne m.first) drop(m.last)
  }

  private def compatible(old: VNode, next: VNode): Boolean = (old, next) match {
    case (Empty, Empty) | (_: Text, _: Text) | (_: Group, _: Group) => true
    case (a: Memo.Boundary[?], b: Memo.Boundary[?]) => a.kind eq b.kind
    case (a: Local.Boundary[?], b: Local.Boundary[?]) => a.kind eq b.kind
    case (a: Element, b: Element) => a.tag == b.tag
    case _ => false
  }

  private def reconcile(parent: dom.Node, old: Vector[Mounted],
      items: Vector[VNode], end: dom.Node): Vector[Mounted] = {
    if (old.isEmpty && items.isEmpty) return Vector.empty
    // Check the entire sequence before writing. A mismatch needs the
    // original occurrences intact for keyed and positional matching.
    var prefix = 0
    if (old.size == items.size) {
      while (prefix < old.size && old(prefix).node.key == items(prefix).key &&
          compatible(old(prefix).node, items(prefix))) prefix += 1
      if (prefix == old.size) {
        // Keep the general path's reverse patch order, including live repairs.
        var i = old.size - 1
        while (i >= 0) {
          patch(old(i), items(i))
          i -= 1
        }
        return old
      }
    }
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
          val stop = m.last.nextSibling
          // Moving a focused node with insertBefore blurs it in WebKit.
          // Rotate the intervening siblings instead, at most once per list.
          val active = doc.asInstanceOf[dom.HTMLDocument].activeElement
          var cursor = m.first
          while (cursor != stop && !cursor.contains(active)) cursor = cursor.nextSibling
          if (cursor == stop) move(parent, m.first, stop, before)
          else move(parent, stop, before, m.first)
        }
      }
      before = result(i).first
    }
    result.toVector
  }

  private def move(parent: dom.Node, start: dom.Node, stop: dom.Node, before: dom.Node): Unit = {
    var cursor = start
    while (cursor != stop) {
      val next = cursor.nextSibling
      parent.insertBefore(cursor, before)
      cursor = next
    }
  }

  private def build(m: Mounted, local: Local.Boundary[?]): Vector[VNode] = {
    val output = Vector(m.cell.get.build(local))
    if (scala.scalajs.LinkingInfo.developmentMode) validate(output)
    output
  }

  private def rebuild(m: Mounted, local: Local.Boundary[?]): Unit =
    m.children = reconcile(m.first.parentNode, m.children, build(m, local), m.last)

  private def step(target: Mounted, change: () => Boolean): Unit = commit {
    if (change()) {
      // New bindings are discovered during patch. Existing controllers
      // outside this branch are represented by the root's live count.
      hasControllers = false
      rebuild(target, target.node.asInstanceOf[Local.Boundary[?]])
      if (hasControllers || liveCount > 0) {
        current.foreach(resolve(_, None))
        def refresh(m: Mounted): Boolean = {
          if (m eq target) finish(m)
          else if (m.children.exists(refresh)) notifyController(m)
          else return false
          true
        }
        require(current.exists(refresh))
      }
    }
  }

  private def output(memo: Memo.Boundary[?]): Vector[VNode] = {
    val nodes = Vector(memo.build())
    if (scala.scalajs.LinkingInfo.developmentMode) validate(nodes)
    nodes
  }

  private def patch(m: Mounted, node: VNode): Unit = {
    node match {
      case memo: Memo.Boundary[?] =>
        // Compare with the input that actually built this occurrence.
        if (m.node.asInstanceOf[Memo.Boundary[?]].accepts(memo)) return
        m.children = reconcile(m.first.parentNode, m.children, output(memo), m.last)
      case local: Local.Boundary[?] => rebuild(m, local)
      case Empty => ()
      case Text(s) => if (m.node != node) m.first.nodeValue = s
      case Group(_, items) =>
        m.children = reconcile(m.first.parentNode, m.children, items, m.last)
      case Element(_, fields, items) =>
        val old = m.node.asInstanceOf[Element].fields
        updateElement(m, old, fields) {
          reconcile(m.first, m.children, items, null)
        }
    }
    m.node = node
  }

  private def mount(parent: dom.Node, node: VNode, before: dom.Node): Mounted = {
    def single(n: dom.Node): Mounted = {
      parent.insertBefore(n, before)
      Mounted(node, n, n)
    }
    def range() = Mounted(node, doc.createComment("["), doc.createComment("]"))
    def insert(m: Mounted, items: Vector[VNode]): Mounted = {
      parent.insertBefore(m.first, before)
      parent.insertBefore(m.last, before)
      m.children = items.map(mount(parent, _, m.last))
      m
    }
    node match {
      case Empty => single(doc.createComment(""))
      case Text(s) => single(doc.createTextNode(s))
      case memo: Memo.Boundary[?] => insert(range(), output(memo))
      case Group(_, items) => insert(range(), items)
      case local: Local.Boundary[?] =>
        val m = range()
        val cell = Local.start(local, change => step(m, change))
        m.cell = Some(cell)
        // Validate the initial output before publishing either anchor.
        try insert(m, build(m, local))
        catch {
          case error: Throwable =>
            cell.close()
            throw error
        }
      case Element(tag, fields, items) =>
        val el = doc.createElement(tag)
        val m = Mounted(node, el, el)
        updateElement(m, Fields(), fields)(items.map(mount(el, _, null)))
        parent.insertBefore(el, before)
        m
    }
  }

  private def updateElement(m: Mounted, old: Fields, next: Fields)(
      children: => Vector[Mounted]
  ): Unit = {
    if (next.controller.isDefined) hasControllers = true
    old.controller.foreach { previous =>
      if (!next.controller.exists(_.kind eq previous.kind)) release(m)
    }
    val el = m.first.asInstanceOf[dom.HTMLElement]
    old.attrs.keysIterator.filterNot(next.attrs.contains).foreach(el.removeAttribute)
    next.attrs.foreach { case (name, v) =>
      if (!old.attrs.get(name).contains(v)) el.setAttribute(name, v)
    }
    old.styles.keysIterator.filterNot(next.styles.contains).foreach(el.style.removeProperty(_))
    next.styles.foreach { case (name, v) =>
      if (!old.styles.get(name).contains(v)) el.style.setProperty(name, v, "")
    }

    m.bindings.foreach { case (name, b) =>
      if (!next.events.contains(name)) {
        b.callback = _ => ()
        m.bindings -= name
        el.removeEventListener(name, b.listener)
      }
    }
    next.events.foreach { case (name, callback) =>
      m.bindings.get(name) match {
        case Some(b) => b.callback = callback
        case None =>
          val b = EventBinding(callback)
          m.bindings += name -> b
          el.addEventListener(name, b.listener)
      }
    }

    // Options must exist before setting a select's live value.
    m.children = children
    val control = el.asInstanceOf[Control]
    if (next.value.isDefined || old.value.isDefined) {
      val v = next.value.getOrElse("")
      if (control.value != v) control.value = v
    }
    if (next.checked.isDefined || old.checked.isDefined) {
      val v = next.checked.getOrElse(false)
      if (control.checked != v) control.checked = v
    }
  }
}
