package marubinotto.react

import cotoami.{Model, Msg}
import cotoami.models.{Coto, Id, UiState}
import cotoami.subparts.{PaneFlow, PaneSearch, SectionFlowInput, SectionGeomap}
import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

object PaneHeaderProbe {
  @js.native
  @JSImport("react-dom", "flushSync")
  private object Commit extends js.Function1[js.Function0[Unit], Unit] {
    def apply(f: js.Function0[Unit]): Unit = js.native
  }

  def main(args: Array[String]): Unit = {
    val doc = dom.document
    val win = dom.window
    val app = doc.createElement("div")
    app.setAttribute("class", "app")
    val host = doc.createElement("div")
    host.id = "app-body"
    host.setAttribute("style", "height:100%")
    app.appendChild(host)
    doc.body.appendChild(app)
    val root = ReactDOMClient.createRoot(host)
    val base = Model(new dom.URL("https://app.cotoami.local/"),
      flowInput = SectionFlowInput.Model(persistDraft = false),
      geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl))
    val date = "2026-01-01T00:00:00"
    var calls = Vector.empty[Msg]
    def el(selector: String) = host.querySelector(selector).asInstanceOf[dom.HTMLElement]
    def focus(id: String): Unit = {
      val post = Coto(Id(id), Id("n"), None, Id("n"), Some(id),
        None, None, None, None, false, None, None, date, date)
      val model = base.copy(repo = base.repo.copy(cotos = base.repo.cotos.put(post).focus(post.id)))
      Commit(() => root.render(PaneFlow(model, UiState())(using model, msg => calls :+= msg.into)))
    }
    def search(query: Option[String]): Unit =
      Commit(() => root.render(PaneSearch(PaneSearch.Model(
        queryInput = "pending", executedQuery = query
      ))(using base, msg => calls :+= msg.into)))

    cotoami.subparts.NavigationChecks.run(base, host, view => Commit(() => root.render(view)))
    focus("one")
    val back = el(".focused-coto > header > button.back")
    val close = el(".focused-coto > header > button.close")
    back.focus()
    focus("two")
    require(doc.activeElement == back && back.getBoundingClientRect().width > 0, "focus")
    require(close.getBoundingClientRect().left > back.getBoundingClientRect().right, "layout")
    win.history.pushState(null, "", "#previous")
    win.history.pushState(null, "", "#detail")
    require(win.history.length >= 2, "missing history entries")
    back.click()
    doc.body.setAttribute("result", "resize")

    def finish(): Unit = {
      require(calls.isEmpty && doc.activeElement == back, "history")
      close.click()
      search(None)
      back.click()
      close.click()
      val query = el(".search > header > .title > .query")
      val area = el(".search .scroll-viewport")
      require(query.textContent.isEmpty, "pending")
      area.focus()
      search(Some("<b>検索</b>"))
      require(query.textContent == "<b>検索</b>" && query.children.length == 0, "literal")
      require(doc.activeElement == area && query.getBoundingClientRect().width > 0, "results")
      root.unmount()
      win.setTimeout(() => {
        require(win.location.hash == "#previous" && calls == Vector(Msg.UnfocusCoto), "delivery")
        doc.body.setAttribute("result", "events=pane headers, history, resize, focus, literal query, teardown")
      }, 100)
    }
    def waitForHistory(): Unit =
      win.requestAnimationFrame { _ =>
        if (win.location.hash == "#previous" && win.innerHeight == 740 &&
            !doc.body.hasAttribute("result")) finish()
        else waitForHistory()
      }
    waitForHistory()
  }
}
