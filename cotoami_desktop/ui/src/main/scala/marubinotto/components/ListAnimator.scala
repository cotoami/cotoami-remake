package marubinotto.components

import org.scalajs.dom
import scala.scalajs.js

private object ListAnimator {
  case class Position(element: dom.Element, x: Double, y: Double)
  type Layout = Map[String, Position]
}

private final class ListAnimator {
  import ListAnimator.*

  private val running = scala.collection.mutable.Set.empty[js.Dynamic]

  def cancel(): Unit = {
    running.foreach(_.cancel())
    running.clear()
  }

  // List-relative coordinates exclude scrolling of the surrounding pane.
  def measure(list: dom.Element): Layout = {
    val origin = list.getBoundingClientRect()
    val items = list.querySelectorAll(":scope > [data-flip-id]")
    (0 until items.length).iterator.map { i =>
      val item = items(i).asInstanceOf[dom.Element]
      val rect = item.getBoundingClientRect()
      item.getAttribute("data-flip-id") ->
        Position(item, rect.left - origin.left, rect.top - origin.top)
    }.toMap
  }

  def play(list: dom.Element, before: Layout): Unit = {
    // The snapshot includes any in-flight displacement. Remove it before
    // measuring the new layout, then start all animations after the last read.
    cancel()
    val window = dom.window.asInstanceOf[js.Dynamic]
    if (
      !js.isUndefined(window.matchMedia) &&
      window.matchMedia("(prefers-reduced-motion: reduce)")
        .matches.asInstanceOf[Boolean]
    )
      return

    val after = measure(list)
    after.foreach { case (id, target) =>
      before.get(id).foreach { start =>
        val dx = start.x - target.x
        val dy = start.y - target.y
        val item = target.element.asInstanceOf[js.Dynamic]
        if ((dx != 0 || dy != 0) && !js.isUndefined(item.animate)) {
          val animation = item.animate(
            js.Array(
              js.Dynamic.literal(transform = s"translate(${dx}px, ${dy}px)"),
              js.Dynamic.literal(transform = "translate(0, 0)")
            ),
            js.Dynamic.literal(duration = 250, easing = "ease-out")
          )
          running += animation
          val release: js.Function0[Unit] = () => running -= animation
          animation.onfinish = release
          animation.oncancel = release
        }
      }
    }
  }
}
