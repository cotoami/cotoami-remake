package marubinotto.vdom

import org.scalajs.dom

/** Widget implementation API. A Kind is a stable identity, not a render-time value. */
object Controller {
  trait Instance[I] {
    def mount(input: I): Unit
    def update(input: I): Unit
    def dispose(): Unit
  }

  final class Parts private[vdom] ()

  final class Kind[I, E](create: (dom.HTMLElement, Parts, E => Unit) => Instance[I]) {
    def bind(input: I)(receive: E => Unit): html.Mod = fields => {
      require(fields.controller.isEmpty)
      fields.copy(controller = Some(Binding(this, input, receive)))
    }

    private[vdom] def start(host: dom.HTMLElement, parts: Parts, first: Binding[I,E]): Live =
      new Live {
        private var receive = first.receive
        private val instance = create(host, parts, e => receive(e))
        def mount(): Unit = instance.mount(first.input)
        def update(next: Binding[?,?]): Unit = {
          // Only this exact kind can construct descriptions for this instance.
          require(next.kind eq Kind.this)
          val current = next.asInstanceOf[Binding[I,E]]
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
      kind.start(host, parts, this)
  }

  private[vdom] trait Live {
    def mount(): Unit
    def update(next: Binding[?,?]): Unit
    def dispose(): Unit
  }
}
