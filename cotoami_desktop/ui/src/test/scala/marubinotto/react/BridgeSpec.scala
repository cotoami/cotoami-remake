package marubinotto.react

import org.scalajs.dom
import scala.scalajs.js
import marubinotto.examples.Widgets.*

class BridgeSpec extends ReactMount {
  test("requests survive ordinary commits and replay per React lifetime") {
    mounted { (root, host) =>
      val proto = js.Dynamic.global.window.HTMLElement.prototype
      var seen = Vector.empty[String]
      val scroll: js.ThisFunction1[dom.Element, Boolean, Unit] = (el, align) => {
        assert(host.contains(el) && !align)
        seen :+= el.parentNode.textContent
      }
      proto.scrollIntoView = scroll
      def show(k: String, n: Int, text: String) = Flush(() =>
        root.render(Bridge(messages(text, n)).withKey(k)))
      try {
        show("a", 1, "first")
        show("a", 1, "ignored")
        show("a", 2, "new")
        show("b", 2, "again")
        Flush(() => root.render(html.div()()))
        show("b", 2, "back")
        assert(seen == Vector("first","new","again","back"))
      } finally js.Dynamic.global.Reflect.deleteProperty(proto, "scrollIntoView")
    }
  }

  test("drag follows a keyed move and latest inputs with balanced document listeners") {
    mounted { (root, host) =>
      import marubinotto.vdom.html as v
      val doc = dom.document.asInstanceOf[js.Dynamic]
      var added, removed = Vector.empty[(String, js.Any)]
      def track(name: String, add: Boolean): Unit = {
        val original = doc.selectDynamic(name)
        val wrap: js.Function2[String,js.Any,Unit] = (t, f) => {
          if (t == "mousemove" || t == "mouseup") {
            if (add) added :+= t -> f else removed :+= t -> f
          }
          original.call(doc,t,f)
          ()
        }
        doc.updateDynamic(name)(wrap)
      }
      track("addEventListener",true)
      track("removeEventListener",false)
      var seen = Vector.empty[Int]
      def show(p: Pane, sign: Int) = {
        val split = pane(p)(n => seen :+= sign*n)
        val other = v.span(v.key := "other")()
        Flush(() => root.render(Bridge(v.div()(
          if (sign > 0) Seq(split,other) else Seq(other,split)))))
      }
      def fire(target: dom.EventTarget, name: String, x: Int) = {
        val event = js.Dynamic.newInstance(js.Dynamic.global.window.MouseEvent)(
          name, js.Dynamic.literal(clientX=x,clientY=x,bubbles=true))
        target.dispatchEvent(event.asInstanceOf[dom.Event])
      }
      try {
        val p = Pane(100)
        show(p,1)
        val bar = host.querySelector("button")
        val primary = bar.parentNode.asInstanceOf[dom.HTMLElement]
        fire(bar,"mousedown",10)
        show(p.copy(reverse=true),-1)
        fire(dom.document,"mousemove",15)
        assert(seen == Vector(-95) && added.size == 2 && removed.isEmpty)
        fire(dom.document,"mouseup",15)
        assert(removed == added)
        show(p.copy(vertical=true),1)
        assert(primary.style.width == "" && primary.style.height == "95px")
        assert(primary.style.color == "red")
        fire(bar,"mousedown",1)
        show(Pane(80,vertical=true),1)
        fire(dom.document,"mousemove",4)
        assert(seen.last == 83)
        show(p.copy(enabled=false),1)
        fire(bar,"mousedown",2)
        assert(added.size == 4 && removed == added)
        show(p,1)
        fire(bar,"mousedown",1)
        Flush(() => root.render(html.div()()))
        assert(added.size == 6 && removed == added)
        added.foreach(_._2.asInstanceOf[js.Function1[js.Any,Unit]](js.Dynamic.literal(clientX=42)))
        assert(seen == Vector(-95,83))
      } finally {
        js.Dynamic.global.Reflect.deleteProperty(doc,"addEventListener")
        js.Dynamic.global.Reflect.deleteProperty(doc,"removeEventListener")
      }
    }
  }

