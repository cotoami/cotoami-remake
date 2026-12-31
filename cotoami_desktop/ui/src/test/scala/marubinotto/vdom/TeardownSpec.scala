package marubinotto.vdom

import org.scalatest.funsuite.AnyFunSuite
import org.scalajs.dom
import Controller.*
import html.*

class TeardownSpec extends AnyFunSuite {
  for (mode <- List("unmount","remove","replace","update","mount")) {
    test(s"connected cleanup continues after $mode failure") {
      Environment { (r, host) =>
        val aside = dom.document.createElement("aside")
        val other = Root(aside)
        other.render(span()("live"))
        var calls = Vector.empty[String]
        var live = 0
        var late = 0
        var stale: Unit => Unit = _ => ()
        var submit: Local.Submit[Int] = _ => ()
        val part = Part.input()
        var scopes = List.empty[Parts]
        def binding(id: String) = Kind[Unit,Unit] { (el, parts, send) =>
          live += 1
          scopes ::= parts
          if (id == "a") stale = send
          new Instance[Unit] {
            def mount(u: Unit) = if (mode == "mount" && id == "p") sys.error(mode)
            def update(u: Unit) = if (mode == "update") sys.error(mode)
            def dispose(): Unit = {
              assert(host.contains(el))
              calls :+= id
              live -= 1
              if (id != "p") sys.error(id)
            }
          }
        }.bind(())(_ => late += 1)
        val a = binding("a")
        val b = binding("b")
        val p = binding("p")
        val local = Local.Kind[Int]()
        def tree(first: Mod) = div(p)(group(Some("key"))(
          div(first)(input(part.bind), local(0,_ => late += 1) { (_,s) =>
            submit = s
            button(onClick := (_ => late += 1))("click")
          }), span(b)()))
        if (mode != "mount") r.render(tree(a))
        val saved = host.querySelector("button")
        val error = intercept[RuntimeException] {
          mode match {
            case "unmount" => r.unmount()
            case "remove" => r.render(VNode.Empty)
            case "replace" => r.render(tree(binding("x")))
            case _ => r.render(tree(a))
          }
        }
        val retained = if (saved != null) saved else host.querySelector("button")
        r.unmount()
        r.unmount()
        assert(calls == Vector("a","b","p"))
        assert(live == 0 && scopes.forall(_(part).isEmpty))
        assert(host.childNodes.length == 0 && aside.textContent == "live")
        stale(())
        submit(_ + 1)
        if (retained != null) retained.asInstanceOf[dom.HTMLElement].click()
        assert(late == 0)
        val errors = error.getMessage +: error.getSuppressed.toList.map(_.getMessage)
        assert(errors == (if (Set("update","mount")(mode)) List(mode,"a","b") else List("a","b")))
        other.unmount()
      }
    }
  }

  test("failed deferred sibling disconnects an unpublished local target") {
    Environment { (r, host) =>
      var late = false
      var submit: Local.Submit[Int] = _ => ()
      val first = Local.Kind[Int]()(0,_ => late = true) { (_,s) => submit = s; span()() }
      val bad = Memo.Kind[Int](_ == _)(_ => sys.error("build"))
      intercept[RuntimeException](r.render(group()(first,bad(1))))
      r.unmount()
      submit(_ + 1)
      assert(!late && host.childNodes.length == 0)
    }
  }
}
