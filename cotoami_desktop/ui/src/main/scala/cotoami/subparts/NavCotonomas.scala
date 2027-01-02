package cotoami.subparts

import scala.util.chaining._

import marubinotto.react.{ReactNode, VDomHost}
import marubinotto.vdom.{VNode, html as v}
import marubinotto.react.html._

import marubinotto.optionalClasses
import marubinotto.fui.Cmd
import marubinotto.components.{materialSymbol, ScrollArea}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Cotonoma, Node, Page}
import cotoami.repository.Cotonomas
import cotoami.backend.ErrorJson

object NavCotonomas {
  final val PaneName = "NavCotonomas"
  final val DefaultWidth = 200

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      loadingRecent: Boolean = false,
      loadingSubs: Boolean = false
  ) {
    def fetchRecent(using context: Context): (Model, Cmd.One[AppMsg]) =
      (
        copy(loadingRecent = true),
        context.repo.fetchRecentCotonomas(0)
          .map(Msg.RecentFetched(_).into)
      )

    def fetchMoreRecent(using
        context: Context
    ): (Model, Cmd[AppMsg]) =
      if (loadingRecent)
        (this, Cmd.none)
      else
        context.repo.fetchMoreRecentCotonomas
          .map(cmd =>
            (
              copy(loadingRecent = true),
              cmd.map(Msg.RecentFetched(_).into)
            )
          )
          .getOrElse((this, Cmd.none))

    def fetchSubs(using context: Context): (Model, Cmd[AppMsg]) =
      (
        copy(loadingSubs = true),
        context.repo.fetchSubCotonomas(0)
          .map(Msg.SubsFetched(_).into)
      )

    def fetchMoreSubs(using
        context: Context
    ): (Model, Cmd[AppMsg]) =
      if (loadingSubs)
        (this, Cmd.none)
      else
        context.repo.fetchMoreSubCotonomas
          .map(cmd =>
            (
              copy(loadingSubs = true),
              cmd.map(Msg.SubsFetched(_).into)
            )
          )
          .getOrElse((this, Cmd.none))
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.NavCotonomasMsg(this)
  }

  object Msg {
    case object FetchMoreRecent extends Msg
    case class RecentFetched(result: Either[ErrorJson, Page[Cotonoma]])
        extends Msg
    case object FetchMoreSubs extends Msg
    case class SubsFetched(result: Either[ErrorJson, Page[Cotonoma]])
        extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Cotonomas, Cmd[AppMsg]) = {
    val default = (model, context.repo.cotonomas, Cmd.none)
    msg match {
      case Msg.FetchMoreRecent =>
        model.fetchMoreRecent.pipe { case (model, cmd) =>
          default.copy(_1 = model, _3 = cmd)
        }

      case Msg.RecentFetched(Right(page)) =>
        default.copy(
          _1 = model.copy(loadingRecent = false),
          _2 = context.repo.cotonomas.appendPageOfRecent(page)
        )

      case Msg.RecentFetched(Left(e)) =>
        default.copy(
          _1 = model.copy(loadingRecent = false),
          _3 = cotoami.error("Couldn't fetch recent cotonomas.", e)
        )

      case Msg.FetchMoreSubs =>
        model.fetchMoreSubs.pipe { case (model, cmd) =>
          default.copy(_1 = model, _3 = cmd)
        }

      case Msg.SubsFetched(Right(page)) =>
        default.copy(
          _1 = model.copy(loadingSubs = false),
          _2 = context.repo.cotonomas.appendPageOfSubs(page)
        )

      case Msg.SubsFetched(Left(e)) =>
        default.copy(
          _1 = model.copy(loadingSubs = false),
          _3 = cotoami.error("Couldn't fetch sub cotonomas.", e)
        )
    }
  }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  private[subparts] def view(model: Model, nodeTools: SectionNodeTools.Model, current: Node)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): VNode =
    v.nav(v.className := "cotonomas header-and-body fill")(
      v.header()(heading(current, nodeTools)),
      v.section(v.className := "cotonomas body")(
        ScrollArea.view(lists(model, context.repo.recentCotonomas), Some(() => dispatch(Msg.FetchMoreRecent)))))

  def apply(model: Model, nodeTools: SectionNodeTools.Model)(
      currentNode: Node
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val repo = context.repo
    val recentCotonomas = context.repo.recentCotonomas
    nav(className := "cotonomas header-and-body fill")(
      if (PanelBuild.navigation) VDomHost.header(heading(currentNode, nodeTools))
      else header()(
        if (repo.cotonomas.focused.isEmpty) {
          div(className := "cotonoma home focused")(
            materialSymbol("home"),
            currentNode.name
          )
        } else {
          a(
            className := "cotonoma home",
            title := s"${currentNode.name} home",
            onClick := (e => {
              e.preventDefault()
              dispatch(AppMsg.UnfocusCotonoma)
            })
          )(
            materialSymbol("home"),
            currentNode.name
          )
        },
        repo.nodes.focused.map(SectionNodeTools(_, nodeTools))
      ),
      section(className := "cotonomas body")(
        if (PanelBuild.navigation)
          PanelNodes.scroll(PanelNodes.Scroll(
            lists(model, recentCotonomas), Some(() => dispatch(Msg.FetchMoreRecent))
          ))
        else ScrollArea(
          onScrollToBottom = Some(() => dispatch(Msg.FetchMoreRecent))
        )(
          repo.cotonomas.focused.map(sectionCurrent(_, model)),
          Option.when(!recentCotonomas.isEmpty)(
            sectionRecent(recentCotonomas)
          ),
          div(
            className := "more",
            aria - "busy" := model.loadingRecent.toString()
          )()
        )
      )
    )
  }

  private def sectionCurrent(
      focusedCotonoma: Cotonoma,
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val repo = context.repo
    val superCotonomas = repo.superCotonomas
    section(className := "current")(
      h2()(context.i18n.text.NavCotonomas_current),
      ul(
        className := optionalClasses(
          Seq(
            ("has-super-cotonomas", superCotonomas.size > 0)
          )
        )
      )(
        li(key := "super")(
          ul(className := "super-cotonomas")(
            superCotonomas.map(liCotonoma)*
          )
        ),
        li(key := "current", className := "current-cotonoma cotonoma focused")(
          PartsCotonoma.cotonomaLabel(focusedCotonoma)
        ),
        li(key := "sub")(
          ul(className := "sub-cotonomas")(
            repo.cotonomas.subs.map(liCotonoma(_)) ++
              Option.when(
                repo.cotonomas.subIds.nextPageIndex.isDefined
              )(
                li(key := "more-button")(
                  button(
                    className := "more-sub-cotonomas default",
                    onClick := (_ => dispatch(Msg.FetchMoreSubs))
                  )(
                    materialSymbol("more_horiz")
                  )
                )
              ) ++ Option.when(model.loadingSubs)(
                li(
                  key := "more-loading",
                  className := "more",
                  aria - "busy" := "true"
                )()
              )
          )
        )
      )
    )
  }

  private def sectionRecent(
      cotonomas: Seq[Cotonoma]
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "recent")(
      h2()(context.i18n.text.NavCotonomas_recent),
      ul()(cotonomas.map(liCotonoma)*)
    )

  private def liCotonoma(
      cotonoma: Cotonoma
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    li(
      className := optionalClasses(
        Seq(
          ("focused", context.repo.cotonomas.isFocusing(cotonoma.id)),
          ("being-deleted", context.repo.beingDeleted(cotonoma.cotoId))
        )
      ),
      key := cotonoma.id.uuid
    )(
      if (context.repo.cotonomas.isFocusing(cotonoma.id)) {
        span(className := "cotonoma")(PartsCotonoma.cotonomaLabel(cotonoma))
      } else {
        a(
          className := "cotonoma",
          title := cotonoma.name,
          onClick := (e => {
            e.preventDefault()
            dispatch(AppMsg.FocusCotonoma(cotonoma))
          })
        )(
          PartsCotonoma.cotonomaLabel(cotonoma)
        )
      }
    )
  private def heading(node: Node, tools: SectionNodeTools.Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): VNode = {
    val home = v.group()(PanelNodes.icon("home"), node.name)
    v.group()(
      if (context.repo.cotonomas.focused.isEmpty)
        v.div(v.className := "cotonoma home focused")(home)
      else
        v.a(
          v.className := "cotonoma home",
          v.title := s"${node.name} home",
          v.onClick := (e => {
            e.preventDefault()
            dispatch(AppMsg.UnfocusCotonoma)
          })
        )(home),
      context.repo.nodes.focused.map(SectionNodeTools.view(_, tools))
    )
  }

  private def lists(model: Model, recent: Seq[Cotonoma])(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): VNode = {
    val repo = context.repo
    val rooms = repo.cotonomas
    def item(room: Cotonoma) = {
      val focused = rooms.isFocusing(room.id)
      val css = optionalClasses(Seq(
        ("focused", focused), ("being-deleted", repo.beingDeleted(room.cotoId))
      ))
      v.li(v.key := room.id.uuid, v.className := css)(
        if (focused) v.span(v.className := "cotonoma")(PanelNodes.label(room))
        else PanelNodes.link(room)
      )
    }
    v.group()(
      rooms.focused.map { room =>
        v.section(v.className := "current")(
          v.h2()(context.i18n.text.NavCotonomas_current),
          v.ul(v.className := (if (repo.superCotonomas.nonEmpty) "has-super-cotonomas" else ""))(
            v.li(v.key := "super")(
              v.ul(v.className := "super-cotonomas")(repo.superCotonomas.map(item))
            ),
            v.li(v.key := "current", v.className := "current-cotonoma cotonoma focused")(
              PanelNodes.label(room)
            ),
            v.li(v.key := "sub")(
              v.ul(v.className := "sub-cotonomas")(
                rooms.subs.map(item),
                Option.when(rooms.subIds.nextPageIndex.isDefined)(
                  v.li(v.key := "more-button")(
                    v.button(
                      v.className := "more-sub-cotonomas default",
                      v.onClick := (_ => dispatch(Msg.FetchMoreSubs))
                    )(PanelNodes.icon("more_horiz"))
                  )
                ),
                Option.when(model.loadingSubs)(
                  v.li(v.key := "more-loading", v.className := "more", v.ariaBusy := "true")()
                )
              )
            )
          )
        )
      },
      Option.when(recent.nonEmpty)(
        v.section(v.className := "recent")(
          v.h2()(context.i18n.text.NavCotonomas_recent),
          v.ul()(recent.map(item))
        )
      ),
      v.div(v.className := "more", v.ariaBusy := model.loadingRecent.toString)()
    )
  }
}
