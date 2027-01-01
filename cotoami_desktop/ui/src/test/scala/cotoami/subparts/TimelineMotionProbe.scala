package cotoami.subparts

import marubinotto.components.{Flipped, Flipper, MotionList}
import marubinotto.react.{ReactDOMClient, ReactNode}
import marubinotto.vdom.{Local, html}
import org.scalajs.dom
import scala.scalajs.js

object TimelineMotionProbe {
  def main(args: Array[String]): Unit = {
    val global = js.Dynamic.global.globalThis
    val container = dom.document.createElement("div")
    dom.document.body.appendChild(container)
    val root = ReactDOMClient.createRoot(container)
    val expanded = Local.Kind[Boolean]()
    val queue = scala.collection.mutable.Queue.empty[Local.Work]
    global.showPosts = ((order: String, headerHeight: Int) => {
      import html.*
      val ids = order.toVector.map(_.toString)
      val rows = ids.map { id =>
        if (id == "_") section(key := id, style("height") := "84px")()
        else section(key := id, attr("data-flip-id") := id)(
          div(style("height") := "40px")(),
          Option.when(id == "a")(
            expanded(false, w => queue.enqueue(w)) { (open, set) =>
              div(onClick := (_ => set(!_)), style("height") := (if (open) "auto" else "0px"),
                className := "expand")(Tag("img")(style("display") := "block")())
            })
        )
      }
      TimelineReplay.Sync(() => root.render(frame(headerHeight, MotionList(group()(rows), ids))))
    }): js.Function2[String, Int, Unit]
    global.showReactPosts = ((order: String) => {
      import marubinotto.react.html.*
      val rows = order.toVector.map { letter =>
        val id = letter.toString
        Flipped(id, id)(section(className := "react-post")())
      }
      TimelineReplay.Sync(() => root.render(frame(0, Flipper("div", "posts", order)(rows*))))
    }): js.Function1[String, Unit]
    global.flushPosts = (() => queue.dequeue().run()): js.Function0[Unit]
    global.stopPosts = (() => TimelineReplay.Sync(() => root.unmount())): js.Function0[Unit]
  }

  private def frame(height: Int, posts: ReactNode): ReactNode = {
    import marubinotto.react.html.*
    div(className := "scroll-viewport")(
      div()(Option.when(height > 0)(div(className := "header")())),
      posts)
  }
}
