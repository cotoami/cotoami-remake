package cotoami.subparts

import cotoami.browser.{BrowserDownloads, BrowserTrail}
import marubinotto.react.{ReactDOMClient, ReactNode}
import org.scalajs.dom

class BrowserListsSpec extends MountedContent {
  private def panel(check: (ReactNode => Unit, String => dom.Element) => Unit) =
    mounted { (_, host, _) =>
      val root = ReactDOMClient.createRoot(host)
      def render(node: ReactNode): Unit = FlushSync(() => root.render(node))
      def element(css: String) = host.querySelector(css)
      try {
        check(render, element)
        assert(host.querySelector(".browser-trail-empty").textContent == "empty")
      } finally FlushSync(() => root.unmount())
    }

  test("trail protects the current group and restores both scroll coordinates") {
    import BrowserTrail.*
    panel { (render, element) =>
      def button(css: String) = element(css).asInstanceOf[dom.html.Button]
      val first = "https://example.org/start"
      val next = "https://example.org/next"
      val rows = Model().remember(first, None).remember(next, Some("next"))
        .saveScrollPosition(next, 17, 350)
      var requests = Vector.empty[NavigationRequest]
      def show(m: Model, url: String): Unit =
        render(view(m, url, "history", "empty", () => (), req => requests :+= req, _ => ()))
      show(rows, next)
      assert(button(".browser-trail-delete") == null)
      show(rows, first)
      button(".level-2 .browser-trail-open").click()
      assert(requests == Vector(NavigationRequest(next, 17, 350)))
      show(rows.deleteEntry(rows.entries.head, 1), "")
    }
  }

  test("downloads with the same URL complete independently and only success opens") {
    import BrowserDownloads.*
    panel { (render, element) =>
      def button(css: String) = element(css).asInstanceOf[dom.html.Button]
      var sent = Vector.empty[Msg]
      def show(m: Model): Unit =
        render(view(m, "downloads", "empty", "delete", () => (), msg => sent :+= msg))
      val pending = Model().started("a", "url", "/a", "a").started("b", "url", "/b", "b")
      show(pending)
      assert(button(".downloading .browser-trail-open").disabled)
      val done = pending.finished("a", "url", "/a", true).finished("b", "url", "/b", false)
      show(done)
      assert(button(".failed .browser-trail-open").disabled)
      button(".finished .browser-trail-open").click()
      button(".failed .browser-trail-delete").click()
      assert(sent == Vector(Msg.EntryOpened(done.entries.last), Msg.EntryDeleted(done.entries.head)))
      show(Model())
    }
  }
}
