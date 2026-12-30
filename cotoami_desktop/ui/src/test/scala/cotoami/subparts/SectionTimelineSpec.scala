package cotoami.subparts

import org.scalajs.dom.URL
import org.scalatest.funsuite.AnyFunSuite

import cotoami.models.{Cotonoma, Id}
import cotoami.{Context, Model as AppModel}
import marubinotto.fui.Cmd

class SectionTimelineSpec extends AnyFunSuite {
  import SectionTimeline.*

  private given Context = AppModel(
    url = new URL("https://app.cotoami.local/"),
    flowInput = SectionFlowInput.Model(),
    geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)
  )

  test("Timeline pre-edit does not fetch and confirmation requests the first page") {
    val initial = Model(fetchNumber = 4)
    val (active, _, start) = update(Msg.ImeCompositionStart, initial)
    assert(active.imeActive && start == Cmd.none)
    val draft = Seq("に", "にほんご", "日本語").foldLeft(active) { (m, value) =>
      val (next, _, cmd) = update(Msg.QueryInput(value), m)
      assert(cmd == Cmd.none && next.fetchNumber == 4)
      assert(next.queryInput == value && next.queryInputKey == initial.queryInputKey)
      next
    }
    val (done, _, fetch) = update(Msg.ImeCompositionEnd("日本語"), draft)
    assert(!done.imeActive && done.queryInput == "日本語")
    assert(done.loading && done.fetchNumber == 5 && fetch != Cmd.none)
    val (cleared, _, _) = update(Msg.ClearQuery, done)
    assert(cleared.queryInput.isEmpty && cleared.queryInputKey != done.queryInputKey)
    assert(cleared.fetchNumber == 6)
  }

  test("scroll restoration is scoped to the saved Cotonoma") {
    val scope = Id[Cotonoma]("scope")
    val saved = Model().saveScrollPos(scope, 350.5)
    assert(saved.getScrollPos(scope).contains(350.5))
    assert(saved.getScrollPos(Id[Cotonoma]("another")).isEmpty)
  }
}
