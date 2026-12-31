package cotoami.subparts

import cotoami.models.{Id, Ito}
import marubinotto.vdom
import org.scalajs.dom

class ArticleReadinessSpec extends MountedContent {
  import TimelineReplay.*

  test("a same-timestamp focused room replacement invalidates only the article") {
    mounted { (_, host, _) =>
      val c = post(1).copy(postedInId = Some(Id("room")))
      val m = model(Vector(c))
      val r = m.repo
      val room = r.cotonomas.focused.get
      val renamed = room.copy(name = "Renamed")
      val base = Frame(m,Vector(c.id),_ => ())
      def input(f: Frame) = ArticleInput.resolve(f.rows.head._2.get)
      val before = input(base)
      val changed = base.copy(model = m.copy(repo = r.copy(
        cotonomas = r.cotonomas.copy(map = Map(room.id -> renamed)))))
      val after = input(changed)
      assert(before.rooms.isEmpty && after.rooms.isEmpty)
      def label(a: ArticleInput) = a.dialog.get.model.alreadyPostedIn.head.name
      assert(label(before) == "Room" && label(after) == "Renamed")
      assert(before == after) // Negative control for structural equality.
      assert(ArticleInput.sameBody(before.body, after.body))
      assert(!ArticleInput.same(before, after))
      assert(ArticleInput.same(after, input(changed)))
      var observed = ""
      val kind = vdom.Memo.Kind[ArticleInput](ArticleInput.same) { a =>
        vdom.html.button(vdom.html.onClick := (_ => observed = label(a)))("repost")
      }
      val root = vdom.Root(host)
      try {
        root.render(kind(before))
        root.render(kind(after))
        host.querySelector("button").asInstanceOf[dom.HTMLElement].click()
        assert(observed == "Renamed" && observed == label(after))
      } finally root.unmount()
    }
  }

  test("restoring a missing parent and changing the current root invalidate pin and parent inputs") {
    mounted { (_, _, _) =>
      val child = post(1)
      val parent = post(2)
      val m = model(Vector(child))
      val edge = Ito(Id("edge"),child.nodeId,child.nodeId,parent.id,child.id,None,None,0,date,date)
      val repo = m.repo.copy(itos = m.repo.itos.put(edge))
      val f = Frame(m,Vector(child.id),_ => ())
      def input(r: cotoami.repository.Root) =
        ArticleInput.resolve(f.copy(model = m.copy(repo = r)).rows.head._2.get)
      val missing = input(repo)
      val restored = input(repo.copy(cotos = repo.cotos.put(parent)))
      assert(missing.parents.isEmpty && restored.parents.map(_._1) == Seq(parent))
      assert(!ArticleInput.same(missing,restored))
      val room = repo.cotonomas.focused.get
      val root = input(repo.copy(cotonomas = repo.cotonomas.copy(
        map = Map(room.id -> room.copy(cotoId = child.id)))))
      assert(missing.pin && !root.pin && !ArticleInput.same(missing,root))
    }
  }
}
