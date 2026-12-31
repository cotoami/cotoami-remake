package marubinotto.vdom

import org.scalajs.dom

/** Widget implementation API. A Kind is a stable identity, not a render-time value. */
object Controller {
  trait Instance[I] {
    def mount(input: I): Unit
    def update(input: I): Unit
    def dispose(): Unit
  }

  final class Part[A <: dom.HTMLElement] private (private[vdom] val tag: String) {
    def bind: html.Mod = fields => {
      require(fields.part.isEmpty)
      fields.copy(part = Some(this))
    }
  }
  object Part {
    def input(): Part[dom.html.Input] = new Part("input")
    def div(): Part[dom.html.Div] = new Part("div")
  }

  final class Parts private[vdom] () {
    private val nodes = scala.collection.mutable.Map.empty[Part[?],dom.HTMLElement]
    private[vdom] def clear(): Unit = nodes.clear()
    private[vdom] def add(part: Part[?], el: dom.HTMLElement): Unit = {
      require(el.localName == part.tag, s"Expected ${part.tag}")
      require(!nodes.contains(part), "Duplicate part")
      nodes(part) = el
    }
    def apply[A <: dom.HTMLElement](part: Part[A]): Option[A] =
      nodes.get(part).map(_.asInstanceOf[A])
  }

  final class Kind[I, E](create: (dom.HTMLElement, Parts, E => Unit) => Instance[I]) {
    def bind(input: I)(receive: E => Unit): html.Mod = fields => {
      require(fields.controller.isEmpty)
      fields.copy(controller = Some(Binding(this, input, receive)))
    }

    private[vdom] def start(host: dom.HTMLElement, parts: Parts, initial: E => Unit): Live =
      new Live {
        private var receive = initial
        private val instance = create(host, parts, e => receive(e))
        def mount(next: Binding[?,?]): Unit = instance.mount(checked(next).input)
        private def checked(next: Binding[?,?]): Binding[I,E] = {
          require(next.kind eq Kind.this)
          next.asInstanceOf[Binding[I,E]]
        }
        def update(next: Binding[?,?]): Unit = {
          // Only this exact kind can construct descriptions for this instance.
          val current = checked(next)
          receive = current.receive
          instance.update(current.input)
        }
        def dispose(): Unit =
          try instance.dispose()
          finally receive = _ => ()
      }
  }

  final class Binding[I,E] private[Controller] (
      private[vdom] val kind: Kind[I,E], val input: I, val receive: E => Unit
  ) {
    private[vdom] def start(host: dom.HTMLElement, parts: Parts): Live =
      kind.start(host, parts, receive)
  }

  private[vdom] trait Live {
    def mount(next: Binding[?,?]): Unit
    def update(next: Binding[?,?]): Unit
    def dispose(): Unit
  }
}
