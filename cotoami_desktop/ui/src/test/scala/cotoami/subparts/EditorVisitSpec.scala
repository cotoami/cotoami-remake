package cotoami.subparts

import org.scalajs.dom.URL
import org.scalatest.funsuite.AnyFunSuite
import scala.scalajs.js
import cotoami.{Context, Model as AppModel}
import cotoami.models.WaitingPosts
import cotoami.backend.ErrorJson
import EditorCoto.{CotoForm, CotonomaForm}
import modeless.ModelessNewCoto

class EditorVisitSpec extends AnyFunSuite {
  private given Context = AppModel(
    url = new URL("https://app.cotoami.local/"),
    flowInput = SectionFlowInput.Model(persistDraft = false),
    geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)
  )

  test("clearing an edit after a late restore publishes the empty draft") {
    val field = new DraftEditor.Field("")
    field.draft = "editing"
    field.receive("restored")
    assert(field.draft == "editing")
    field.draft = ""
    var sent = List.empty[String]
    field.flush(s => sent = s :: sent)
    field.flush(s => sent = s :: sent)
    assert(sent == List(""))
  }

  test("latest local text survives delayed publication and flushes once") {
    val field = new DraftEditor.Field("")
    var sent = List.empty[String]
    def flush(): Unit = field.flush(s => sent = s :: sent)
    field.receive("restore")
    assert(field.draft == "restore")
    field.draft = "日"
    flush()
    field.draft = "日本"
    field.receive("日")
    assert(field.draft == "日本")
    flush()
    flush()
    assert(sent == List("日本", "日"))
    field.receive("日本")
    field.receive("")
    assert(field.draft.isEmpty)
  }

  test(
    "same name and ABA lookup from older requests cannot validate a new visit"
  ) {
    val old = CotonomaForm.Model.forUpdate("A")
    val form = CotonomaForm.Model.forUpdate("A").copy(
      nameInput = "B",
      validationRevision = 3
    )
    assert(old.visit != form.visit)
    val missing = js.Dynamic.literal(code = "not-found").asInstanceOf[ErrorJson]
    def deliver(id: Long, rev: Long) = CotonomaForm.update(
      CotonomaForm.Msg.CotonomaByName(id, rev, "B", Left(missing)),
      form
    )._1
    assert(deliver(old.visit, 3) == form)
    assert(deliver(form.visit, 1) == form)
    assert(deliver(form.visit, 3).validation.validated)
  }

  test("replaced media and disposed visits reject late encoding") {
    val old = CotoForm.Model()
    val form = CotoForm.Model(encodingMedia = true, mediaRevision = 2)
    def deliver(id: Long, rev: Long) = CotoForm.update(
      CotoForm.Msg.MediaResponse(
        id,
        rev,
        CotoForm.Msg.MediaContentEncoded(Right(("data", "image/png")))
      ),
      form
    )._1
    assert(deliver(old.visit, 2) == form)
    assert(deliver(form.visit, 1) == form)
    assert(!deliver(form.visit, 2).encodingMedia)
  }

  test("clear rejects old restore, blur and post completion") {
    import SectionFlowInput.*
    val old = Model(persistDraft = false)
    val next =
      old.clear.copy(focused = true, posting = true, pendingPost = Some("new"))
    def deliver(msg: Msg) = update(msg, next, WaitingPosts())._1
    assert(next.form.visit != old.form.visit)
    assert(deliver(Msg.ContentRestored(old.form.visit, Some("late"))) == next)
    assert(deliver(Msg.AfterInteraction(old.form.visit, Msg.Blur)) == next)
    assert(next.finishPost("old") == next)
    assert(!next.finishPost("new").posting)
  }

  test("late restore and post do not modify the reopened dialog") {
    val old = CotoForm.Model()
    val next = Some(ModelessNewCoto.Model(posting = true))
    import ModelessNewCoto.Msg
    assert(
      ModelessNewCoto.update(
        Msg.ContentRestored(old.visit, Some("late")),
        next
      )._1 == next
    )
    assert(
      ModelessNewCoto.update(Msg.Posted(old.visit, Left(null)), next)._1 == next
    )
  }

  test("a subcoto needs a destination and ignores completion after reopening") {
    import modeless.ModelessSubcoto.*
    import cotoami.models.{Coto, Id}
    val form = CotoForm.Model(contentInput = "日本語")
    val current = Model(Id[Coto]("source"), Seq.empty, None, cotoForm = form)
    assert(update(Msg.Post, Some(current))._1.contains(current))
    val waiting = Some(current.copy(posting = true))
    val failure = js.Dynamic.literal(default_message = "retry").asInstanceOf[ErrorJson]
    def complete(id: Long) = update(Msg.Posted(id, Left(failure)), waiting)._1.get
    assert(complete(CotoForm.Model().visit) == waiting.get)
    val retry = complete(form.visit)
    assert(!retry.posting && retry.error.contains("retry") && retry.cotoForm == form)
  }
}
