package cotoami.subparts

import org.scalajs.dom
import scala.scalajs.js
import marubinotto.components.SplitPane
import marubinotto.react.ReactNode
import cotoami.subparts.modeless.ModelessDialogFrame

class DragCallbackSpec extends MountedContent {
  private def mouse(target: dom.EventTarget, name: String, x: Int = 20): Unit = {
    val event = js.Dynamic.newInstance(dom.window.asInstanceOf[js.Dynamic].MouseEvent)(
      name, js.Dynamic.literal(bubbles = true, clientX = x, button = 0))
    FlushMarkdown(() => { target.dispatchEvent(event.asInstanceOf[dom.Event]); () })
  }

  test("SplitPane replaces listeners during drag and removes them on unmount") {
    mounted { (root, host, _) =>
      var events = Vector.empty[String]
      def show(id: String): Unit = FlushMarkdown(() => root.render(SplitPane(
        vertical = true,
        initialPrimarySize = 50,
        primary = SplitPane.Primary.Props()(),
        secondary = SplitPane.Secondary.Props()(),
        onResizing = Some(_ => events :+= id + "-move"),
        onPrimarySizeChanged = Some(_ => events :+= id + "-size"),
        onResizeEnd = Some(() => events :+= id + "-end")
      )))
      show("old")
      mouse(host.querySelector(".separator"), "mousedown")
      show("new")
      mouse(dom.document, "mousemove")
      mouse(dom.document, "mouseup")
      val expected = Vector("new-move", "new-size", "new-end")
      assert(events == expected)
      mouse(host.querySelector(".separator"), "mousedown")
      FlushMarkdown(() => root.render(ReactNode.empty))
      mouse(dom.document, "mousemove")
      mouse(dom.document, "mouseup")
      assert(events == expected)
    }
  }

  test("measured frame keeps its position and drops drag listeners and callbacks on removal") {
    mounted { (_, host, _) =>
      val container = dom.document.createElement("div")
      host.appendChild(container)
      val root = marubinotto.vdom.Root(container)
      var events = Vector.empty[String]
      def show(id: String): Unit =
        root.render(ModelessDialogFrame.measuredPanel("test", marubinotto.vdom.VNode.Text(id),
          ("300px", "200px"), () => events :+= id, () => events :+= "close")(None))
      try {
        show("old")
        val panel = container.querySelector(".modeless-dialog").asInstanceOf[dom.html.Div]
        js.Dynamic.global.Object.defineProperty(panel, "offsetWidth", js.Dynamic.literal(value = 300))
        js.Dynamic.global.Object.defineProperty(panel, "offsetHeight", js.Dynamic.literal(value = 200))
        show("new")
        val start = panel.style.left.stripSuffix("px").toDouble
        mouse(panel.querySelector("h1"), "mousedown")
        mouse(dom.document, "mousemove", 40)
        assert(panel.style.left.stripSuffix("px").toDouble == start + 20)
        mouse(dom.document, "mouseup")
        val close = panel.querySelector(".close").asInstanceOf[dom.html.Button]
        mouse(close, "mousedown")
        close.click()
        mouse(panel.querySelector(".bottom-right"), "mousedown")
        mouse(dom.document, "mousemove", 40)
        assert(panel.style.width == "320px")
        assert(events == Vector("new", "close", "new"))
        root.render(marubinotto.vdom.VNode.Empty)
        mouse(dom.document, "mousemove", 80)
        close.click()
        assert(panel.style.width == "320px" && events.size == 3)
      } finally root.unmount()
    }
  }

  test("resize handle uses the latest focus callback at unchanged bounds") {
    mounted { (root, host, win) =>
      given cotoami.Context = cotoami.Model(
        url = new dom.URL("https://app.cotoami.local/"),
        flowInput = SectionFlowInput.Model(),
        geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)
      )
      val globals = js.Dynamic.global.globalThis
      val previous = globals.Event
      globals.Event = win.Event
      try {
        var focused = Vector.empty[String]
        def show(id: String): Unit = FlushMarkdown(() => root.render(
          ModelessDialogFrame(Seq.empty, "Title", () => (), () => focused :+= id, 1)()
        ))
        show("old")
        val handle = host.querySelector(".resize-handle")
        show("new")
        assert(host.querySelector(".resize-handle") == handle)
        mouse(handle, "mousedown")
        mouse(dom.document, "mouseup")
        FlushMarkdown(() => root.render(ReactNode.empty))
        mouse(handle, "mousedown")
        show("again")
        mouse(host.querySelector(".resize-handle"), "mousedown")
        assert(focused == Vector("new", "again"))
      } finally globals.Event = previous
    }
  }
}
