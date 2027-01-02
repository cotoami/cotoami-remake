package marubinotto.react

import marubinotto.components.{MapLibre, SplitPane}
import marubinotto.libs.geomap.maplibre.LngLat
import org.scalajs.dom
import scala.scalajs.js

class PaneLifetimeSpec extends ReactMount {
  test("batched moves accumulate and removal cancels a second drag") {
    mounted { (root, host) =>
      var sizes = List.empty[Int]
      var saved = List.empty[Int]
      Flush(() => root.render(SplitPane(
        vertical = true, initialPrimarySize = 100,
        onResizing = Some(n => sizes ::= n),
        onPrimarySizeChanged = Some(n => saved ::= n),
        primary = SplitPane.Primary.Props()(),
        secondary = SplitPane.Secondary.Props()()
      )))
      val pane = host.querySelector(".split-pane")
      js.Dynamic.global.Object.defineProperty(pane, "clientWidth", js.Dynamic.literal(value = 400))
      def mouse(name: String, x: Int): Unit = {
        val event = js.Dynamic.newInstance(js.Dynamic.global.window.MouseEvent)(
          name, js.Dynamic.literal(bubbles = true, clientX = x)
        ).asInstanceOf[dom.Event]
        val target = if (name == "mousedown") pane.querySelector(".separator") else pane
        target.dispatchEvent(event)
      }
      Flush(() => {
        mouse("mousedown", 20)
        mouse("mousemove", 40)
        mouse("mousemove", 70)
        mouse("mouseup", 70)
      })
      assert(saved == List(150) && sizes == List(150, 120))
      Flush(() => mouse("mousedown", 70))
      Flush(() => root.render(html.div()()))
      for (name <- List("mousemove", "mouseup"))
        dom.document.dispatchEvent(js.Dynamic.newInstance(js.Dynamic.global.window.MouseEvent)(
          name, js.Dynamic.literal(clientX = 90)
        ).asInstanceOf[dom.Event])
      assert(saved == List(150) && sizes == List(150, 120))
    }
  }

  for (virtual <- Seq(false, true))
    test(s"map uses latest style and cancels replaced hosts before WebGL, virtual=$virtual") {
      mounted { (root, host) =>
        val global = js.Dynamic.global.globalThis
        val timer = global.setTimeout
        val cancel = global.clearTimeout
        var pending = scala.collection.immutable.Map.empty[Int, js.Function0[Unit]]
        var serial = 0
        var seen = ""
        def show(id: String, style: String) = Flush(() => {
          val props = MapLibre.Props(
            id, center = new LngLat(0, 0), zoom = 3,
            style = () => { seen = style; throw new IllegalStateException("before WebGL") }
          )
          root.render(if (virtual) VDomHost("geomap-shell", MapLibre.view(props))
            else MapLibre.component(props))
        })
        try {
          global.setTimeout = ((cb: js.Function0[Unit], ms: Int) => {
            assert(ms == 10)
            serial += 1
            pending += serial -> cb
            serial
          }): js.Function2[js.Function0[Unit], Int, Int]
          global.clearTimeout = ((id: Int) => pending -= id): js.Function1[Int, Unit]
          show("first", "a")
          val stale = pending.values.head
          show("second", "b")
          stale()
          assert(seen.isEmpty && pending.size == 1)
          val section = host.querySelector("section")
          show("second", "c")
          assert(section == host.querySelector("section") && serial == 2)
          intercept[IllegalStateException](pending.values.head())
          assert(seen == "c")
          pending = Map.empty
          show("third", "d")
          Flush(() => root.render(html.div()()))
          assert(pending.isEmpty)
        } finally {
          global.setTimeout = timer
          global.clearTimeout = cancel
        }
      }
    }
}
