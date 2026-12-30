package marubinotto.react

import scala.scalajs.js
import marubinotto.rendering.{MountedTimeline, TimelineScenarios}
import marubinotto.rendering.TimelineFixture.*
import html.*

class ReactTimelineSpec extends ReactMount with TimelineScenarios {
  protected def withTimeline(run: MountedTimeline => Unit) =
    mounted { (root, host) =>
      // React DOM loads before jsdom and uses its legacy focus shim.
      val prototype = js.Dynamic.global.window.HTMLInputElement.prototype
      prototype.attachEvent = (() => ()): js.Function0[Unit]
      prototype.detachEvent = (() => ()): js.Function0[Unit]
      run(new MountedTimeline {
        val container = host
        def render(model: Model, dispatch: Msg => Unit): Unit =
          Flush(() => root.render(timeline(model, dispatch)))
        def unmount(): Unit = Flush(() => root.unmount())
      })
    }

  private def timeline(model: Model, dispatch: Msg => Unit): ReactNode =
    section()(
      input(
        `type` := "search",
        key := model.queryInputKey.toString,
        defaultValue := model.query,
        onInput := (e => dispatch(Msg.QueryInput(e.currentTarget.value)))
      ),
      Option.when(model.query.nonEmpty) {
        button(className := "clear", onClick := (_ => dispatch(Msg.ClearQuery)))(
          "Clear"
        )
      },
      div()(
        model.posts.map { post =>
          article(key := post.id, data - "post" := post.id)(
            button(onClick := (_ => dispatch(Msg.Select(post.id))))(post.text),
            Option.when(model.selected.contains(post.id)) {
              span(className := "selected")("Selected")
            }
          )
        }*
      )
    )
}
