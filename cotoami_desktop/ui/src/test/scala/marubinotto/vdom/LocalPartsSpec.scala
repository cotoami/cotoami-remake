package marubinotto.vdom

import org.scalajs.dom
import scala.scalajs.js
import org.scalatest.funsuite.AnyFunSuite
import marubinotto.examples.Driver
import html.*

class LocalPartsSpec extends AnyFunSuite {
  test("parts cross the boundary, local updates stop at the ancestor chain") {
    Environment { (root,h) =>
      val q = Driver[String](_ => fail())
      val other = Root(dom.document.createElement("div"))
      val part = Controller.Part.input()
      val stable = Controller.Part.div()
      var log = Vector.empty[String]
      var active = 0
      var old = Option.empty[dom.html.Input]
      var stale = () => ()
      var registrations = 0
      var reads = 0
      val observer = Controller.Kind[String,Unit] { (el,parts,_) =>
        new Controller.Instance[String] {
          var watched = Option.empty[dom.html.Input]
          var name = ""
          private var disconnect = () => ()
          private def watch(node: dom.html.Input): Unit = {
            assert(registrations == 0)
            registrations += 1
            def measure(): Unit = if (watched.contains(node)) reads += 1
            val listener: js.Function1[dom.Event,Unit] = _ => measure()
            node.addEventListener("input",listener)
            disconnect = () => {
              registrations -= 1
              node.removeEventListener("input",listener)
              stale = () => measure()
              disconnect = () => ()
            }
          }
          def mount(s: String) = { active += 1; update(s) }
          def update(s: String): Unit = {
            name = s
            val next = parts(part)
            if (s == "outer") {
              assert(parts(stable).exists(el.contains(_)))
              if (next != watched) {
                disconnect()
                watched = next
                next.foreach(watch)
              }
              old = next
            }
            log :+= s + next.fold("-")(_.value)
          }
          def dispose(): Unit = {
            assert(el.parentNode != null)
            if (name == "inner") assert(parts(part).exists(_.value == "nested"))
            disconnect()
            watched = None
            active -= 1
          }
        }
      }
      def bind(s: String) = observer.bind(s)(_ => ())
      var submit: Local.Submit[Int] = _ => fail()
      val node = Local.Kind[Int]()(0,q.local) { (n,set) =>
        submit = set
        val field = input(key := (if (n < 3) "a" else "b"),part.bind,value := n.toString)
        val nested = div(key := "inner",bind("inner"))(input(part.bind,value := "nested"))
        group()(if (n == 0) Nil else if (n == 2) List(nested,field) else List(field,nested))
      }
      val tree = div()(div(bind("outer"))(group()(node),div(stable.bind)()),div(bind("side"))())
      try {
        other.render(div(bind("other"))())
        root.render(tree)
        assert(log == Vector("other-","outer-","side-"))
        for (n <- List(1,2,3,0,1)) {
          val before = old
          log = Vector.empty
          val previousReads = reads
          submit(_ => n); q.drain(); stale()
          def fire(node: dom.html.Input): Unit = {
            val event = js.Dynamic.newInstance(js.Dynamic.global.window.Event)("input")
            node.dispatchEvent(event.asInstanceOf[dom.Event])
          }
          before.filterNot(old.contains).foreach(fire)
          assert(reads == previousReads && registrations == old.size)
          old.foreach(fire)
          assert(reads == previousReads + old.size)
          val expected = if (n == 0) Vector("outer-") else Vector("innernested","outer"+n)
          assert(log == expected)
          if (n == 2) assert(before == old && h.querySelector("input").asInstanceOf[dom.html.Input].value == "nested")
          if (n == 3) assert(before != old)
          log = Vector.empty
          root.render(tree)
          assert(log == expected :+ "side-")
        }
      } finally { other.unmount(); root.unmount() }
      assert(active == 0 && registrations == 0)
    }
  }

  test("first and last controller, duplicate part across a local boundary") {
    Environment { (root,_) =>
      val q = Driver[String](_ => fail())
      var active = 0
      val c = Controller.Kind[Unit,Unit] { (_,_,_) =>
        new Controller.Instance[Unit] {
          def mount(i: Unit) = active += 1
          def update(i: Unit) = ()
          def dispose() = active -= 1
        }
      }
      val p = Controller.Part.div()
      var submit: Local.Submit[Boolean] = _ => fail()
      val node = Local.Kind[Boolean]()(false,q.local) { (show,set) =>
        submit = set
        group()(Option.when(show)(div(p.bind,c.bind(())(_ => ()))()))
      }
      val standalone = Local.Kind[Boolean]()(false,q.local) { (show,set) =>
        submit = set
        group()(Option.when(show)(div(c.bind(())(_ => ()))()))
      }
      root.render(standalone)
      for (i <- 1 to 20) {
        submit(!_); q.drain()
        assert(active == i % 2)
        root.render(standalone)
        assert(active == i % 2)
      }
      root.render(div(c.bind(())(_ => ()))(node,div(p.bind)()))
      submit(!_)
      intercept[IllegalArgumentException](q.drain())
      root.unmount()
      assert(active == 0)
    }
  }
}
