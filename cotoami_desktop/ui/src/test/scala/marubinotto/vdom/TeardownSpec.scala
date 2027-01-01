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

  test("failed allocator loses its sender and parts without inventing a handle") {
    Environment { (r, host) =>
      var late = false
      var saved: Unit => Unit = _ => ()
      var scope = Option.empty[Parts]
      val part = Part.input()
      val kind = Kind[Unit,Unit] { (_,parts,send) =>
        scope = Some(parts)
        saved = send
        sys.error("allocate")
      }
      val error = intercept[RuntimeException] {
        r.render(div(kind.bind(())(_ => late = true))(input(part.bind)))
      }
      assert(error.getMessage == "allocate" && scope.get(part).nonEmpty)
      saved(())
      r.unmount()
      saved(())
      assert(!late && scope.get(part).isEmpty && host.firstChild == null)
    }
  }

  test("a failed DOM removal cannot reactivate listeners or repeat cleanup") {
    import scala.scalajs.js
    Environment { (r, host) =>
      var calls = 0
      var late = false
      r.render(group()(button(onClick := (_ => late = true),
        onDoubleClick := (_ => late = true))("saved"), span()("other")))
      val saved = host.querySelector("button").asInstanceOf[dom.HTMLElement]
      val el = saved.asInstanceOf[js.Dynamic]
      val parent = host.asInstanceOf[js.Dynamic]
      val original = parent.removeChild
      el.removeEventListener = ((_: String, _: js.Any) => {
        calls += 1
        sys.error("listener")
      }): js.Function2[String,js.Any,Unit]
      parent.removeChild = ((child: dom.Node) => {
        if (child eq saved) { calls += 1; sys.error("detach") }
        original.call(parent,child)
      }): js.Function1[dom.Node,js.Dynamic]
      try {
        val first = intercept[RuntimeException](r.unmount())
        assert(first.getMessage == "listener")
        assert(first.getSuppressed.map(_.getMessage).toList == List("listener", "detach"))
        assert(host.childNodes.length == 1 && host.firstChild == saved)
        r.unmount()
        saved.click()
        val dbl = js.Dynamic.newInstance(js.Dynamic.global.window.Event)("dblclick")
        saved.dispatchEvent(dbl.asInstanceOf[dom.Event])
        assert(calls == 3 && !late)
      } finally {
        parent.removeChild = original
        if (host.contains(saved)) host.removeChild(saved)
      }
    }
  }
}
