package marubinotto.vdom

import org.scalajs.dom
import org.scalatest.funsuite.AnyFunSuite
import html.*

class RootSpec extends AnyFunSuite {
  test("exclusive host, adjacent text, nested groups and reusable roots") {
    Environment { (root, host) =>
      assert(host.firstChild == null)
      val other = Root(dom.document.createElement("aside"))
      other.render(VNode.Empty)
      root.render(group()(div()("a", 2, 3.5, None), group()(span()("b"))))
      assert(host.textContent == "a23.5b")
      assert(host.querySelector("div").childNodes.length == 4)
      other.unmount()
      assert(host.childNodes.length == 6)
      root.unmount()
      root.unmount()
      assert(host.firstChild == null)
      root.render(VNode.Empty)
      assert(host.firstChild.nodeType == 8)
    }
  }
}
