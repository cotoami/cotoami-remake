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
}
