package cotoami.browser

import scala.scalajs.js
import org.scalajs.dom
import marubinotto.react.ReactDOMClient
import marubinotto.react.html.*

object ShellProbe {
  def main(args: Array[String]): Unit = {
    import cotoami.subparts.*
    val app = cotoami.Model(
      new dom.URL("https://app.cotoami.local/"),
      flowInput = SectionFlowInput.Model(persistDraft = false),
      geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)
    )
    val root = ReactDOMClient.createRoot(dom.document.getElementById("app"))
    js.Dynamic.global.window.shellCandidate = PanelBuild.browser
    val log = js.Dynamic.global.shellLog
    def request(name: String): Int =
      js.Dynamic.global.window.selectDynamic(name).asInstanceOf[js.UndefOr[Int]].getOrElse(0)
    val render: js.Function4[Boolean, Boolean, Int, Boolean, Unit] =
      (hidden, timeline, width, standalone) =>
        root.render(
          BrowserShell.component(
            BrowserShell.Props(
              "browser-content-main-embedded",
              None,
              app,
              None,
              if (standalone) BrowserShell.Mode.Standalone
              else BrowserShell.Mode.Embedded,
              width.toString,
              app.i18n.text,
              Option.when(standalone)(div()("timeline")),
              None,
              (_, close, go) =>
                div()(
                  button(className := "hide", onClick := (_ => close()))(
                    "trail"
                  ),
                  button(
                    className := "visit",
                    onClick := (_ =>
                      go(
                        BrowserTrail.NavigationRequest(
                          "http://127.0.0.1:38176/one",
                          0,
                          77
                        )
                      )
                    )
                  )("visit")
                ),
              close =>
                button(className := "hide", onClick := (_ => close()))(
                  "downloads"
                ),
              true,
              false,
              request("downloadsRequest"),
              0,
              request("detachRequest"),
              request("attachRequest"),
              hidden,
              None,
              timeline,
              width,
              _ => (),
              _ => (),
              (url, _) => log.push("state " + url),
              (_, _, _) => log.push("scroll"),
              true,
              _ => log.push("clip"),
              _ => log.push("post"),
              None,
              Some(() => root.render(div()))
            )
          )
        )
    js.Dynamic.global.window.shellRender = render
    js.Dynamic.global.window.shellRemove =
      (() => root.render(div())): js.Function0[Unit]
  }
}
