package marubinotto.vdom

import org.scalajs.dom
import scala.scalajs.js
import org.scalatest.funsuite.AnyFunSuite
import html.*

class DisclosureSpec extends AnyFunSuite {
  for (mode <- List("native","model","local")) test(mode + " disclosure costs") {
    Environment { (root,host) =>
      var builds, active, starts, updates, rows, entries = 0
      val diagram = Controller.Kind[Unit,Unit] { (_,_,_) =>
        new Controller.Instance[Unit] {
          def mount(i: Unit) = { active += 1; starts += 1 }
          def update(i: Unit) = updates += 1
          def dispose() = active -= 1
        }
      }
      def details = { builds += 1; span(diagram.bind(())(_ => ()))("diagram") }
      val kind = Local.Kind[Boolean]()
      var ids = List("timeline1","timeline2","pin")
      var model = Map.empty[String,Boolean]
      def toggle(m: Map[String,Boolean], id: String) = m.updated(id,!m(id))
      lazy val q: marubinotto.examples.Driver[String] = marubinotto.examples.Driver[String](id => {
        model = toggle(model,id); show()
      })
      def row(id: String) = article(key := id,onClick := (_ => rows += 1))(
        if (mode == "native") Tag("details")()(
          Tag("summary")(onClick := (_.stopPropagation()))("Coto"), details)
        else if (mode == "local") kind(false,q.local) { (open,set) =>
          controlled(open, () => set(!_))
        }
        else controlled(model(id), () => q.dispatch(id))
      )
      def controlled(open: Boolean, flip: () => Unit) = div()(
        button(attr("aria-expanded") := open.toString, onClick := (e => {
          e.stopPropagation(); flip()
        }))("Coto"), Option.when(open)(details))
      def show(): Unit = {
        if (mode == "model") model = ids.map(id => id -> model.getOrElse(id,false)).toMap
        root.render(div()(ids.map(row)))
      }
      val watch = js.Dynamic.newInstance(js.Dynamic.global.window.MutationObserver)(
        (() => ()): js.Function0[Unit])
      watch.observe(host,js.Dynamic.literal(childList=true,attributes=true,subtree=true))
      def record(): Unit = {
        q.drain()
        entries = q.trace.count(_.startsWith("+"))
        val nodes = host.querySelectorAll("*").length
        val writes = watch.takeRecords().asInstanceOf[js.Array[js.Dynamic]].length
        println(s"$mode $builds $nodes $active $starts $updates $entries $writes")
      }
      try {
        show()
        val control = host.querySelector("summary,button").asInstanceOf[dom.HTMLElement]
        def open = if (mode == "native") control.parentNode.asInstanceOf[dom.Element].hasAttribute("open")
          else control.getAttribute("aria-expanded") == "true"
        record()
        assert(!open && active == (if (mode == "native") 3 else 0))
        control.click(); record()
        show(); record()
        ids = ids.reverse; show(); record()
        assert(open && active == (if (mode == "native") 3 else 1))
        control.click(); record()
        assert(!open && active == (if (mode == "native") 3 else 0))
        control.click(); record()
        assert(open && rows == 0)
        ids = Nil; show()
        assert(model.isEmpty && active == 0)
      } finally watch.disconnect()
    }
  }

  test("one description in two roots, latest permission, label and receiver") {
    Environment { (root,h) =>
      val second = dom.document.createElement("main")
      val other = Root(second)
      val q = marubinotto.examples.Driver[String](_ => fail())
      val widgets = marubinotto.examples.Presentation(q)
      var selected = ""
      def row(label: String, allowed: Boolean, receiver: String) =
        widgets.disclosure(false,label)(() => selected = receiver)(
          button(disabled := !allowed, onClick := (e => {
            e.stopPropagation()
            selected = receiver
          }))("nested"))
      val shared = row("Coto",false,"old")
      try {
        root.render(shared); other.render(shared)
        val toggle = h.querySelector("button").asInstanceOf[dom.HTMLElement]
        toggle.click()
        root.render(row("New",true,"first"))
        root.render(row("New",true,"second"))
        q.drain()
        assert(toggle.getAttribute("aria-expanded") == "true" && toggle.textContent == "New-")
        assert(second.querySelector("button").getAttribute("aria-expanded") == "false")
        h.querySelectorAll("button")(1).asInstanceOf[dom.HTMLElement].click()
        assert(selected == "second")
      } finally other.unmount()
    }
  }
}
