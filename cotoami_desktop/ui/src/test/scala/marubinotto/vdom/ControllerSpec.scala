package marubinotto.vdom

import org.scalatest.funsuite.AnyFunSuite
import org.scalajs.dom
import html.*
import Controller.*

class ControllerSpec extends AnyFunSuite {
  test("layout readers see preceding siblings before patch and stop on disposal") {
    Environment { (r, host) =>
      var trace = Vector.empty[String]
      val kind = Kind[Unit, Unit] { (_, _, _) =>
        new Instance[Unit] with LayoutReader {
          def mount(input: Unit): Unit = ()
          def beforePatch(): Unit = trace :+= "before:" + host.textContent
          def update(input: Unit): Unit = trace :+= "after:" + host.textContent
          def dispose(): Unit = trace :+= "dispose"
        }
      }
      def tree(label: String) = div()(span()(label), div(kind.bind(())(_ => ()))())
      r.render(tree("old"))
      r.render(tree("new"))
      r.render(VNode.Empty)
      r.render(tree("again"))
      r.unmount()
      r.render(VNode.Empty)
      assert(trace == Vector("before:old", "after:new", "before:new", "dispose", "dispose"))
    }
  }

  test("terminal cleanup releases the host even when a controller throws") {
    Environment { (r, host) =>
      val error = new IllegalStateException("cleanup failed")
      val broken = Kind[Unit, Unit] { (_, _, _) =>
        new Instance[Unit] {
          def mount(u: Unit) = ()
          def update(u: Unit) = ()
          def dispose(): Unit = throw error
        }
      }
      r.render(div(broken.bind(())(_ => ()))("mounted"))
      assert(intercept[IllegalStateException](r.close()) eq error)
      assert(!host.hasChildNodes())
      r.close()
      assert(intercept[IllegalArgumentException](r.render(VNode.Empty)).getMessage.contains("Closed root"))
    }
  }

  test("attached postorder, FIFO delivery and retained hosts") {
    Environment { (r, host) =>
      val q = scala.collection.mutable.Queue.empty[String]
      var ids = 0
      var trace = Vector.empty[String]
      var stale = () => ()
      val kind = Kind[Int, String] { (el, _, send) =>
        ids += 1
        val id = ids
        new Instance[Int] {
          def report(s: String): Unit = {
            assert(dom.document.body.contains(el))
            send(s"$id$s:" + el.parentNode.textContent)
            stale = () => send("late")
          }
          def mount(i: Int) = report("m" + i)
          def update(i: Int) = report("u" + i)
          def dispose() = report("d")
        }
      }
      def bind(n: Int) = kind.bind(n)(s => q.enqueue(s"$n/$s"))
      def step(node: VNode): Unit = {
        trace :+= "transition"
        r.render(node)
        trace ++= Vector("sub", "cmd")
        while (q.nonEmpty) trace :+= q.dequeue()
      }
      val shared = bind(1)
      def a(m: Mod) = group(Some("a"))(span(m)("A"))
      def b(m: Mod) = span(key := "b", m)("B")
      step(div(shared)(a(shared), b(shared)))
      assert(trace == Vector("transition","sub","cmd","1/1m1:AB","1/2m1:AB","1/3m1:AB"))
      val first = host.querySelector("span")
      step(div(bind(2))(b(bind(2)), a(bind(2))))
      assert(trace.takeRight(3) == Vector("2/2u2:BA","2/1u2:BA","2/3u2:BA"))
      assert(host.querySelectorAll("span")(1) eq first)
      step(div(bind(3))(button(key := "b")("C"), a(bind(3)), "D"))
      assert(trace.takeRight(3) == Vector("2/2d:BA","3/1u3:CAD","3/3u3:CAD"))
      r.unmount()
      r.unmount()
      stale()
      assert(q.toList == List("3/1d:CAD","3/3d:CAD"))
      r.render(span(shared)("Y"))
      assert(ids == 4)
    }
  }

  test("kind changes release writes before takeover and keep children") {
    Environment { (r, host) =>
      def owner[I] = Kind[I,Unit] { (el, _, _) =>
        new Instance[I] {
          def mount(i: I) = {
            assert(el.style.width == "")
            assert(el.querySelector("input").asInstanceOf[dom.html.Input].value == "ready")
            el.style.width = "5px"
          }
          def update(i: I) = fail("unexpected update")
          def dispose() = el.style.width = ""
        }
      }
      def view(mod: Mod) = div(mod)(input(value := "ready"))
      r.render(view(identity))
      val child = host.querySelector("input")
      r.render(view(owner[Int].bind(1)(_ => ())))
      r.render(view(owner[String].bind("x")(_ => ())))
      r.render(view(identity))
      assert(child eq host.querySelector("input"))
      assert(host.firstElementChild.asInstanceOf[dom.HTMLElement].style.width == "")
    }
  }

  test("child sees later live form values and cannot recursively commit") {
    Environment { (r, host) =>
      var reads = Vector.empty[String]
      val reader = Kind[Unit,Unit] { (_, _, _) =>
        new Instance[Unit] {
          def mount(u: Unit) = update(u)
          def update(u: Unit): Unit = {
            reads :+= host.querySelector("input").asInstanceOf[dom.html.Input].value
            intercept[IllegalArgumentException](r.render(VNode.Empty))
            intercept[IllegalArgumentException](r.unmount())
            intercept[IllegalArgumentException](r.close())
          }
          def dispose() = ()
        }
      }
      def show(s: String) = r.render(div()(
        group()(span(reader.bind(())(_ => ()))()), input(value := s)))
      show("one")
      show("two")
      assert(reads == Vector("one","two"))
    }
  }
}
