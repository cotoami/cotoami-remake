package marubinotto.vdom

import org.scalatest.funsuite.AnyFunSuite
import org.scalajs.dom
import marubinotto.examples.Driver
import html.*

class LocalSpec extends AnyFunSuite {
  test("shared occurrence, moved pending work, new inputs and dead targets") {
    Environment { (root,h) =>
      val q = Driver[String](_ => ())
      val kind = Local.Kind[Int]()
      var init, views, steps = 0
      def counter(label: String) = kind({ init += 1; 0 },q.local) { (n,set) =>
        views += 1
        button(onClick := (_ => set(i => { steps += 1; i+1 })))(label,n)
      }
      val shared = counter("a")
      def pair(v: VNode, reverse: Boolean) = {
        val items = List("x","y").map(k => group(Some(k))(v))
        div()(if (reverse) items.reverse else items)
      }
      root.render(pair(shared,false))
      def click() = h.querySelector("button").asInstanceOf[dom.HTMLElement].click()
      click(); click()
      root.render(pair(counter("b"),true))
      q.drain()
      assert(h.textContent == "b0b2" && init == 2 && views == 6 && steps == 2)
      click(); root.unmount(); root.unmount()
      root.render(pair(shared,false)); q.drain()
      assert(h.textContent == "a0a0" && init == 4 && steps == 2)
    }
  }

  test("range edits, equal steps, slots and incompatible same-key kinds") {
    Environment { (root,h) =>
      val q = Driver[String](_ => ())
      val k = Local.Kind[Int]()
      var submit: Local.Submit[Int] = _ => fail()
      var builds = 0
      def item(id: Option[String]) = k(0,q.local,id) { (i,set) =>
        builds += 1
        submit = set
        i match {
          case 0 => VNode.Empty
          case 1 => VNode.Text("1")
          case 2 => span()("2")
          case _ => group()("3",span()("!"))
        }
      }
      def show(n: VNode) = root.render(div()("[",n,"]"))
      val id = Some("k")
      show(item(id))
      val first = h.firstChild.firstChild
      submit(identity); q.drain()
      assert(builds == 1)
      for (expected <- List("1","2","3!")) {
        submit(_ + 1); q.drain()
        assert(h.textContent == "[" + expected + "]")
        show(item(id))
        assert(h.textContent == "[" + expected + "]" && first == h.firstChild.firstChild)
      }
      submit(_ => fail())
      show(Local.Kind[String]()("new",q.local,id)((s,_) => span()(s)))
      submit(_ => fail()); q.drain()
      assert(h.textContent == "[new]")
      show(item(None)); submit(_ + 1); q.drain()
      root.render(div()("x","[",item(None),"]"))
      assert(h.textContent == "x[]")
    }
  }

  test("inner before outer commits once, outer before inner cancels, reopening resets") {
    Environment { (root,h) =>
      val q = Driver[String](_ => ())
      val k = Local.Kind[Boolean]()
      var outer, inner: Local.Submit[Boolean] = _ => fail()
      var calls = 0
      root.render(k(true,q.local) { (open,set) =>
        outer = set
        div()(Option.when(open)(k(false,q.local) { (on,flip) =>
          inner = flip
          span()(on.toString)
        }))
      })
      for (first <- List(true,false)) {
        def change() = inner(b => { calls += 1; !b })
        if (first) change()
        outer(!_)
        if (!first) change()
        q.drain()
        assert(h.textContent == "" && calls == 1)
        outer(!_); q.drain()
        assert(h.textContent == "false")
      }
    }
  }

  test("delivery and commit failures stop the fixture and allow teardown") {
    for (failure <- List("transition","keys","recursive","drain")) Environment { (root,h) =>
      val q = Driver[String](_ => fail())
      var submit: Local.Submit[Boolean] = _ => fail()
      root.render(Local.Kind[Boolean]()(false,q.local) { (bad,set) =>
        submit = set
        if (bad) div()(span(key := "x")(),span(key := "x")()) else span()("ok")
      })
      submit(_ => failure match {
        case "transition" => sys.error("transition")
        case "recursive" => root.unmount(); true
        case "drain" => q.drain(); true
        case _ => true
      })
      q.dispatch("pending")
      intercept[RuntimeException](q.drain())
      q.drain()
      root.unmount()
      assert(h.firstChild == null)
    }
  }

  test("seed 5005 tracks independent occurrence lifetimes across delayed delivery") {
    Environment { (root,h) =>
      val rand = new scala.util.Random(5005)
      val kinds = Vector.fill(2)(Local.Kind[Int]())
      val q = Driver[String](_ => fail())
      var live = 0
      val count = Controller.Kind[Unit,Unit] { (_,_,_) =>
        new Controller.Instance[Unit] {
          def mount(i: Unit) = live += 1
          def update(i: Unit) = ()
          def dispose() = live -= 1
        }
      }
      case class Expected(id: Int, kind: Int, lifetime: Int, n: Int)
      var model = Vector.empty[Expected]
      var pending = Vector.empty[Int]
      for (i <- 1 to 150) {
        if (model.nonEmpty) {
          val j = rand.nextInt(model.size)
          pending :+= model(j).lifetime
          h.querySelectorAll("button")(j).asInstanceOf[dom.HTMLElement].click()
        }
        val next = rand.shuffle(Vector(1,2,3,4)).take(rand.nextInt(5)).map { id =>
          val k = rand.nextInt(2)
          model.find(m => m.id == id && m.kind == k).getOrElse(Expected(id,k,i*10+id,0))
        }
        model = next
        root.render(div()(next.map(m => kinds(m.kind)(0,q.local,Some(m.id.toString)) {
          (n,set) => button(count.bind(())(_ => ()),onClick := (_ => set(_+1)))(m.id,"/",n,";")
        })))
        if (rand.nextBoolean()) {
          q.drain()
          model = model.map(m => m.copy(n = m.n + pending.count(_ == m.lifetime)))
          pending = Vector.empty
        }
        assert(h.textContent == model.map(m => s"${m.id}/${m.n};").mkString && live == model.size)
      }
      root.unmount(); q.drain()
      assert(live == 0)
    }
  }

  test("invalid initial output leaves no range or usable submitter") {
    Environment { (root,h) =>
      val q = Driver[String](_ => fail())
      var submit: Local.Submit[Int] = _ => fail()
      intercept[IllegalArgumentException] {
        root.render(Local.Kind[Int]()(0,q.local) { (_,set) =>
          submit = set
          group()(span(key := "dup")(),span(key := "dup")())
        })
      }
      submit(_ => fail())
      assert(h.firstChild == null && q.trace.isEmpty)
    }
  }
}
