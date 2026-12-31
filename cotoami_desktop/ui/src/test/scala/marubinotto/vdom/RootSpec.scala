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

  test("attributes and individual CSS declarations respect ownership") {
    Environment { (root, host) =>
      root.render(button(disabled := true, className := "one", attr("data-id") := "1",
        attr("aria-hidden") := "false", style("color") := "red", style("top") := "1px")())
      val el = host.firstChild.asInstanceOf[dom.html.Button]
      assert(el.disabled && el.className == "one" && el.getAttribute("aria-hidden") == "false")
      assert(el.style.top == "1px")
      el.style.left = "2px"
      root.render(button(disabled := false, className := "two", style("color") := "blue")())
      assert(!el.disabled && el.className == "two")
      assert(!el.hasAttribute("aria-hidden") && !el.hasAttribute("data-id"))
      assert(el.style.color == "blue" && el.style.left == "2px" && el.style.top == "")
    }
  }

  test("live values resync, suppress setters and reset when control ends") {
    Environment { (root, host) =>
      import scala.scalajs.js
      def view(s: String, flag: Boolean) = div()(input(value := s), textarea(value := s)(),
        input(attr("type") := "checkbox", checked := flag),
        select(value := s)(option()("abc"), option()("xyz")))
      root.render(view("abc", true))
      val fields = host.querySelectorAll("input,textarea,select")
      var writes = 0
      (0 until 4).foreach { i =>
        val obj = js.Dynamic.global.Object
        val field = fields(i).asInstanceOf[js.Dynamic]
        val name = if (i == 2) "checked" else "value"
        val d = obj.getOwnPropertyDescriptor(obj.getPrototypeOf(field), name)
        val setter = d.set
        d.set = ((v: js.Any) => { writes += 1; setter.call(field, v); () }): js.Function1[js.Any,Unit]
        obj.defineProperty(field, name, d)
        assert(field.selectDynamic(name) == (if (i == 2) true else "abc"))
        field.updateDynamic(name)(if (i == 2) false else "xyz")
      }
      writes = 0
      root.render(view("abc", true))
      assert(writes == 4)
      val area = fields(1).asInstanceOf[dom.html.TextArea]
      area.focus()
      area.setSelectionRange(1,2)
      root.render(view("abc", true))
      assert(writes == 4 && (dom.document.activeElement eq area))
      assert(area.selectionStart == 1 && area.selectionEnd == 2)
      root.render(view("xyz", false))
      assert(writes == 8 && area.value == "xyz")
      root.render(view("abc", true))
      root.render(div()(input(), textarea()(), input(attr("type") := "checkbox"), select()(option()("abc"))))
      assert(area.value == "" && !fields(2).asInstanceOf[dom.html.Input].checked)
      assert(fields(3).asInstanceOf[dom.html.Select].value == "")
    }
  }

  test("native bubbling, cancellation, replacement and teardown") {
    Environment { (root, host) =>
      var calls = Vector.empty[String]
      var targets = Vector.empty[dom.EventTarget]
      def view(label: String) = div(onClick := (e => {
        targets = Vector(e.target, e.currentTarget)
        calls :+= "parent"
      }))(button(onClick := (e => {
        calls :+= label
        if (label == "new") { e.stopPropagation(); e.preventDefault() }
      }))("go"))
      root.render(view("old"))
      val b = host.querySelector("button").asInstanceOf[dom.html.Button]
      b.click()
      assert(targets == Vector(b, host.firstChild))
      root.render(view("new"))
      root.render(view("new"))
      import scala.scalajs.js
      val event = js.Dynamic.newInstance(js.Dynamic.global.window.Event)(
        "click", js.Dynamic.literal(bubbles = true, cancelable = true))
      assert(!b.dispatchEvent(event.asInstanceOf[dom.Event]))
      root.render(div()(button()()))
      b.click()
      root.render(view("again"))
      root.render(span()())
      b.click()
      assert(calls == Vector("old","parent","new"))
    }
  }

  test("checkbox click, select change, pre-edit conflict and focused group move") {
    Environment { (root, host) => info(BrowserProbe.run(root, host)) }
  }
}
