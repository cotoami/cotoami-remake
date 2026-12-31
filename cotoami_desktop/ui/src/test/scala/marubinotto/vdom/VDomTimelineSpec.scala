package marubinotto.vdom

import scala.concurrent.Future
import marubinotto.rendering.{MountedTimeline, TimelineScenarios}
import marubinotto.rendering.TimelineFixture.*
import html.*

class VDomTimelineSpec extends TimelineScenarios {
  protected def withTimeline(run: MountedTimeline => Unit) =
    Future.successful(Environment { (root, host) =>
      run(new MountedTimeline {
        val container = host
        def render(model: Model, dispatch: Msg => Unit): Unit =
          root.render(timeline(model, dispatch))
        def unmount(): Unit = root.unmount()
      })
      succeed
    })

  private def timeline(model: Model, dispatch: Msg => Unit): VNode =
    section()(
      input(
        attr("type") := "search",
        key := model.queryInputKey.toString,
        value := model.query,
        onInput := (e => dispatch(Msg.QueryInput(e.currentTarget.asInstanceOf[org.scalajs.dom.html.Input].value)))
      ),
      Option.when(model.query.nonEmpty) {
        button(className := "clear", onClick := (_ => dispatch(Msg.ClearQuery)))(
          "Clear"
        )
      },
      div()(
        model.posts.map { post =>
          article(key := post.id, attr("data-post") := post.id)(
            button(onClick := (_ => dispatch(Msg.Select(post.id))))(post.text),
            Option.when(model.selected.contains(post.id)) {
              span(className := "selected")("Selected")
            }
          )
        }
      )
    )
}
