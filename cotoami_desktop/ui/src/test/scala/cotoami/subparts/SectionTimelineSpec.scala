package cotoami.subparts

import org.scalajs.dom.URL
import org.scalatest.funsuite.AnyFunSuite

import cotoami.models.{Coto, Cotonoma, Id}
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

  test("posts away from the latest row wait for an explicit jump") {
    val first = Id[Coto]("first")
    val second = Id[Coto]("second")
    val initial = Model().onScroll(0)
    val top = initial.post(first)
    assert(top.scrollToLatestKey == initial.scrollToLatestKey + 1)
    assert(!top.newPostsAvailable)
    val away = top.onScroll(350).post(second)
    assert(away.cotoIds.order.head == second && away.newPostsAvailable)
    assert(away.scrollToLatestKey == top.scrollToLatestKey)
    val latest = away.jumpToLatest
    assert(latest.atLatest && !latest.newPostsAvailable)
    assert(latest.scrollToLatestKey == away.scrollToLatestKey + 1)
  }

  test("scroll restoration is scoped to the saved Cotonoma") {
    val scope = Id[Cotonoma]("scope")
    val saved = Model().saveScrollPos(scope, 350.5)
    assert(saved.getScrollPos(scope).contains(350.5))
    assert(saved.getScrollPos(Id[Cotonoma]("another")).isEmpty)
  }
}
