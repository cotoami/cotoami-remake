package marubinotto.vdom

import org.scalajs.dom
import org.scalatest.funsuite.AnyFunSuite
import html.*

class HtmlSpec extends AnyFunSuite {
  test("shared fields preserve order, HTML spelling and optional modifiers") {
    val node = label(htmlFor := "x", readOnly := true, readOnly := false,
      draggable := false, spellCheck := false, tabIndex := -1,
      title := "first", title.optional(None), when(false)(fail("eager modifier")),
      when(true)(title := "last"), textAlign := "right")("<x>&")
    assert(node == Tag("label")(attr("for") := "x", attr("draggable") := "false",
      attr("spellcheck") := "false", attr("tabindex") := "-1",
      attr("title") := "last", style("text-align") := "right")("<x>&"))
  }

  test("switch from raw to shared keyed lists without replacing live controls") {
    Environment { (root, host) =>
      val other = li(key := "b")("other")
      root.render(Tag("ul")()(Seq(Tag("li")(key := "a", attr("title") := "old")(
        input(value := "old")), other)))
      val row = host.querySelector("li")
      val control = row.firstChild.asInstanceOf[dom.html.Input]
      def view(hint: Option[String]) = ul()(Vector(other, li(key := "a",
        title.optional(hint))(input(value := "new"), hint.map(s => span()(s)))))
      root.render(view(Some("<b>&")))
      assert(host.querySelector("li:last-child") eq row)
      assert(row.getAttribute("title") == "<b>&" && row.querySelector("b") == null)
      assert(row.textContent == "<b>&" && control.value == "new")
      control.value = "edited"
      root.render(view(None))
      assert(!row.hasAttribute("title") && row.textContent.isEmpty)
      assert((row.firstChild eq control) && control.value == "new")
    }
  }

  test("typed key events use the latest listener and detach on removal and unmount") {
    Environment { (root, host) =>
      import scala.scalajs.js
      var seen = ""
      def view(prefix: String) = input(onKeyDown := (e => seen += prefix + e.key))
      def fire(target: dom.Element): Unit = {
        val event = js.Dynamic.newInstance(js.Dynamic.global.window.KeyboardEvent)(
          "keydown", js.Dynamic.literal(key = "k"))
        target.dispatchEvent(event.asInstanceOf[dom.Event])
      }
      root.render(view("a"))
      val first = host.querySelector("input")
      fire(first)
      root.render(view("b"))
      fire(first)
      root.render(input())
      fire(first)
      root.render(view("c"))
      root.unmount()
      fire(first)
      root.render(view("d"))
      fire(host.querySelector("input"))
      assert(seen == "akbkdk")
    }
  }
}
