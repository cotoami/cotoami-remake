package cotoami.subparts

import cotoami.{Context, ModelessState}
import cotoami.models.*
import cotoami.repository.Root
import marubinotto.react.FunctionalComponent
import SectionTimeline.Row

/** Test-only. Keep the entity dependencies of the real article, including
  * both root lookups used by pin/repost permissions, even for missing IDs.
  */
private[subparts] object TimelineProjection {
  private case class Inputs(
      time: Time, i18n: I18n, resourceDir: Option[String],
      databaseFolder: Option[String], uiState: Option[UiState],
      repo: Root, geomap: SectionGeomap.Model, modeless: ModelessState
  ) extends Context {
    def hasOwnerPassword = sys.error("unexpected password dependency")
    def stockBrowser = sys.error("unexpected browser dependency")
  }

  def project(row: Row): Row = {
    val ctx = row.context
    val r = ctx.repo
    val id = row.coto.id
    val parents = r.itos.to(id).iterator.map(_.sourceCotoId)
    val roots = Iterator(r.currentCotonoma, r.currentNodeRootCotonoma).flatten.map(_.cotoId)
    val ids = Iterator(id, row.post.id) ++ row.coto.repostOfId.iterator ++ parents ++ roots
    val entities = ids.flatMap(k => r.cotos.get(k).map(k -> _)).toMap
    // Copy only article dependencies. Copying Root wholesale kept unrelated
    // graph processing sets reachable through every memoized row.
    val repo = Root(
      nodes = r.nodes,
      cotonomas = r.cotonomas,
      cotos = r.cotos.copy(map = entities),
      itos = r.itos,
      deleting = r.deleting.filter(_ == id),
      pinning = r.pinning.filter(_ == id)
    )
    row.copy(context = Inputs(ctx.time, ctx.i18n, ctx.resourceDir, ctx.databaseFolder,
      ctx.uiState, repo, ctx.geomap, ctx.modeless))
  }

  def equal(a: Row, b: Row): Boolean = {
    val left = a.context.asInstanceOf[Inputs]
    val r = left.repo
    val old = r.cotos.map
    val next = b.context.repo.cotos.map
    // Compare by identity, then normalize just this dependency so the
    // remaining checks stay identical to the production predicate.
    old.size == next.size && old.forall((k, v) => next.get(k).exists(_ eq v)) &&
      a.copy(context = left.copy(repo = r.copy(cotos = r.cotos.copy(map = next)))).reusable(b)
  }

  lazy val article = FunctionalComponent.memo[Row](equal)(row => SectionTimeline.articleRow(row))
}
