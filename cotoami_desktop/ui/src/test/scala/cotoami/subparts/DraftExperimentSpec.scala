package cotoami.subparts

import scala.concurrent.duration.*
import org.scalatest.funsuite.AnyFunSuite
import marubinotto.fui.Cmd
import EditorCoto.CotoForm

/** Test-only alternative to LocalDraftTextInputs. Deliver a token, never
  * captured text. A reset or remount starts a fresh owner session.
  */
private object DraftExperiment {
  case class Due(owner: String, revision: Long)
  case class Draft(
      owner: String,
      form: CotoForm.Model,
      revision: Long = 0,
      composing: Boolean = false,
      dirty: Boolean = false
  ) {
    def input(value: String): Draft =
      copy(form = form.copy(contentInput = value), revision = revision + 1, dirty = true)

    def composition(active: Boolean): Draft =
      copy(composing = active, revision = revision + 1)

    def token: Due = Due(owner, revision)

    def schedule: Cmd[Due] =
      if (dirty && !composing) Cmd.One.pure(token).debounce(owner, 300.millis)
      else Cmd.none

    def publish(due: Due): (Draft, Option[CotoForm.Msg]) =
      if (due == token && dirty && !composing)
        (copy(dirty = false), Some(CotoForm.Msg.ContentInput(form.contentInput)))
      else (this, None)
  }
}

class DraftExperimentSpec extends AnyFunSuite {
  import DraftExperiment.*

  test("pre-edit, cancellation, flush and remount reject obsolete deliveries") {
    val first = Draft("flow:1", CotoForm.Model()).input("A")
    val active = first.composition(true).input("Aに")
    assert(active.schedule == Cmd.none && active.publish(first.token)._2.isEmpty)
    val cancelled = active.input("A").composition(false)
    assert(cancelled.publish(first.token)._2.isEmpty)
    val latest = cancelled.input("A日本")
    assert(latest.publish(cancelled.token)._2.isEmpty)
    assert(latest.schedule.asInstanceOf[Cmd.One[Due]].debounce ==
      Some(Cmd.Debounce("flow:1", 300.millis)))
    val (flushed, msg) = latest.publish(latest.token)
    assert(msg.contains(CotoForm.Msg.ContentInput("A日本")))
    assert(flushed.publish(latest.token)._2.isEmpty)
    val replacement = Draft("flow:2", CotoForm.Model()).input("B")
    assert(replacement.publish(first.token) == (replacement, None))
  }

  test("20 edits schedule 20 commands but only the last delivery publishes") {
    val drafts = (1 to 20).scanLeft(Draft("new:1", CotoForm.Model())) {
      (state, i) => state.input("abcdefghijklmnopqrst".take(i))
    }.tail
    assert(drafts.count(_.schedule != Cmd.none) == 20)
    assert(drafts.flatMap(d => drafts.last.publish(d.token)._2) ==
      Seq(CotoForm.Msg.ContentInput("abcdefghijklmnopqrst")))
  }
}
