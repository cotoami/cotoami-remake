package marubinotto.examples

import marubinotto.vdom.Controller
import org.scalajs.dom
import scala.scalajs.js

/** Delayed factory and per-instance operations. The factory gives each attempt
  * a private child so even a late remove cannot empty the next map's host.
  */
object MapSession {
  trait Resource {
    def listen(ready: () => Unit, fail: () => Unit, event: String => Unit): Unit
    def perform(name: String, argument: String): Unit
    def remove(): Unit
  }
  type Factory = (dom.Element, Resource => Unit, () => Unit) => Unit
  case class Props(generation: Int, camera: String, bounds: String,
      markers: String, focus: String, applyCamera: Int = 0, fit: Int = 0,
      refresh: Int = 0, updateMarker: Int = 0, close: Int = 0)

  def kind(factory: Factory) = Controller.Kind[Props,String] { (host,_,send) =>
    new Controller.Instance[Props] {
      private var current = Option.empty[Attempt]
      private var latest = Option.empty[Props]

      private class Attempt {
        val node = host.ownerDocument.createElement("div")
        var resource = Option.empty[Resource]
        var ready = false
        var applied = Option.empty[Props]
        def live = current.contains(this)
        def release(): Unit = {
          current = None
          node.remove()
          val old = resource
          resource = None
          old.foreach(_.remove())
        }
        def fail(): Unit = if (live) {
          release()
          send("failed")
        }
        def created(map: Resource): Unit =
          if (!live) map.remove()
          else {
            resource = Some(map)
            map.listen(() => if (live) { ready = true; sync() },
              () => fail(), e => if (live && ready) send(e))
          }
        def sync(): Unit = if (live && ready) {
          val p = latest.get
          val old = applied
          applied = Some(p)
          def run(name: String, arg: String): Unit =
            if (live) resource.foreach(_.perform(name,arg))
          def requested(token: Props => Int) =
            token(p) > old.fold(0)(token)
          if (requested(_.fit)) run("fit",p.bounds)
          else if (old.isEmpty || requested(_.applyCamera)) run("camera",p.camera)
          if (old.forall(_.markers != p.markers) || requested(_.refresh))
            run("markers",p.markers)
          else if (requested(_.updateMarker)) run("update",p.markers)
          if (old.forall(_.focus != p.focus)) run("focus",p.focus)
          if (requested(_.close)) run("close","")
        }
      }
      def mount(p: Props): Unit = update(p)
      def update(p: Props): Unit = {
        val replace = latest.forall(_.generation != p.generation)
        latest = Some(p)
        if (replace) {
          dispose()
          val attempt = new Attempt
          current = Some(attempt)
          host.appendChild(attempt.node)
          factory(attempt.node,attempt.created,() => attempt.fail())
        } else current.foreach(_.sync())
      }
      def dispose(): Unit = current.foreach(_.release())
    }
  }

  private val browser = kind { (node,success,failure) =>
    val created: js.Function1[js.Dynamic,Unit] = map => success(new Resource {
      def listen(ready: () => Unit, fail: () => Unit, event: String => Unit): Unit = {
        map.listen(ready: js.Function0[Unit], fail: js.Function0[Unit],
          event: js.Function1[String,Unit])
        ()
      }
      def perform(name: String, argument: String): Unit = { map.perform(name,argument); () }
      def remove(): Unit = { map.remove(); () }
    })
    js.Dynamic.global.createProbeMap(node,created,failure: js.Function0[Unit])
    ()
  }

  def bind(p: js.Dynamic) = browser.bind(Props(
    p.generation.asInstanceOf[Int],p.camera.asInstanceOf[String],
    p.bounds.asInstanceOf[String],p.markers.asInstanceOf[String],
    p.focus.asInstanceOf[String],p.cameraId.asInstanceOf[Int],
    p.fit.asInstanceOf[Int],p.refresh.asInstanceOf[Int],
    p.markerId.asInstanceOf[Int],p.close.asInstanceOf[Int]))(s => { p.receive(s); () })
}
