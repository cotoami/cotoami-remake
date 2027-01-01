package cotoami.subparts

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import org.scalajs.dom
import org.scalatest.funsuite.AsyncFunSuite
import scala.concurrent.duration.DurationInt
import scala.scalajs.js
import marubinotto.libs.tauri
import marubinotto.react.ReactDOMClient
import cotoami.{Into, Model, Msg}
import cotoami.models.I18n
import modals.ModalAppUpdate as Update

class AppUpdateSpec extends AsyncFunSuite {
  override implicit def executionContext: scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor

  test("localized progress survives updates and only a finished download offers restart") {
    val globals = js.Dynamic.global.globalThis
    val oldWindow = globals.window
    val oldDocument = globals.document
    val win = new TestDOM("<div id='app'></div>").window
    globals.window = win
    globals.document = win.document
    val container = dom.document.getElementById("app")
    val root = ReactDOMClient.createRoot(container)
    IO {
      val app = Model(
        url = new dom.URL("https://app.cotoami.local/"),
        flowInput = SectionFlowInput.Model(),
        geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)
      )
      val download = Update.Model(appUpdate = js.Dynamic.literal(
        version = "2<&", currentVersion = "1"
      ).asInstanceOf[tauri.updater.Update], contentLength = 100)
      var events = List.empty[Msg]
      def send(msg: Into[Msg]): Unit = events = msg.into :: events
      def find(css: String) = container.querySelector(css)
      for (lang <- Seq("en", "ja", "ko", "de", "fr", "es", "zh-Hans", "zh-Hant")) {
        val context = app.copy(i18n = I18n.fromBcp47(lang))
        def render(m: Update.Model): Unit =
          FlushSync(() => root.render(Update(m)(using context, send)))
        render(download)
        val progress = find(".dialog-body > .update-details .progress-bar > progress")
        assert(progress.getAttribute("max") == "100")
        assert(progress.getAttribute("value") == "0")
        assert(find(".message .version").textContent == "2<&")
        assert(find(".message .version + .version").textContent == "1")
        assert(find(".buttons button") == null)
        render(download.progress(42))
        assert(find("progress") == progress && progress.getAttribute("value") == "42")
        render(download.copy(finished = true))
        val button = find(".buttons button").asInstanceOf[dom.html.Button]
        assert(button.textContent == context.i18n.text.ModalAppUpdate_restart)
        assert(button.getAttribute("aria-busy") == "false")
        button.click()
        render(download.copy(finished = true, restarting = true))
        assert(find(".buttons button") == null)
        button.click()
        assert(events == List(Update.Msg.Restart.into))
        events = Nil
      }
      succeed
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      globals.window = oldWindow
      globals.document = oldDocument
      win.close()
    }).unsafeToFuture()
  }
}
