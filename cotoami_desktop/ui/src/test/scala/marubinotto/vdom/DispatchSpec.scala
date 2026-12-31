package marubinotto.vdom

import org.scalajs.dom
import org.scalatest.funsuite.AnyFunSuite
import marubinotto.examples.Driver
import html.*

class DispatchSpec extends AnyFunSuite {
  for (localFirst <- List(true,false)) test(s"one click, local first = $localFirst") {
    Environment { (root,h) =>
      var model = 0
      val k = Local.Kind[Boolean]()
      var trace = Vector.empty[String]
      def log(s: String): Unit = trace :+= s
      lazy val q: Driver[String] = Driver {
        case "remove" | "same" =>
          model = 1
          log("store"); log("app view")
          root.render(div()("removed"))
          log("commit"); log("start"); log("subs")
        case event => log(event)
      }
      var late: String => Unit = _ => fail()
      val kind = Controller.Kind[Boolean,String] { (_,_,send) =>
        late = send
        new Controller.Instance[Boolean] {
          def emit(s: String): Unit = { log(s); send(s+"1"); send(s+"2") }
          def mount(b: Boolean) = emit("mount")
          def update(b: Boolean) = emit("update")
          def dispose() = emit("dispose")
        }
      }
      root.render(k(false,q.local) { (b,set) =>
        log("view "+b)
        button(kind.bind(b)(q.dispatch),onClick := (_ => {
          def flip() = set(x => { log("step"); !x })
          if (localFirst) flip()
          q.dispatch("remove")
          if (!localFirst) flip()
        }))("open")
      })
      q.drain()
      assert(trace == Vector("view false","mount","mount1","mount2"))
      trace = Vector.empty
      h.querySelector("button").asInstanceOf[dom.HTMLElement].click()
      assert(trace.isEmpty && model == 0)
      q.drain()
      late("late"); q.drain()
      val before = if (localFirst) Vector("step","view true","update") else Vector.empty
      val after = if (localFirst) Vector("update1","update2") else Vector.empty
      assert(trace == before ++ Vector("store","app view","dispose","commit","start","subs") ++
        after ++ Vector("dispose1","dispose2"))
      trace = Vector.empty
      q.dispatch("same"); q.drain()
      assert(trace == Vector("store","app view","commit","start","subs"))
    }
  }
}
