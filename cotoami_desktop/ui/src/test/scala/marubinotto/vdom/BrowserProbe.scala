package marubinotto.vdom

import org.scalajs.dom
import scala.scalajs.js
import html.*

// Also run as an isolated optimized WKWebView entry point.
object BrowserProbe {
  def main(args: Array[String]): Unit = {
    val host = dom.document.body
    val root = Root(host)
    try host.setAttribute("result", run(root, host))
    finally root.unmount()
  }

  def run(root: Root, host: dom.Element): String = {
    var changes = ""
    def field = group(Some("field"))(input(value := "abcd",
      onInput := (_ => changes += "i")))
    def rest = div(key := "rest")(
      input(attr("type") := "checkbox", onChange := (_ => changes += "c")),
      select(onChange := (_ => changes += "s"))(option()("a"), option()("b")))
    root.render(group()(field, rest))
    val text = host.querySelector("input").asInstanceOf[dom.html.Input]
    val box = host.querySelector("[type=checkbox]").asInstanceOf[dom.html.Input]
    val menu = host.querySelector("select").asInstanceOf[dom.html.Select]
    box.click()
    menu.value = "b"
    def fire(el: dom.Element, name: String): Unit = {
      val event = js.Dynamic.newInstance(js.Dynamic.global.window.Event)(
        name, js.Dynamic.literal(bubbles = true))
      el.dispatchEvent(event.asInstanceOf[dom.Event])
    }
    fire(menu, "change")
    text.focus()
    fire(text, "compositionstart")
    text.value = "仮"
    fire(text, "input")
    require(changes == "csi")
    root.render(group()(field, rest))
    require(text.value == "abcd")
    fire(text, "compositionend")
    text.setSelectionRange(1, 3)
    def state = s"${dom.document.activeElement eq text}/${text.selectionStart}/${text.selectionEnd}"
    root.render(group()(field, rest))
    val stable = state
    require(stable == "true/1/3")
    root.render(group()(rest, field))
    require(host.lastChild.previousSibling.previousSibling eq text)
    require(state == stable)
    s"events=$changes resync=abcd stable=$stable moved=$state"
  }
}
