package cotoami.subparts

import cotoami.{Into, Msg}
import cotoami.models.*
import marubinotto.vdom.Root
import org.scalajs.dom

class TimelineProductionSpec extends MountedContent {
  import TimelineReplay.*

  test("200 posts: isolated edits, selection, pending prepend and filtered page") {
    mounted { (_, host, _) =>
      var shells, bodies = 0
      val view = new TimelineView(_ => fail("unexpected work"), () => shells += 1, () => bodies += 1)
      val send: Into[Msg] => Unit = _ => ()
      val initial = Vector.tabulate(200)(post)
      val m = model(initial)
      val root = Root(host)
      def show(posts: Vector[Coto], selected: Seq[Id[Coto]] = Nil, pending: Seq[WaitingPost] = Nil): Unit = {
        val cs = m.repo.cotos.copy(map = posts.map(c => c.id -> c).toMap, selectedIds = selected)
        root.render(view.posts(posts, pending, pending.nonEmpty, SectionTimeline.Options(), day)(
          using m.copy(repo = m.repo.copy(cotos = cs)), send))
      }
      try {
        show(initial)
        assert((shells, bodies) == (200, 200))
        val original = host.querySelector(".post")
        val button = original.querySelector("button").asInstanceOf[dom.HTMLElement]
        button.focus()
        val edited = initial.updated(88, post(88).copy(content = Some("replacement")))
        show(edited)
        assert((shells, bodies) == (201, 201))
        show(edited, Seq(initial.head.id))
        assert(bodies == 201 && host.querySelectorAll(".selected").length == 1)
        val pending = WaitingPost("0", Some("incoming"), None, None, false,
          m.repo.cotonomas.map.values.head)
        show(edited, pending = Seq(pending))
        assert(host.querySelector(".waiting-post").textContent.contains("incoming"))
        assert(host.querySelector(".more").getAttribute("aria-busy") == "true")
        show(post(200) +: edited)
        assert(host.querySelectorAll(".post")(1) == original && dom.document.activeElement == button)
        assert(host.querySelector(".waiting-post") == null && bodies == 202)
        show(edited.take(20))
        assert(host.querySelectorAll(".post").length == 20 && host.querySelector(".post") == original)
        show(edited)
        assert(bodies == 382)
      } finally root.unmount()
    }
  }
}
