package marubinotto.examples

import marubinotto.vdom.*
import html.*
import org.scalajs.dom

object PresentationProbe {
  def shared(host: dom.Element, render: VNode => Unit): Unit = {
    def find(selector: String) = host.querySelector(selector).asInstanceOf[dom.HTMLElement]
    var effects = Vector.empty[String]
    var rows = 0
    def native(label: String) = article(onClick := (_ => rows += 1))(
      Tag("details")()(Tag("summary")(onClick := (_.stopPropagation()))("Coto"),
        span()(label)))
    render(native("old"))
    find("summary").click()
    render(native("new"))
    require(find("details").hasAttribute("open") && rows == 0)
    find("summary").click()
    require(!find("details").hasAttribute("open") && find("details span") != null)
    var feedback = ""
    lazy val q: Driver[String] = Driver[String] { msg =>
      effects :+= msg
      feedback = if (msg.startsWith("copy")) "Copied" else "Save failed"
      block("A")
    }
    lazy val p: Presentation = Presentation(q)
    def click(selector: String): Unit = { find(selector).click(); q.drain() }
    def block(source: String, dark: Boolean = false): Unit =
      render(p.disclosure(false,"Coto")(() => rows += 1)(
        div()(p.diagram(source,dark,feedback),p.diagram("A",false))))
    block("A")
    val toggle = find("button")
    toggle.click(); toggle.click(); q.drain()
    require(toggle.getAttribute("aria-expanded") == "false" && p.active == 0)
    click("button span")
    require(rows == 0 && p.active == 2 && p.jobs.isEmpty)
    p.visible.takeRight(2).foreach(_()); q.drain()
    require(p.active == 0 && p.jobs.size == 1)
    click(".expand")
    click(".source")
    require(host.querySelectorAll(".expanded").length == 1)
    click(".source")
    click(".copy")
    require(find("[role=status]").textContent == "Copied")
    click(".save")
    require(find("[role=status]").textContent == "Save failed")
    feedback = ""
    require(effects == Vector("copy A","save A"))
    val a = p.jobs.head
    a.complete(Right("old A"))
    block("B")
    q.drain()
    require(find("[data-diagram]").textContent.contains("loading"))
    require(host.textContent.contains("old A"))
    val b = p.jobs.last
    block("A")
    val again = p.jobs.last
    require(again != a && again != b)
    block("A",true)
    val dark = p.jobs.last
    require(dark.request == ("A" -> true) && find(".expanded") != null)
    b.complete(Left("old failure"))
    dark.complete(Left("broken"))
    again.complete(Right("obsolete"))
    q.drain()
    require(host.textContent.contains("broken") && !host.textContent.contains("obsolete"))
    click(".retry")
    p.jobs.last.complete(Right("fresh")); q.drain()
    require(host.textContent.contains("fresh"))
    block("late")
    val late = p.jobs.last
    click("article button")
    require(find("[data-diagram]") == null)
    click("article button")
    require(p.active == 2 && find(".expanded") == null)
    render(VNode.Empty)
    block("late")
    late.complete(Right("stale"))
    p.visible.foreach(_()); q.drain()
    require(p.active == 0 && !host.textContent.contains("stale"))

    val field = Local.Kind[Int]()
    def editor = field(0,q.local,Some("editor")) { (n,set) =>
      group()(input(value := "abcd"),button(onClick := (_ => set(_+1)))(n))
    }
    val rest = span(key := "rest")("x")
    render(div()(editor,rest))
    val text = find("input").asInstanceOf[dom.html.Input]
    text.focus(); text.setSelectionRange(1,3)
    find("button").click()
    render(div()(rest,editor))
    q.drain()
    require(dom.document.activeElement == text && text.selectionStart == 1 &&
      text.selectionEnd == 3 && host.textContent == "x1")
    render(VNode.Empty)
  }
}
