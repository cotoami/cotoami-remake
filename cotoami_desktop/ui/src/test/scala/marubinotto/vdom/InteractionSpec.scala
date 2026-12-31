package marubinotto.vdom

import marubinotto.examples.{Driver, MapSession}
import org.scalajs.dom
import org.scalatest.funsuite.AnyFunSuite
import html.*
import MapSession.*

class InteractionSpec extends AnyFunSuite {
  test("selection transitions preserve UTF-16 ranges and clamp partial outdents") {
    import marubinotto.examples.Editing.Selection
    val original = Selection("- 日本😀",2,6)
    val indented = original.transform(false,false)
    assert(indented == Selection("  - 日本😀",4,8))
    assert(indented.transform(false,true) == original)
    assert(original.transform(true,false) == Selection("- \n- ",5,5))
    assert(Selection("x\n a",2,4).transform(false,true) == Selection("x\na",2,3))
    assert(Selection("\n",0,0).transform(true,false) == Selection("\n\n",1,1))
  }

  private class MapDouble extends Resource {
    var ready, fail: () => Unit = () => ()
    var event: String => Unit = _ => ()
    var log = Vector.empty[String]
    def listen(r: () => Unit, f: () => Unit, e: String => Unit): Unit = {
      ready = r
      fail = f
      event = e
    }
    def perform(name: String, arg: String): Unit = log :+= name + arg
    def remove(): Unit = log :+= "remove"
  }
  private val initial = Props(1,"A","B","m","x")

  test("local refresh, root replacement, delayed setup, callback swap and disposal") {
    Environment { (root,host) =>
      var attempts = Vector.empty[Resource => Unit]
      val kind = MapSession.kind { (_,create,_) => attempts :+= create }
      val local = Local.Kind[Boolean]()
      var delivered = Vector.empty[String]
      val q = Driver[String](s => delivered :+= s)
      def show(p: Props, owner: String): Unit = root.render(
        local(false,q.local) { (open,set) =>
          group()(button(onClick := (_ => set(!_)))(open.toString),
            div(kind.bind(p)(s => q.dispatch(owner + s)))())
        })
      show(initial,"1")
      val old = MapDouble()
      val current = MapDouble()
      show(initial.copy(generation=2),"2")
      attempts(1)(current)
      attempts(0)(old)
      assert(old.log == Vector("remove"))
      val latest = initial.copy(generation=2,camera="C",applyCamera=1,fit=1,refresh=2,updateMarker=1)
      show(latest,"3")
      current.ready()
      host.querySelector("button").asInstanceOf[dom.HTMLElement].click()
      q.drain()
      assert(current.log == Vector("fitB","markersm","focusx"))
      show(latest.copy(camera="D",applyCamera=2,updateMarker=2,close=1),"4")
      assert(current.log.takeRight(3) == Vector("cameraD","updatem","close"))
      current.event("click")
      root.render(VNode.Empty)
      current.event("late")
      current.ready()
      current.fail()
      q.drain()
      assert(delivered == Vector("4click"))
      assert(current.log.count(_ == "remove") == 1)
    }
  }

  test("independent roots, failed setup and same-key reopen") {
    Environment { (root,_) =>
      val other = Root(dom.document.createElement("div"))
      var maps = Vector.empty[MapDouble]
      val kind = MapSession.kind { (_,create,_) =>
        val map = MapDouble()
        maps :+= map
        create(map)
      }
      var events = Vector.empty[String]
      def view = div(key := "same",kind.bind(initial)(s => events :+= s))()
      try {
        root.render(view)
        other.render(view)
        maps.head.fail()
        root.render(view)
        assert(maps.size == 2 && events == Vector("failed"))
        root.render(VNode.Empty)
        root.render(view)
        maps.head.ready()
        maps(1).ready()
        maps.last.ready()
        assert(maps.head.log == Vector("remove"))
        assert(maps(1).log == maps.last.log && maps.last.log.size == 3)
      } finally other.unmount()
    }
  }
}
