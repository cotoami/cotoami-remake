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

  test("same reference skips only without commands, completion follows subscriptions") {
    Environment { (root,_) =>
      case class Message(next: Object, command: Boolean)
      var current = new Object
      var log = Vector.empty[String]
      var complete = () => ()
      lazy val q: Driver[Message] = Driver { m =>
        if ((m.next ne current) || m.command) {
          current = m.next
          log :+= "store"
          root.render(span()("view"))
          log :+= "commit"
          if (m.command) {
            log :+= "start"
            complete = () => q.dispatch(Message(m.next,false))
          }
        }
        log :+= "subs"
      }
      q.dispatch(Message(current,false))
      q.dispatch(Message(current,true))
      q.drain()
      assert(log == Vector("subs","store","commit","start","subs"))
      complete()
      assert(log.length == 5)
      q.drain()
      assert(log.takeRight(2) == Vector("subs","subs"))
    }
  }

  test("both step types finish before controller messages are consumed") {
    Environment { (root,_) =>
      var log = Vector.empty[String]
      var set: Local.Submit[Int] = _ => fail()
      val kind = Controller.Kind[Int,String] { (_,_,send) =>
        new Controller.Instance[Int] {
          def emit(name: String): Unit = {
            send(name+"1"); send(name+"2")
          }
          def mount(i: Int) = emit("mount")
          def update(i: Int) = emit("update")
          def dispose() = emit("dispose")
        }
      }
      lazy val q: Driver[String] = Driver {
        case "render" => root.render(tree); log :+= "returned"
        case event => log :+= event
      }
      lazy val tree: VNode = Local.Kind[Int]()(0,q.local) { (i,submit) =>
        set = submit
        group()(Option.when(i < 2)(div(kind.bind(i)(q.dispatch))()))
      }
      q.dispatch("render"); q.dispatch("render"); q.drain()
      assert(log == Vector("returned","returned","mount1","mount2","update1","update2"))
      log = Vector.empty
      set(_ => 1); set(_ => 2); set(_ => 0); q.drain()
      assert(log == Vector("update1","update2","dispose1","dispose2","mount1","mount2"))
      assert(q.trace.takeRight(9).take(3) == Vector("-local","+mount1","+mount2"))
    }
  }
}
