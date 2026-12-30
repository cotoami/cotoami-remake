package marubinotto.react

import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import marubinotto.rendering.TimelineFixture.*
import html.*

@js.native
@JSImport("react", "memo")
private object MemoRow extends js.Object {
  def apply(
      component: js.Function1[js.Dynamic, js.Any],
      equal: js.Function2[js.Dynamic, js.Dynamic, Boolean]
  ): js.Object = js.native
}

// Test the row boundary before changing the shared facade or the app.
class TimelineMemoSpec extends ReactMount {
  private case class Row(
      post: Post,
      selected: Boolean,
      author: String,
      label: String,
      dispatch: Msg => Unit
  )

  for (memoized <- Seq(false, true)) {
    test(s"keyed Timeline row construction and invalidation (memoized=$memoized)") {
      mounted { (root, host) =>
        var built = Vector.empty[String]
        var messages = Vector.empty[Msg]
        var dispatch: Msg => Unit = msg => messages :+= msg
        var model = initial
        var authors = Map("a" -> "Alice")
        var label = "Select"

        def props(p: js.Dynamic): Row = p.__.asInstanceOf[Row]
        val renderRow = React.component[js.Dynamic] { p =>
          val row = props(p)
          built :+= row.post.id
          article(data - "post" := row.post.id)(
            row.post.text,
            row.author,
            button(onClick := (_ => row.dispatch(Msg.Select(row.post.id))))(row.label),
            Option.when(row.selected)(span()("Selected"))
          )
        }
        val kind =
          if (memoized) MemoRow(renderRow, (a, b) => props(a) == props(b))
          else renderRow

        def render(changed: String*): Unit = {
          built = Vector.empty
          val rows = model.posts.map { post =>
            val row = Row(
              post,
              model.selected.contains(post.id),
              authors.getOrElse(post.id, ""),
              label,
              dispatch
            )
            React.createElement(
              kind,
              js.Dynamic.literal(key = post.id, __ = row.asInstanceOf[js.Any])
            )
          }
          Flush(() => root.render(section()(rows*)))
          assert(built == (if (memoized) changed.toVector else model.posts.map(_.id)))
        }
        def first = host.querySelector("[data-post='a']")
        render("a", "b", "c")
        val original = first
        model = update(model, Msg.QueryInput("unrelated"))
        render()
        model = update(model, Msg.Select("a"))
        render("a")
        assert(first.textContent.contains("Selected"))
        model = update(model, Msg.Select("b"))
        render("a", "b")
        assert(!first.textContent.contains("Selected"))
        model = update(model, Msg.Edit("a", "Edited"))
        render("a")
        authors = authors.updated("a", "Bob")
        render("a")
        assert(first.textContent.contains("EditedBob"))
        label = "選択"
        render("a", "b", "c")
        assert(first.querySelector("button").textContent == label)
        model = update(model, Msg.MoveToFront("c"))
        render()
        assert(first == original)
        assert(host.querySelector("article").getAttribute("data-post") == "c")
        model = update(model, Msg.Prepend(Post("d", "Fourth")))
        render("d")
        assert(first == original)
        var replacement = Vector.empty[Msg]
        dispatch = msg => replacement :+= msg
        render("d", "c", "a", "b")
        first.querySelector("button").asInstanceOf[dom.html.Button].click()
        assert(messages.isEmpty && replacement == Vector(Msg.Select("a")))
      }
    }
  }
}
