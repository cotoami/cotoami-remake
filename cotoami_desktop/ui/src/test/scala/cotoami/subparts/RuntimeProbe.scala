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
    LoadProbe.install()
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

// IDs for local work travel with the actual Work object in the disposable link.
object LoadProbe {
  private given scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor
  private def mark(stage: String): Unit = js.Dynamic.global.runtimeMark(stage)
  private case class State(count: Int = 0, open: Boolean = true, value: String = "")

  def install(): Unit = {
    val create: js.Function2[dom.Element, Boolean, js.Promise[js.Dynamic]] =
      (host, producers) => open(host, producers).unsafeToFuture().toJSPromise
    js.Dynamic.global.globalThis.openLoad = create
  }

  private def open(host: dom.Element, producers: Boolean): IO[js.Dynamic] = {
    val gate = cats.effect.Deferred.unsafe[IO,Unit]
    def result(id: String) = gate.get *> IO {
      js.Dynamic.global.produced(id)
      id
    }
    val init = if (producers) Cmd.Batch.fromSeq((1 to 10).map(i => result(s"cmd$i").toCmd))
      else Cmd.none
    val sub = if (producers) Sub.Impl("feed",
      fs2.Stream.emits(1 to 10).covary[IO].evalMap(i => result(s"sub$i"))) else Sub.Empty
    var submit: Local.Submit[Int] = _ => ()
    var stale: Local.Submit[Int] = _ => ()
    val kind = Local.Kind[Int]()
    val renderer: Renderer[VNode] = el => Renderer.vdom(el).map { render =>
      node => { render(node); mark("commit") }
    }
    Browser.mountWith(host,renderer) { enqueue =>
      ViewProgram[State,String,VNode](
        _ => (State(),init),
        (s,send) => {
          mark("view")
          val node = html.div()(
            html.input(html.value := s.value, html.onInput := (e =>
              send(e.target.asInstanceOf[dom.html.Input].value))),
            html.span()(s.count,"/"),
            if (!s.open) VNode.Empty else kind(0,enqueue) { (n,next) =>
              submit = next
              html.button()(n)
            })
          mark("built")
          node
        },
        (id,s) => {
          mark("update")
          if (id.startsWith("remove")) stale = submit
          (State(s.count+1,!id.startsWith("remove"),
            if (id.startsWith("input")) id else s.value), Cmd.none)
        },
        _ => { mark("done"); sub }
      )
    }.allocated.map { (runtime, release) =>
      js.Dynamic.literal(
        send = ((id: String) => {
          if (id.startsWith("local")) submit(_ + 1)
          else if (id.startsWith("equal")) submit(identity)
          else if (id.startsWith("stale")) stale(_ + 1)
          else runtime.dispatch(id)
        }): js.Function1[String,Unit],
        start = (() => gate.complete(()).unsafeRunAndForget()): js.Function0[Unit],
        close = (() => release.unsafeToFuture().toJSPromise): js.Function0[js.Promise[Unit]]
      )
    }
  }
}
