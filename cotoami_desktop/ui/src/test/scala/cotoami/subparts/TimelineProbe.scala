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
      val node = if (lane.startsWith("react")) f.render(lane == "react-project") else react.Bridge(slice(f))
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
        val media = rich == "layout"
        val data = if (media) {
          def image(i: Int, svg: String) = posts(i).copy(mediaBlob = Some((
            new dom.Blob(js.Array(svg), new dom.BlobPropertyBag { `type` = "image/svg+xml" }),
            "image/svg+xml")))
          posts.updated(0, image(0,
            """<svg xmlns="http://www.w3.org/2000/svg" width="160" height="48"><rect width="160" height="48"/></svg>"""))
            .updated(1, posts(1).copy(summary = Some("Folded"), content = Some("wrap " * 90)))
            .updated(2, image(2, "broken"))
        } else if (rich.isEmpty) posts else posts.updated(0, first.copy(content = Some(rich)))
          .updated(1, posts(1).copy(summary = Some("Folded")))
        val m = model(data)
        val repo = m.repo
        val cotos = repo.cotos
        val slice = TimelineSlice(lane.split("-").last)
        val port: Port = if (lane.startsWith("direct")) {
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
        val page = Vector.tabulate(20)(i => post(n + i))
        val frames = Map(
          "append" -> base.copy(ids = base.ids ++ page.map(_.id),
            model = m.copy(repo = repo.copy(cotos = cotos.copy(map = cotos.map ++ page.map(p => p.id -> p))))),
          "unrelated" -> base.copy(model = m.copy(repo = repo.copy(cotos = cotos.put(extra)))),
          "add" -> base.copy(model = m.copy(repo = repo.copy(cotos = cotos.copy(selectedIds = posts.take(2).map(_.id))))),
          "second" -> base.copy(model = m.copy(repo = repo.copy(cotos = cotos.select(posts(1).id)))),
          "remove" -> base.copy(ids = base.ids.init),
          "locale" -> base.copy(model = m.copy(i18n = cotoami.models.I18n.fromBcp47("ja"))),
          "permission" -> base.copy(model = m.copy(repo = repo.copy(nodes = repo.nodes.copy(selfSettings = None)))),
          "reverse" -> base.copy(ids = base.ids.reverse),
          "empty" -> base.copy(ids = Vector.empty),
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
          close = (() => { port._2(); slice.reset(); slice.queue.stop(); data.foreach(_.revokeMediaUrl()) }): js.Function0[Unit])
      }
    js.Dynamic.global.globalThis.timelineReplay = create
  }
}
