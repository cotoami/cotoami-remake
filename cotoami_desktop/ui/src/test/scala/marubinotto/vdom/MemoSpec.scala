package marubinotto.vdom

import org.scalajs.dom
import org.scalatest.funsuite.AnyFunSuite
import html.*

class MemoSpec extends AnyFunSuite {
  test("an equal submission does not patch the local descendant") {
    Environment { (root, _) =>
      var calls = 0
      val local = Local.Kind[Int]()
      val view = Memo.Kind[Int](_ == _) { _ =>
        local(0, _ => ()) { (n, _) =>
          calls += 1
          button(onClick := (_ => ()))(n)
        }
      }
      root.render(view(1))
      root.render(view(1))
      assert(calls == 1)
    }
  }

  test("ranges follow key and kind, speculative inputs and failed builds never hit") {
    Environment { (root, host) =>
      var calls = 0
      def make() = Memo.Kind[Int]((a, b) => {
        require(b != -2)
        a == b
      }) { n =>
        calls += 1
        n match {
          case 0 => VNode.Empty
          case 1 => VNode.Text("A")
          case 2 => button()("B")
          case 3 => group()(button()("C"), "D")
          case _ => throw new IllegalArgumentException()
        }
      }
      val kind = make()
      val k = Some("item")
      def show(n: Int) = root.render(group()(span()("x"), kind(n, k)))
      show(0)
      show(1)
      show(2)
      val saved = host.querySelector("button")
      val discarded = kind(3, k)
      for (n <- Seq(-1, -1, -2)) {
        val trial = Root(dom.document.createElement("aside"))
        trial.render(kind(2, k))
        intercept[IllegalArgumentException](trial.render(kind(n, k)))
        intercept[IllegalArgumentException](trial.render(kind(2, k)))
        trial.unmount()
      }
      show(2)
      assert(calls == 8 && host.querySelector("button") == saved)
      root.render(group()(kind(2, k), span()("x")))
      assert(host.firstChild != null && host.querySelector("button") == saved)
      root.render(group()(discarded, span()("x")))
      assert(host.textContent == "CDx")
      val other = Root(dom.document.createElement("aside"))
      other.render(discarded)
      other.unmount()
      root.render(group()(make()(3, k)))
      root.render(group()(kind(3, Some("new"))))
      assert(calls == 12)
    }
  }

  test("hidden controllers resolve parts, update in postorder and dispose once") {
    Environment { (root, host) =>
      var trace = Vector.empty[String]
      val part = Controller.Part.input()
      val controller = Controller.Kind[String, Unit] { (_, parts, emit) =>
        new Controller.Instance[String] {
          def mount(input: String): Unit = update(input)
          def update(input: String): Unit = {
            if (input == "outer") assert(parts(part).get == host.querySelector("input"))
            trace :+= input
            emit(())
          }
          def dispose(): Unit = trace :+= "dispose"
        }
      }
      val inner = Memo.Kind[Int](_ == _) { n =>
        group()(input(part.bind), div(controller.bind("inner")(_ => trace :+= n.toString))())
      }
      def show(n: Int) = root.render(div(controller.bind("outer")(_ => ()))(inner(n)))
      show(1)
      trace = Vector.empty
      show(1)
      show(2)
      root.unmount()
      assert(trace == Vector("inner", "1", "outer", "inner", "2", "outer", "dispose", "dispose"))
    }
  }

  test("nested hits preserve a moved local target and reject work for a previous visit") {
    Environment { (root, host) =>
      val pending = scala.collection.mutable.Queue.empty[Local.Work]
      val local = Local.Kind[Int]()
      var calls = 0
      var transitions = 0
      var messages = Vector.empty[Int]
      val body = Memo.Kind[Int](_ == _) { destination =>
        calls += 1
        local(0, w => pending.enqueue(w)) { (n, change) =>
          button(onClick := { _ =>
            messages :+= destination
            change { current => transitions += 1; current + 1 }
          })(n)
        }
      }
      val articleView = Memo.Kind[(Int, Int)](_ == _) { (version, destination) =>
        article(attr("data-version") := version.toString)(body(destination))
      }
      def show(version: Int, destination: Int, moved: Boolean = true): Unit = {
        val row = articleView((version, destination), Some("row"))
        val other = span(key := "other")()
        root.render(if (moved) div()(other, row) else div()(row, other))
      }
      def current = host.querySelector("button").asInstanceOf[dom.HTMLElement]
      show(1, 1, false)
      val first = current
      first.focus()
      first.click()
      pending.dequeue().run()
      show(1, 1)
      show(1, 1)
      show(2, 1)
      assert(calls == 1 && current.textContent == "1")
      show(2, 2)
      assert(calls == 2 && current == first && dom.document.activeElement == first)
      first.click()
      root.render(div()())
      show(2, 2)
      pending.dequeue().run()
      assert(transitions == 1 && current != first && current.textContent == "0")
      assert(messages == Vector(1, 2))
    }
  }
}
