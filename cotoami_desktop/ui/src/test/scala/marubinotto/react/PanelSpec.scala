package marubinotto.react

import cotoami.models.SystemMessages
import cotoami.models.Server.NotConnected.*
import cotoami.subparts.{SectionFlowInput, SectionGeomap, PartsNode, ViewConnectionStatus, ViewMessages}
import org.scalajs.dom
import scala.scalajs.js

class PanelSpec extends ReactMount {
  test("messages preserve focus, scroll on commit and release closed visits") {
    mounted { (root, host) =>
      val g = js.Dynamic.global.globalThis
      val resize = g.ResizeObserver
      val mutation = g.MutationObserver
      g.ResizeObserver = js.constructorOf[RestoreObserver]
      g.MutationObserver = g.window.MutationObserver
      g.window.cancelAnimationFrame = ((_: Int) => ()): js.Function1[Int, Unit]
      var scrolls = 0
      g.window.HTMLElement.prototype.scrollIntoView = ((top: Boolean) => {
        assert(!top)
        scrolls += 1
      }): js.Function1[Boolean, Unit]
      var visits = Vector.empty[Int]
      def show(open: Boolean, messages: SystemMessages, visit: Int) =
        Flush(() => root.render(ViewMessages(ViewMessages.Model(open, messages))(using msg => {
          assert(msg.into == ViewMessages.Msg.Toggle.into)
          visits :+= visit
        })))
      def close = host.querySelector(".system-messages > header.tools > button.close.default")
        .asInstanceOf[dom.HTMLButtonElement]
      def viewport = host.querySelector(".entries > .scroll-area > .scroll-viewport")
      val empty = SystemMessages(maxSize = 2)
      val time = new js.Date(1)
      val messages = empty.add(SystemMessages.Entry(SystemMessages.Info, "<first>", None, time))
        .add(SystemMessages.Entry(SystemMessages.Error, "失敗", Some("<img>"), time))
      try {
        show(false, empty, 0)
        assert(close == null && scrolls == 0)
        show(true, empty, 1)
        val first = close
        val area = viewport
        val frame = host.querySelector(".scroll-area")
        def scroll() = area.dispatchEvent(
          js.Dynamic.newInstance(g.window.Event)("scroll").asInstanceOf[dom.Event]
        )
        first.focus()
        show(true, messages, 2)
        assert((viewport eq area) && (dom.document.activeElement eq first))
        assert(host.querySelector(".error .details").textContent == "<img>")
        assert(host.querySelector("img") == null && scrolls == 2)
        show(true, messages.info("last"), 2)
        assert(host.querySelectorAll(".entry").length == 2)
        assert(host.querySelector(".entry .message").textContent == "失敗")
        scroll()
        assert(frame.classList.contains("scroll-active"))
        first.click()
        show(false, messages, 3)
        first.click()
        scroll()
        assert(!frame.classList.contains("scroll-active"))
        assert(close == null && visits == Vector(2))
        show(true, messages, 4)
        assert((close ne first) && (viewport ne area) && scrolls == 4)
        close.click()
        assert(visits == Vector(2, 4))
      } finally {
        Flush(() => root.render(ReactNode.empty))
        g.ResizeObserver = resize
        g.MutationObserver = mutation
      }
    }
  }

  test("connection details preserve native disclosure across status changes") {
    mounted { (root, host) =>
      given cotoami.Context = cotoami.Model(new dom.URL("https://app.cotoami.local/"),
        flowInput = SectionFlowInput.Model(persistDraft = false),
        geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl))
      val states = Seq(Disabled, Connecting(Some("wait")), InitFailed("<img>"),
        Unauthorized, SessionExpired, Disconnected(None)).map(ViewConnectionStatus(_)) :+
        ViewConnectionStatus.connected
      def show(i: Int) = Flush(() => root.render(PartsNode.detailsConnectionStatus(states(i))))
      show(0)
      val details = host.querySelector("details.node-status")
      details.setAttribute("open", "")
      val summary = details.querySelector("summary").asInstanceOf[dom.HTMLElement]
      summary.focus()
      for ((icon, i) <- Seq("link_off", "", "error", "error", "error",
        "do_not_disturb_on", "link").zipWithIndex) {
        show(i)
        assert((host.querySelector("details") eq details) && details.hasAttribute("open"))
        assert(dom.document.activeElement eq summary)
        assert(summary.querySelector(".name").textContent == states(i).title)
        assert(summary.firstElementChild.textContent == icon)
        assert((summary.querySelector(".busy[aria-busy=true]") != null) == (i == 1))
        assert(details.classList.contains("no-message") == states(i).message.isEmpty)
        assert(Option(details.querySelector("p.message")).map(_.textContent) == states(i).message)
        assert(states(i).onlyIfNotConnected.isEmpty == (i == 6))
      }
    }
  }
}
