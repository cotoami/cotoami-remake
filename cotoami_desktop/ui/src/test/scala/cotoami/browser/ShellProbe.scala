package cotoami.browser

import scala.scalajs.js
import org.scalajs.dom
import marubinotto.react.ReactDOMClient
import marubinotto.react.html.*

object ShellProbe {
  def main(args: Array[String]): Unit = {
    import cotoami.subparts.*
    val app = cotoami.Model(new dom.URL("https://app.cotoami.local/"),
      flowInput = SectionFlowInput.Model(persistDraft = false),
      geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl))
    val root = ReactDOMClient.createRoot(dom.document.getElementById("app"))
    val log = js.Dynamic.global.shellLog
    val render: js.Function4[Boolean, Boolean, Int, Boolean, Unit] =
      (hidden, timeline, width, standalone) => root.render(BrowserShell.component(
        BrowserShell.Props(
          "browser-content-main-embedded", None, app, None,
          if (standalone) BrowserShell.Mode.Standalone else BrowserShell.Mode.Embedded,
          width.toString, app.i18n.text,
          Option.when(standalone)(div()("timeline")), None,
          (_, close, _) => button(className := "hide", onClick := (_ => close()))("trail"),
          close => button(className := "hide", onClick := (_ => close()))("downloads"),
          true, false, 0, 0, 0, 0, hidden, None, timeline, width,
          _ => (), _ => (), (url, _) => log.push("state " + url),
          (_, _, _) => log.push("scroll"), true, _ => log.push("clip"),
          _ => log.push("post"), None, Some(() => root.render(div()))
        )
      ))
    js.Dynamic.global.window.shellRender = render
    js.Dynamic.global.window.shellRemove = (() => root.render(div())): js.Function0[Unit]
  }
}
