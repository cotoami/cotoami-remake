package cotoami.subparts

import cotoami.{Into, Msg}
import cotoami.models.UiState
import org.scalajs.dom
import marubinotto.{react, vdom}
import scala.scalajs.js
import TimelineReplay.*

object TimelineProbe {
  def main(args: Array[String]): Unit = TimelineStandalone.install { (host, lane, slice) =>
    val root = react.ReactDOMClient.createRoot(host)
    ((f, sync) => {
      val node = if (lane == "react") f.control else react.Bridge(slice(f))
      val built = dom.window.performance.now()
      if (sync) Sync(() => root.render(node)) else root.render(node)
      built
    }, () => Sync(() => root.unmount()))
  }
}

object TimelineStandalone {
  type Port = ((Frame, Boolean) => Double, () => Unit)
  def main(args: Array[String]): Unit = install((_, _, _) => sys.error("direct only"))

  def install(reactPort: (dom.Element, String, TimelineSlice) => Port): Unit = {
    val create: js.Function4[dom.Element, String, Int, String, js.Dynamic] =
      (host, lane, n, rich) => {
        val posts = Vector.tabulate(n)(post)
        val first = posts.head
        val data = if (rich.isEmpty) posts else posts.updated(0, first.copy(content = Some(rich)))
          .updated(1, posts(1).copy(summary = Some("Folded")))
        val m = model(data)
        val repo = m.repo
        val cotos = repo.cotos
        val slice = TimelineSlice()
        val port: Port = if (lane == "direct") {
          val root = vdom.Root(host)
          ((f, _) => {
            val node = slice(f)
            val built = dom.window.performance.now()
            root.render(node)
            built
          }, () => root.unmount())
        } else reactPort(host, lane, slice)
        var messages = Vector.empty[Msg]
        val send: Into[Msg] => Unit = msg => messages :+= msg.into
        val other: Into[Msg] => Unit = msg => messages :+= msg.into
        val base = Frame(m, posts.map(_.id), send)
        val edit = first.copy(content = Some("Edited"))
        val changed = (cotos.map - first.id).updated(first.id, edit)
        val extra = post(n)
        val frames = Map(
          "base" -> base, "clear" -> base, "same" -> base,
          "select" -> base.copy(model = m.copy(repo = repo.copy(cotos = cotos.select(first.id)))),
          "edit" -> base.copy(model = m.copy(repo = repo.copy(cotos = cotos.copy(map = changed)))),
          "prepend" -> base.copy(ids = extra.id +: base.ids,
            model = m.copy(repo = repo.copy(cotos = cotos.put(extra)))),
          "swap" -> base.copy(send = other),
          "theme" -> base.copy(model = m.copy(uiState = Some(UiState(theme = UiState.LightMode)))))
        js.Dynamic.literal(
          show = ((op: String, sync: Boolean) => port._1(frames(op), sync)): js.Function2[String, Boolean, Double],
          drain = (() => slice.queue.drain()): js.Function0[Unit],
          offered = (() => messages.size): js.Function0[Int],
          live = (() => slice.markdown.viewer.live): js.Function0[Int],
          close = (() => { port._2(); slice.queue.stop() }): js.Function0[Unit])
      }
    js.Dynamic.global.globalThis.timelineReplay = create
  }
}
