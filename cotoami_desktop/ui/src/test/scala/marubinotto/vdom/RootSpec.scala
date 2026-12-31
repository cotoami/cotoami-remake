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

  test("key and original index govern mixed lists, group anchors and replacement") {
    Environment { (root, host) =>
      def a = span(key := "a")("A")
      def g(ns: VNode*) = group(Some("g"))(ns)
      root.render(div()(a, button()("B"), g()))
      val parent = host.firstChild
      val first = parent.firstChild
      val middle = first.nextSibling
      val end = parent.lastChild
      root.render(div()(g(group()(span()("C"))), button()("D"), a))
      assert(host.textContent == "CDA")
      assert((parent.lastChild eq first) && (end.nextSibling eq middle))
      assert(middle.firstChild.nodeValue == "D")
      root.render(div()(a, g(), button()("D")))
      assert(parent.childNodes.length == 4 && (end.nextSibling eq parent.lastChild))
      assert(middle.parentNode == null)
      root.render(div()(div(key := "a")(), span(key := "g")()))
      assert(first.parentNode == null && end.parentNode == null)
      val old = parent.firstChild
      root.render(div()(div(key := "b")()))
      assert(old.parentNode == null)
      if (scala.scalajs.LinkingInfo.developmentMode) intercept[IllegalArgumentException](root.render(div()(a, a)))
      assert(host.firstChild eq parent)
    }
  }

  test("mutation records for a small keyed list") {
    Environment { (root, host) =>
      import scala.scalajs.js
      def render(ids: String*): Unit = root.render(div()(ids.map(id =>
        span(key := id.take(1))(id))))
      render("a","b","c")
      val b = host.firstChild.childNodes(1)
      val text = b.firstChild
      val watch = js.Dynamic.newInstance(js.Dynamic.global.window.MutationObserver)(
        (() => ()): js.Function0[Unit])
      watch.observe(host, js.Dynamic.literal(childList = true, attributes = true,
        characterData = true, subtree = true))
      def check(expected: String*): Unit = {
        val records = watch.takeRecords().asInstanceOf[js.Array[js.Dynamic]]
        assert(records.map(_.selectDynamic("type").asInstanceOf[String]).toVector == expected)
        assert(host.contains(b) && (b.firstChild eq text))
      }
      render("a","b","c"); check()
      render("x","a","b","c"); check("childList")
      render("x","a","b2","c"); check("characterData")
      render("a","b2","c"); check("childList")
      render("b2","c","a"); check("childList","childList")
      render("a","c","b2"); check("childList","childList","childList","childList")
      watch.disconnect()
    }
  }
}