  test("viewport generation, queued room offsets and attached React cleanup") {
    mounted { (root, host) =>
      val win = js.Dynamic.global.window
      var callbacks = Vector.empty[js.Function0[Unit]]
      var observed, disconnected = 0
      class Fake(cb: js.Function0[Unit]) extends js.Object {
        callbacks :+= cb
        def observe(el: dom.Element): Unit = {
          assert(host.contains(el))
          observed += 1
        }
        def disconnect(): Unit = disconnected += 1
      }
      win.ResizeObserver = js.constructorOf[Fake]
      val queue = scala.collection.mutable.Queue.empty[(String,Reading)]
      def show(a: Area, handler: String) = Flush(() =>
        root.render(Bridge(area(a) { event =>
          assert(host.querySelector("[data-room]").getAttribute("data-room") == a.id)
          queue.enqueue(handler -> event)
        })))
      def viewport = host.querySelector("[data-view]").asInstanceOf[dom.HTMLElement]
      def scroll(el: dom.Element) = el.dispatchEvent(
        js.Dynamic.newInstance(win.Event)("scroll").asInstanceOf[dom.Event])
      try {
        val a = Area("A",12)
        show(a,"old")
        val old = viewport
        assert(old.scrollTop == 12 && queue.last._2.top == 12)
        js.Dynamic.global.Object.defineProperty(old,"scrollHeight",js.Dynamic.literal(value=80))
        old.scrollTop = 35
        show(a,"new")
        assert(old.scrollTop == 35)
        scroll(old)
        assert(queue.last == ("new" -> Reading("A",35,false,"scroll")))
        show(a.copy(threshold = 50),"new")
        callbacks.head()
        assert(queue.last == ("new" -> Reading("A",35,true,"resize")))
        scroll(old)
        assert(queue.last == ("new" -> Reading("A",35,true,"scroll")))
        assert(observed == 2 && disconnected == 0)
        show(a.copy(version = None),"new")
        assert(viewport == null && disconnected == 1)
        show(a.copy(version = Some("2")),"new")
        assert(viewport != old && observed == 4)
        show(a.copy(version = Some("2"), offset = 22),"latest")
        assert(viewport.scrollTop == 22)
        viewport.scrollTop = 91
        queue.clear()
        callbacks.head()
        scroll(old)
        assert(queue.isEmpty)
        show(Area("B",17),"B")
        assert(viewport.scrollTop == 17)
        callbacks(1)()
        val saved = queue.dequeue()
        assert(saved == ("latest" -> Reading("A",91,true,"final")))
        assert(queue.forall(_._2.id == "B"))
        show(a.copy(offset = saved._2.top),"return")
        assert(viewport.scrollTop == 91)
        queue.clear()
        Flush(() => root.render(html.div()()))
        callbacks.foreach(_())
        assert(queue.toList == List("return" -> Reading("A",91,true,"final")))
        assert(disconnected == 4 && observed == 8)
      } finally js.Dynamic.global.Reflect.deleteProperty(win,"ResizeObserver")
    }
  }

  test("React drains nested mount, update and cleanup messages outside flush") {
    mounted { (root, host) =>
      import marubinotto.vdom.{Controller, html as v}
      val pending = scala.collection.mutable.Queue.empty[String]
      var committing = false
      val kind = Controller.Kind[Int,String] { (el, _, send) =>
        new Controller.Instance[Int] {
          def mount(n: Int) = send("mounted")
          def update(n: Int) = send("updated")
          def dispose() = {
            assert(host.contains(el))
            send("removed")
          }
        }
      }
      def commit(n: Int): Unit = {
        assert(!committing)
        committing = true
        try Flush(() => {
          if (n == 2) root.render(html.div()())
          else root.render(Bridge(v.div(kind.bind(n) { message =>
            assert(committing)
            pending.enqueue(message)
          })()))
        })
        finally committing = false
      }
      commit(0)
      var processed = Vector.empty[String]
      while (pending.nonEmpty && processed.size < 3) {
        processed :+= pending.dequeue()
        if (processed.size < 3) commit(processed.size)
      }
      assert(processed == Vector("mounted","updated","removed") && pending.isEmpty)
    }
  }
}
