package cotoami.subparts

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import cotoami.{Into, Msg}
import marubinotto.components.MotionList
import marubinotto.fui.{Browser, Cmd, Program, Renderer}
import marubinotto.react.ReactNode
import org.scalajs.dom
import scala.scalajs.js

/** One real runtime per mount. The fixture owns its media URL like the repository. */
object TimelineWebKitProbe {
  import TimelineReplay.*
  private val api = js.Dynamic.global.globalThis

  // Compare a callback created outside the scope containing the finalizer
  // with the inline callback below. Both dispatch to the same Runtime.
  @scala.noinline
  private def isolated(runtime: marubinotto.fui.Runtime[Int, Int]): js.Function1[Int, Unit] =
    (step: Int) => runtime.dispatch(step)

  @scala.noinline
  private def gated(dispatch: Int => Unit): js.Function1[Int, Unit] =
    (step: Int) => dispatch(step)

  private def mount(host: dom.Element, image: dom.Blob): js.Promise[Unit] = {
    val photo = post(0).copy(mediaBlob = Some((image, "image/svg+xml")), summary = Some("fold"))
    val diagram = post(199).copy(content = Some("```mermaid\ngraph TD\nA-->B\n```"))
    val initial = Vector.tabulate(200)(post).updated(0, photo).updated(199, diagram)
    val send: Into[Msg] => Unit = _ => api.delivered()
    val owner = Browser.mountWith[Int, Int, ReactNode](host, Renderer.react) { enqueue =>
      val view = new TimelineView(work => { api.enqueued(); enqueue(work) })
      Program[Int, Int](
        _ => (0, Cmd.none),
        (step, dispatch) => {
          if (step == 0) {
            // Keep each reference separate. A closure calling runtime.dispatch
            // owns the handle, unlike the gate actually passed to the view.
            api.track("gate", dispatch.asInstanceOf[js.Any])
            api.track("enqueue", enqueue.asInstanceOf[js.Any])
            api.track("view", view.asInstanceOf[js.Any])
            api.changeRows = gated(dispatch)
            api.timelinePaths.gate = dispatch.asInstanceOf[js.Any]
            api.timelinePaths.enqueue = enqueue.asInstanceOf[js.Any]
            api.timelinePaths.view = view.asInstanceOf[js.Any]
          }
          val edited = initial.updated(1, post(1).copy(content = Some(s"revision-$step")))
          val rows = if (step > 20) post(201) +: edited else edited
          val context = model(rows)
          api.track("model", context.asInstanceOf[js.Any])
          val list = MotionList(view.posts(rows, Nil, false, SectionTimeline.Options(), day)(
            using context, send), rows.map(_.id.uuid))
          import marubinotto.react.html.*
          div(className := "scroll-viewport")(list)
        },
        (step, _) => (step, Cmd.none)
      )
    }
    owner.allocated.flatMap { (runtime, release) =>
      IO {
        api.track("runtime", runtime.asInstanceOf[js.Any])
        api.track("program", runtime.program.asInstanceOf[js.Any])
        api.timelinePaths.runtime = runtime.asInstanceOf[js.Any]
        api.timelinePaths.program = runtime.program.asInstanceOf[js.Any]
        api.timelinePaths.isolated = isolated(runtime)
        api.track("isolated", api.timelinePaths.isolated)
        api.timelinePaths.inline = ((step: Int) => runtime.dispatch(step)): js.Function1[Int, Unit]
        val stop: js.Function0[js.Promise[Unit]] = () => release.guarantee(IO(photo.revokeMediaUrl())).unsafeToPromise()
        api.disposeRows = stop
      }
    }.unsafeToPromise()
  }

  def main(args: Array[String]): Unit = {
    val start: js.Function2[dom.Element, dom.Blob, js.Promise[Unit]] = (el, blob) => mount(el, blob)
    api.mountRows = start
  }
}
