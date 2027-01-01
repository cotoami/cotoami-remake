package cotoami.subparts

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import org.scalajs.dom
import org.scalatest.funsuite.AsyncFunSuite
import scala.concurrent.duration.*
import scala.scalajs.js
import EditorCoto.CotoForm

class EditorControlsSpec extends AsyncFunSuite {
  override implicit def executionContext: scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor

  test("preview, submit and image deletion use current callbacks and busy state") {
    val globals = js.Dynamic.global.globalThis
    val oldWindow = globals.window
    val oldDocument = globals.document
    val win = new TestDOM("<div id='app'></div>").window
    globals.window = win
    globals.document = win.document
    val container = dom.document.getElementById("app")
    val root = marubinotto.react.ReactDOMClient.createRoot(container)
    IO {
      given cotoami.Context = cotoami.Model(
        url = new dom.URL("https://app.cotoami.local/"),
        flowInput = SectionFlowInput.Model(persistDraft = false),
        geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)
      )
      var events = List.empty[CotoForm.Msg]
      given (CotoForm.Msg => Unit) = msg => events = msg :: events
      var sent = List.empty[String]
      def render(blob: dom.Blob, busy: Boolean, label: String): Unit = {
        val form = CotoForm.Model(contentInput = "日本語", mediaBlob = Some(blob),
          geolocation = Some(cotoami.models.Geolocation(10, 20)), encodingMedia = busy)
        FlushSync(() => root.render(marubinotto.react.Fragment(
          CotoForm.actions(form, !busy, busy, "post", label, () => sent = label :: sent),
          CotoForm.ulAttributes(form),
          CotoForm.sectionMediaPreview(form)
        )))
      }
      def button(css: String) = container.querySelector(css).asInstanceOf[dom.html.Button]
      def url = container.querySelector("img").getAttribute("src")
      val image = new dom.Blob(js.Array("one"))
      render(image, true, "first")
      val first = url
      assert(button(".post").disabled && button(".media-content .delete").disabled)
      button(".post").click()
      render(image, false, "second")
      if (PanelBuild.editor) assert(first == url && BlobLookup(first).isDefined)
      button(".preview").click()
      button(".post").click()
      button(".media-content .delete").click()
      assert(sent == List("second"))
      assert(events == List(CotoForm.Msg.DeleteMediaContent, CotoForm.Msg.TogglePreview))
      assert(container.querySelector(".value.longitude").textContent.toDouble == 10)
      button(".geolocation .delete").click()
      assert(events.head == CotoForm.Msg.DeleteGeolocation)
      val second = url
      render(new dom.Blob(js.Array("two")), false, "third")
      val last = url
      FlushSync(() => root.render(marubinotto.react.html.div()()))
      if (PanelBuild.editor)
        assert(Seq(first, second, last).forall(u => BlobLookup(u).isEmpty))
      else Seq(first, second, last).foreach(dom.URL.revokeObjectURL(_))
      assert(last != second)
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      globals.window = oldWindow
      globals.document = oldDocument
    }).unsafeToFuture()
  }
}
