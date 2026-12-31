package cotoami.subparts

import cats.effect.{Deferred, IO}
import cats.effect.unsafe.implicits.global
import cotoami.{Main, Model, Msg}
import cotoami.backend.*
import cotoami.models.Id
import marubinotto.fui.*
import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.JSConverters.*
import TimelineReplay.*

object DeliveryProbe {
  private given scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor
  private def mark(stage: String): Unit = js.Dynamic.global.runtimeMark(stage)

  def main(args: Array[String]): Unit = {
    val create: js.Function4[dom.Element,String,Int,Boolean,js.Promise[js.Dynamic]] =
      (host,lane,n,mixed) => open(host,lane,n,mixed).unsafeToFuture().toJSPromise
    js.Dynamic.global.globalThis.openDelivery = create
  }

  private def open(host: dom.Element, lane: String, n: Int, mixed: Boolean): IO[js.Dynamic] = {
    val posts = Vector.tabulate(n)(post)
    val first = posts.head
    val m = model(posts)
    val initial = m.copy(flowInput = SectionFlowInput.Model(persistDraft = false),
      timeline = posts.foldRight(m.timeline)((p,t) => t.post(p.id)))
    val gate = Deferred.unsafe[IO,Unit]
    def produce(id: String) = gate.get *> IO {
      js.Dynamic.global.produced(id)
      id
    }
    val cmd = if (mixed) produce("cmd").toCmd else Cmd.none
    val sub = if (mixed) Sub.Impl("feed",fs2.Stream.eval(produce("sub"))) else Sub.Empty
    val empty = CotosRelatedData(js.Dynamic.literal(posted_in = js.Array[String](),
      as_cotonomas = js.Array[String]()).asInstanceOf[CotosRelatedDataJson],js.Array())
    def message(id: String, state: Model): Msg = id.takeWhile(_ != '-') match {
      case "select" => Msg.Select(first.id)
      case "clear" => Msg.Deselect(first.id)
      case "edit" | "base" =>
        val c = if (id.startsWith("edit")) first.copy(content = Some("Edited"), updatedAtUtcIso = date + ".1") else first
        Msg.CotoUpdated(Right(CotoDetails(js.Dynamic.literal(itos = js.Array[String]())
          .asInstanceOf[CotoDetailsJson],c,js.Array(),empty)))
      case "cmd" | "sub" =>
        val c = if (id == "cmd") post(n).copy(postedInId = Some(Id("room"))) else post(n+1)
        Msg.BackendChange(Right(ChangelogEntry(state.repo.lastChangeNumber + 1,
          DecodedChange.CreateCoto(c))))
      case _ => SectionFlowInput.Msg.CotoFormMsg(EditorCoto.CotoForm.Msg.ContentInput(id)).into
    }
    val slice = TimelineSlice(lane)
    val destination: cotoami.Into[Msg] => Unit = _ => ()
    var last = initial
    def mount[V](renderer: Renderer[V], draw: Frame => V) = {
      val measured: Renderer[V] = el => renderer(el).map { render =>
        v => { render(v); mark("returned") }
      }
      Browser.mountWith(host,measured) { _ =>
        ViewProgram[Model,String,V](
          _ => (initial,cmd),
          (s,_) => {
            mark("view")
            val result = draw(Frame(s,s.timeline.cotoIds.order.toVector,destination))
            mark("built")
            result
          },
          (id,s) => {
            mark("update")
            val next = Main.update(message(id,s),s)._1
            last = next
            mark("reduced")
            (next,Cmd.none)
          },
          _ => { mark("subscriptions"); sub })
      }.allocated.map { (runtime, release) =>
        js.Dynamic.literal(
          send = ((id: String) => runtime.dispatch(id)): js.Function1[String,Unit],
          start = (() => gate.complete(()).unsafeRunAndForget()): js.Function0[Unit],
          verify = ((draft: String) => {
            val ids = posts.map(_.id)
            val expected = if (mixed) post(n).id +: ids else ids
            require(last.timeline.cotoIds.order == expected && !last.repo.cotos.anySelected)
            require(last.repo.cotos.get(first.id).contains(first))
            if (mixed) {
              require(last.repo.cotos.contains(post(n+1).id))
              require(last.flowInput.form.asInstanceOf[EditorCoto.CotoForm.Model].contentInput == draft)
            }
          }): js.Function1[String,Unit],
          close = (() => (release *> IO {
            slice.queue.stop()
            require(slice.markdown.viewer.live == 0)
          }).unsafeToFuture().toJSPromise): js.Function0[js.Promise[Unit]])
      }
    }
    if (lane == "react") mount(Renderer.react, _.control)
    else mount(Renderer.vdom,slice.apply)
  }
}
