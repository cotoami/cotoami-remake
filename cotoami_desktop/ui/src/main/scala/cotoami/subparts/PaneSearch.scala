package cotoami.subparts

import marubinotto.fui.toCmd
import scala.concurrent.duration.DurationInt

import scala.util.chaining._

import marubinotto.react.{ReactNode, VDomHost}
import marubinotto.vdom.html as v
import marubinotto.react.html._
import com.softwaremill.quicklens._

import marubinotto.fui.Cmd
import marubinotto.components.{materialSymbol, ScrollArea}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, PaginatedIds, Scope}
import cotoami.repository.Root
import cotoami.backend.{ErrorJson, PaginatedCotos}
import cotoami.subparts.modeless.ModelessCoto

object PaneSearch {

  final val PaneName = "PaneSearch"
  final val DefaultWidth = 500

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      queryInput: String = "",
      // To clear the uncontrolled input value by incrementing this key
      queryInputKey: Int = 0,
      // To avoid rendering old results unintentionally
      fetchNumber: Int = 0,
      // Search results
      executedQuery: Option[String] = None,
      cotoIds: PaginatedIds[Coto] = PaginatedIds(),
      // State
      imeActive: Boolean = false,
      loading: Boolean = false
  ) {
    def active: Boolean = !queryInput.isBlank()

    def inputQuery(query: String): (Model, Cmd[AppMsg]) =
      if (query.isBlank())
        (
          copy(
            queryInput = query,
            executedQuery = None,
            cotoIds = PaginatedIds(),
            loading = false
          ),
          Cmd.none
        )
      else {
        if (imeActive)
          (copy(queryInput = query), Cmd.none)
        else
          copy(queryInput = query)
            .fetchFirst(debounce = true)
      }

    def clear: Model =
      copy(
        queryInput = "",
        queryInputKey = queryInputKey + 1,
        fetchNumber = 0,
        executedQuery = None,
        cotoIds = PaginatedIds(),
        loading = false
      )

    def fetchFirst: (Model, Cmd[AppMsg]) = fetchFirst(debounce = false)

    private def fetchFirst(debounce: Boolean): (Model, Cmd[AppMsg]) =
      fetching.pipe { model =>
        (model, fetch(queryInput, 0, model.fetchNumber, debounce))
      }

    def fetchMore: (Model, Cmd[AppMsg]) =
      if (loading)
        (this, Cmd.none)
      else
        cotoIds.nextPageIndex.map(i =>
          fetching.pipe { model =>
            (model, fetch(queryInput, i, model.fetchNumber))
          }
        ).getOrElse((this, Cmd.none)) // no more

    private def fetching: Model =
      copy(fetchNumber = fetchNumber + 1, loading = true)

    def appendPage(
        cotos: PaginatedCotos,
        query: String,
        fetchNumber: Int
    ): Model =
      this
        .modify(_.cotoIds).using(_.appendPage(cotos.page))
        .modify(_.executedQuery).setTo(Some(query))
        .modify(_.fetchNumber).setTo(fetchNumber)
        .modify(_.loading).setTo(false)

    def cotos(repo: Root): Seq[Coto] =
      cotoIds.order.map(repo.cotos.get).flatten
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.PaneSearchMsg(this)
  }

  object Msg {
    case class QueryInput(query: String) extends Msg
    case object ClearQuery extends Msg
    case object ImeCompositionStart extends Msg
    case class ImeCompositionEnd(query: String) extends Msg
    case object FetchMore extends Msg
    case class Fetched(
        number: Int,
        query: String,
        result: Either[ErrorJson, PaginatedCotos]
    ) extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Root, Cmd[AppMsg]) = {
    val default = (model, context.repo, Cmd.none)
    msg match {
      case Msg.QueryInput(query) =>
        model.inputQuery(query).pipe { case (model, cmd) =>
          default.copy(_1 = model, _3 = cmd)
        }

      case Msg.ClearQuery => default.copy(_1 = model.clear)

      case Msg.ImeCompositionStart =>
        default.copy(_1 = model.copy(imeActive = true))

      case Msg.ImeCompositionEnd(query) =>
        model
          .copy(imeActive = false)
          .inputQuery(query)
          .pipe { case (model, cmd) =>
            default.copy(_1 = model, _3 = cmd)
          }

      case Msg.FetchMore =>
        model.fetchMore.pipe { case (model, cmd) =>
          default.copy(_1 = model, _3 = cmd)
        }

      case Msg.Fetched(number, query, Right(cotos)) =>
        if (number == model.fetchNumber)
          default.copy(
            _1 = model.appendPage(cotos, query, number),
            _2 = context.repo.importFrom(cotos)
          )
        else
          default

      case Msg.Fetched(_, query, Left(e)) =>
        default.copy(
          _1 = model.copy(loading = false),
          _3 = cotoami.error(s"Couldn't search cotos by [${query}].", e)
        )
    }
  }

  private def fetch(
      query: String,
      pageIndex: Double,
      fetchNumber: Int,
      debounce: Boolean = false
  ): Cmd[AppMsg] =
    if (!query.isBlank()) {
      val cmd = PaginatedCotos.search(
        query,
        Scope.All,
        false,
        pageIndex
      ).toCmd.map(Msg.Fetched(fetchNumber, query, _).into)
      if (debounce) cmd.debounce("PaneSearch.query", 200.millis) else cmd
    } else
      Cmd.none

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    ArticleLists.current match {
      case Some(lists) => PanelNodes.sectionHost(("search header-and-body fill", content(model, lists)))
      case None => legacy(model)
    }

  private[subparts] def content(model: Model, lists: ArticleLists) =
    v.group()(
      v.header()(titleView(model)),
      v.div(v.className := "coto-flow body")(lists.search(model))
    )

  private def titleView(model: Model) =
    v.span(v.className := "title")(
      PanelNodes.icon("search"),
      v.span(v.className := "query")(model.executedQuery.getOrElse(""))
    )

  private def legacy(model: Model)(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    section(className := "search header-and-body fill")(
      if (PanelBuild.searchHeader)
        VDomHost.header(titleView(model))
      else
        header()(
          span(className := "title")(
            materialSymbol("search"),
            span(className := "query")(model.executedQuery)
          )
        ),
      div(className := "coto-flow body")(
        ScrollArea(
          onScrollToBottom = Some(() => dispatch(Msg.FetchMore))
        )(
          (
            model.cotos(context.repo).map(sectionCoto) :+
              div(
                className := "more",
                aria - "busy" := model.loading.toString()
              )()
          )*
        )
      )
    )
  }

  private def sectionCoto(
      coto: Coto
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val repo = context.repo
    section(className := "coto flow-entry")(
      PartsCoto.article(coto, dispatch)(
        ToolbarCoto(coto),
        PartsCoto.ulParents(
          repo.parentsOf(coto.id),
          ModelessCoto.Msg.Open(_),
          true
        ),
        header()(
          PartsCoto.divAttributes(coto),
          PartsCoto.addressRemoteAuthor(coto)
        ),
        div(className := "body")(
          PartsCoto.divContent(coto)
        ),
        PartsCoto.articleFooter(coto),
        PartsCoto.divOpenDetailsButton(coto, ModelessCoto.Msg.Open(_))
      )
    )
  }
}
