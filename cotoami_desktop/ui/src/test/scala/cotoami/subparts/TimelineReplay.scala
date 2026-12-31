package cotoami.subparts

import cotoami.{Into, Model, Msg}
import cotoami.models.*
import marubinotto.react
import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

private[subparts] object TimelineReplay {
  val date = "2026-01-01T00:00:00"
  val day = java.time.LocalDate.parse("2026-01-02")
  def post(i: Int) = Coto(Id(i.toString), Id("n"), None, Id("n"),
    Some(s"Post **$i** [open](https://example.org/$i)"), None, None,
    None, None, false, None, None, date, date)

  def model(posts: Seq[Coto]) = {
    val m = Model(url = new dom.URL("https://app.cotoami.local/"),
      i18n = I18n.fromBcp47("en"), flowInput = SectionFlowInput.Model(),
      geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl))
    val r = m.repo
    val room = Cotonoma(Id("room"), Id("n"), Id("root"), "Room", date, date)
    m.copy(repo = r.copy(
      nodes = r.nodes.copy(selfSettings = Some(LocalNode(Id("n"), None, false, None))),
      cotonomas = r.cotonomas.copy(map = Map(room.id -> room), focusedId = Some(room.id)),
      cotos = r.cotos.copy(map = posts.map(p => p.id -> p).toMap)))
  }

  case class Frame(model: Model, ids: Vector[Id[Coto]], send: Into[Msg] => Unit,
      options: SectionTimeline.Options = SectionTimeline.Options(), today: java.time.LocalDate = day) {
    def rows = ids.map { id =>
      val posts = model.repo.cotos
      val post = posts.map(id)
      id.uuid -> posts.getOriginal(post).map(SectionTimeline.Row(_, post,
        options, today, model, send))
    }

    def control: react.ReactNode = render(false)
    def render(project: Boolean): react.ReactNode = {
      import react.html.*
      div(className := "posts")(rows.map { (id, row) =>
        section(className := "post flow-entry", data - "flip-id" := id)(
          row.map(r => if (project) TimelineProjection.article(TimelineProjection.project(r))
            else SectionTimeline.articleRow(r))).withKey(id)
      }*)
    }
  }

  @js.native
  @JSImport("react-dom", "flushSync")
  object Sync extends js.Function1[js.Function0[Unit], Unit] {
    def apply(f: js.Function0[Unit]): Unit = js.native
  }
}
