package cotoami.subparts

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import marubinotto.fui.*
import marubinotto.vdom.*
import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.JSConverters.*
import TimelineReplay.*

object RuntimeProbe {
  private given scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor
  private def mark(stage: String): Unit = js.Dynamic.global.runtimeMark(stage)

  def main(args: Array[String]): Unit = {
    val create: js.Function3[dom.Element, String, Int, js.Promise[js.Dynamic]] =
      (host, lane, n) => open(host, lane, n).unsafeToFuture().toJSPromise
    js.Dynamic.global.globalThis.openRuntime = create
  }

  private def open(host: dom.Element, lane: String, n: Int): IO[js.Dynamic] = {
    val posts = Vector.tabulate(n.max(1))(post)
    val first = posts.head
    val m = model(posts)
    val cotos = m.repo.cotos
    var messages = Vector.empty[cotoami.Msg]
    val base = Frame(m, posts.map(_.id), msg => messages :+= msg.into)
    def change(next: cotoami.repository.Cotos) =
      base.copy(model = m.copy(repo = m.repo.copy(cotos = next)))
    val frames = Map(
      "base" -> base, "clear" -> base, "skip" -> base,
      "same" -> base.copy(),
      "select" -> change(cotos.select(first.id)),
      "edit" -> change(cotos.copy(map = (cotos.map - first.id)
        .updated(first.id, first.copy(content = Some("Edited"))))),
      "swap" -> base.copy(send = msg => messages :+= msg.into)
    )
    val slice = TimelineSlice(lane.split("-").last)
    def build(f: Frame): VNode = {
      mark("view")
      val node = slice(f)
      mark("built")
      node
    }
    def port(send: String => Unit, release: IO[Unit]): js.Dynamic =
      js.Dynamic.literal(
        send = ((op: String) => send(op)): js.Function1[String, Unit],
        close = (() => (release *> IO {
          slice.reset()
          slice.queue.stop()
          require(slice.markdown.viewer.live == 0 && messages.isEmpty)
        }).unsafeToFuture().toJSPromise): js.Function0[js.Promise[Unit]]
      )
    if (lane.startsWith("direct")) IO {
      val root = new Root(host)
      root.render(build(base))
      port(op => {
        root.render(build(frames(op)))
        mark("commit")
        mark("done")
      }, IO(root.unmount()))
    } else {
      val counter = Local.Kind[Int]()
      var submit: Local.Submit[Int] = _ => ()
      var count = 0
      val renderer: Renderer[VNode] = el => Renderer.vdom(el).map { render =>
        node => { render(node); mark("commit") }
      }
      Browser.mountWith(host, renderer) { enqueue =>
        ViewProgram[Frame, String, VNode](
          _ => (base, Cmd.none),
          (f, _) => if (n > 0) build(f) else {
            mark("view")
            val node = counter(0, enqueue) { (local, send) =>
              submit = send
              html.div()(s"$count/$local")
            }
            mark("built")
            node
          },
          (op, _) => {
            mark("update")
            count += 1
            (if (n == 0) base.copy() else frames(op), Cmd.none)
          },
          _ => { mark("done"); Sub.Empty },
          skipUnchanged = true
        )
      }.allocated.map { (runtime, release) =>
        port(op => if (op == "local") submit(_ + 1) else runtime.dispatch(op), release)
      }
    }
  }
}
