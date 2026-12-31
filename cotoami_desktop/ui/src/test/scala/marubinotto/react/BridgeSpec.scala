package marubinotto.react

import org.scalajs.dom
import scala.scalajs.js
import marubinotto.examples.Widgets.*

class BridgeSpec extends ReactMount {
  test("requests survive ordinary commits and replay per React lifetime") {
    mounted { (root, host) =>
      val proto = js.Dynamic.global.window.HTMLElement.prototype
      var seen = Vector.empty[String]
      val scroll: js.ThisFunction1[dom.Element, Boolean, Unit] = (el, align) => {
        assert(host.contains(el) && !align)
        seen :+= el.parentNode.textContent
      }
      proto.scrollIntoView = scroll
      def show(k: String, n: Int, text: String) = Flush(() =>
        root.render(Bridge(messages(text, n)).withKey(k)))
      try {
        show("a", 1, "first")
        show("a", 1, "ignored")
        show("a", 2, "new")
        show("b", 2, "again")
        Flush(() => root.render(html.div()()))
        show("b", 2, "back")
        assert(seen == Vector("first","new","again","back"))
      } finally js.Dynamic.global.Reflect.deleteProperty(proto, "scrollIntoView")
    }
  }
}
