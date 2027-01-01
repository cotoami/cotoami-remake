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

  // In WKWebView a cancelled animation with a closure pointing back to it
  // can retain its detached target. Disconnect before cancel queues an event.
  private def release(animation: js.Dynamic): Unit = {
    animation.onfinish = null
    animation.oncancel = null
    // WebKit retains animations on the document timeline. Reset the
    // completed effect first, otherwise detaching can restart its clock.
    animation.cancel()
    if (!js.isUndefined(animation.timeline)) animation.timeline = null
  }

  def cancel(): Unit = {
    running.foreach(release)
    running.clear()
  }

  // List-relative coordinates exclude scrolling of the surrounding pane.
  def measure(list: dom.Element, viewport: Option[dom.Element] = None): Layout = {
    val origin = viewport.getOrElse(list).getBoundingClientRect()
    val left = origin.left - viewport.fold(0.0)(_.scrollLeft.toDouble)
    val top = origin.top - viewport.fold(0.0)(_.scrollTop.toDouble)
    val items = list.querySelectorAll(":scope > [data-flip-id]")
    (0 until items.length).iterator.map { i =>
      val item = items(i).asInstanceOf[dom.Element]
      val rect = item.getBoundingClientRect()
      item.getAttribute("data-flip-id") ->
        Position(item, rect.left - left, rect.top - top)
    }.toMap
  }

  def play(list: dom.Element, before: Layout, viewport: Option[dom.Element] = None): Unit = {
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

    val after = measure(list, viewport)
    after.foreach { case (id, target) =>
      before.get(id).filter(p => viewport.isEmpty || (p.element eq target.element)).foreach { start =>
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
          val done: js.Function0[Unit] = () => {
            release(animation)
            running -= animation
          }
          animation.onfinish = done
          animation.oncancel = done
        }
      }
    }
  }
}
