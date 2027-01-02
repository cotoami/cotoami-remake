package cotoami.subparts.modals

import marubinotto.fui.toCmd
import scala.util.chaining._
import scala.scalajs.js

import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.fui.Cmd
import marubinotto.components.{materialSymbol, ScrollArea}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, Cotonoma, Id, Node}
import cotoami.repository.{Cotonomas, Nodes, Root}
import cotoami.backend.{CotoBackend, CotonomaBackend, ErrorJson}
import cotoami.subparts.{Modal, PartsCoto, PartsNode, SelectCotonoma}
import cotoami.subparts.SelectCotonoma.{
  CotonomaOption,
  ExistingCotonoma,
  NewCotonoma
}

import cotoami.subparts.{PanelBuild, PanelNodes}
import marubinotto.vdom.html as v

object ModalRepost {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      coto: Coto,
      originalCoto: Coto,
      alreadyPostedIn: Seq[Cotonoma],
      query: String = "",
      options: Seq[CotonomaOption] = Seq.empty,
      pending: Option[SelectCotonoma.Search] = None,
      dest: Option[CotonomaOption] = None,
      reposting: Boolean = false,
      error: Option[String] = None
  ) {
    def targetNodeIds(repo: Root): js.Array[Id[Node]] =
      js.Array(
        // You can always repost a coto to the self node.
        repo.nodes.selfId,
        // You can repost a coto to the same node in which the coto has posted
        // only if you have a permission to write to the node.
        Option.when(repo.nodes.isWritable(coto.nodeId))(coto.nodeId)
      ).flatten.distinct

    def readyToRepost: Boolean = dest.isDefined
  }

  object Model {
    def apply(coto: Coto, repo: Root): Option[Model] =
      repo.cotos.getOriginal(coto) match {
        case Some(originalCoto) =>
          Some(Model(coto, originalCoto, repo.cotonomas.posted(originalCoto)))
        case _ => None
      }
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.RepostMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case class CotonomaQueryInput(query: String) extends Msg
    case class CotonomasFetched(
        request: SelectCotonoma.Search,
        result: Either[ErrorJson, js.Array[Cotonoma]]
    ) extends Msg
    case class CotonomaSelected(cotonoma: Option[CotonomaOption]) extends Msg
    case object Repost extends Msg
    case class CotonomaCreated(result: Either[ErrorJson, (Cotonoma, Coto)])
        extends Msg
    case class Reposted(result: Either[ErrorJson, (Coto, Coto)]) extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Cotonomas, Cmd[AppMsg]) = {
    val default = (model, context.repo.cotonomas, Cmd.none)
    msg match {
      case Msg.CotonomaQueryInput(query) =>
        val request = new SelectCotonoma.Search(query)
        if (query.isBlank())
          default.copy(_1 = model.copy(query = query, options = Seq.empty, pending = None))
        else
          default.copy(
            _1 = model.copy(query = query, options = Seq.empty, pending = Some(request), error = None),
            _3 = CotonomaBackend.fetchByPartial(
              query,
              Some(model.targetNodeIds(context.repo))
            ).toCmd.map(Msg.CotonomasFetched(request, _).into)
          )

      case Msg.CotonomasFetched(request, _) if !model.pending.contains(request) =>
        default

      case Msg.CotonomasFetched(request, Right(cotonomas)) =>
        val query = request.query
        // If there are no cotonomas whose name is the same as the `query`,
        // add an option to create a new cotonoma with such a name and
        // repost the coto to it.
        val newCotonoma =
          model.targetNodeIds(context.repo).map(nodeId =>
            if (
              !cotonomas.exists(cotonoma =>
                cotonoma.name == query && cotonoma.nodeId == nodeId
              )
            )
              Some(new NewCotonoma(query, nodeId))
            else
              None
          ).flatten
        val prefixMatches =
          cotonomas.map(cotonoma =>
            new ExistingCotonoma(
              cotonoma,
              // Disable an option in which the coto has been already posted
              model.alreadyPostedIn.exists(_.id == cotonoma.id)
            )
          )
        default.copy(
          _1 = model.copy(
            options = (newCotonoma ++ prefixMatches).toSeq,
            pending = None
          )
        )

      case Msg.CotonomasFetched(_, Left(e)) =>
        default.copy(
          _1 = model.copy(
            error = Some(e.default_message),
            options = Seq.empty,
            pending = None
          )
        )

      case Msg.CotonomaSelected(dest) =>
        default.copy(_1 =
          model.copy(
            dest = dest,
            query = "",
            pending = None,
            options = Seq.empty
          )
        )

      case Msg.Repost =>
        model.dest match {
          case Some(dest: ExistingCotonoma) =>
            default.copy(
              _1 = model.copy(reposting = true),
              _2 = context.repo.cotonomas.put(dest.cotonoma),
              _3 = CotoBackend.repost(
                model.originalCoto.id,
                dest.cotonoma.id
              ).toCmd
                .map(Msg.Reposted(_).into)
            )

          case Some(dest: NewCotonoma) =>
            default.copy(
              _1 = model.copy(reposting = true),
              _3 = context.repo.nodes.get(dest.targetNodeId)
                .flatMap(_.rootCotonomaId)
                .map(cotonomaId =>
                  CotonomaBackend.post(dest.name, None, None, cotonomaId).toCmd
                    .map(Msg.CotonomaCreated(_).into)
                )
                .getOrElse(Cmd.none)
            )

          case None => default // should be unreachable
        }

      case Msg.CotonomaCreated(Right((cotonoma, _))) =>
        default.copy(
          _2 = context.repo.cotonomas.put(cotonoma),
          _3 = CotoBackend.repost(model.originalCoto.id, cotonoma.id).toCmd
            .map(Msg.Reposted(_).into)
        )

      case Msg.CotonomaCreated(Left(e)) =>
        default.copy(
          _1 = model.copy(
            error = Some(e.default_message),
            reposting = false
          )
        )

      case Msg.Reposted(Right((_, original))) =>
        default.copy(
          _1 = model.copy(
            originalCoto = original,
            alreadyPostedIn = context.repo.cotonomas.posted(original),
            reposting = false,
            query = "",
            pending = None,
            options = Seq.empty,
            dest = None
          ),
          _3 =
            if (context.repo.isCurrentCotonoma(original.id))
              context.repo.refreshCurrentCotonoma
            else
              Cmd.none
        )

      case Msg.Reposted(Left(e)) =>
        default.copy(
          _1 = model.copy(
            error = Some(e.default_message),
            reposting = false
          )
        )
    }
  }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  private[subparts] def spec(model: Model, lists: cotoami.subparts.ArticleLists)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog = Modal.Dialog("repost", Coto.RepostIconName,
    context.i18n.text.ModalRepost_title, v.group()(
      v.section(v.className := "repost-form")(
        SelectCotonoma.view(
          options = model.options,
          placeholder = s"${context.i18n.text.ModalRepost_repostTo}...",
          value = model.dest,
          query = model.query,
          onQuery = Some(input => dispatch(Msg.CotonomaQueryInput(input))),
          emptyText = context.i18n.text.ModalRepost_typeCotonomaName,
          showRootMark = true,
          rootMarkLabel = Some(context.i18n.text.ModalRepost_root),
          isLoading = model.pending.nonEmpty,
          isClearable = true,
          autoFocus = true,
          onChange = option => {
            dispatch(Msg.CotonomaSelected(option))
          }
        ),
        v.button(v.className := "repost", v.`type` := "button",
          v.disabled := !model.readyToRepost, v.ariaBusy := model.reposting.toString,
          v.onClick := (_ => dispatch(Msg.Repost)))(PanelNodes.icon(Coto.RepostIconName))
      ),
      lists.embedded(model.originalCoto),
      v.section(v.className := "already-posted-in")(
        v.h2()(s"${context.i18n.text.ModalRepost_alreadyPostedIn}:"),
        ScrollArea.view(posted(model))
      )
    ), Some(() => dispatch(Modal.Msg.CloseModal(classOf[Modal.Repost]))), model.error)

  private def posted(model: Model)(using context: Context) =
    v.ul()(
    model.alreadyPostedIn.reverse.map { room =>
      val nodes = context.repo.nodes
      v.li()(
        nodes.get(room.nodeId).map(PanelNodes.image(_)),
        v.span(v.className := "cotonoma-name")(room.name),
        Option.when(nodes.isNodeRoot(room))(
          v.span(v.className := "root-mark")(s"(${context.i18n.text.ModalRepost_root})")
        )
      )
    }
    )

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    Modal.view(
      dialogClasses = "repost",
      closeButton = Some((classOf[Modal.Repost], dispatch)),
      error = model.error
    )(
      Modal.spanTitleIcon(Coto.RepostIconName),
      context.i18n.text.ModalRepost_title
    )(
      section(className := "repost-form")(
        SelectCotonoma(
          options = model.options,
          placeholder = s"${context.i18n.text.ModalRepost_repostTo}...",
          value = model.dest,
          query = model.query,
          onQuery = Some(input => dispatch(Msg.CotonomaQueryInput(input))),
          emptyText = context.i18n.text.ModalRepost_typeCotonomaName,
          showRootMark = true,
          rootMarkLabel = Some(context.i18n.text.ModalRepost_root),
          isLoading = model.pending.nonEmpty,
          isClearable = true,
          autoFocus = true,
          onChange = option => {
            dispatch(Msg.CotonomaSelected(option))
          }
        ),
        button(
          className := "repost",
          `type` := "button",
          disabled := !model.readyToRepost,
          aria - "busy" := model.reposting.toString(),
          onClick := (_ => dispatch(Msg.Repost))
        )(materialSymbol(Coto.RepostIconName))
      ),
      articleCoto(model.originalCoto),
      sectionAlreadyPostedIn(model)
    )

  private def articleCoto(
      coto: Coto
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    article(className := "coto embedded")(
      header()(
        PartsCoto.addressRemoteAuthor(coto)
      ),
      div(className := "body")(
        cotoami.subparts.ArticleLists.current.map(lists =>
          PanelNodes.scroll(PanelNodes.Scroll(lists.preview(coto)))
        ).getOrElse {
          ScrollArea()(
            PartsCoto.divContentPreview(coto)
          )
        }
      )
    )

  private[subparts] def sectionAlreadyPostedIn(model: Model)(using
      context: Context
  ): ReactNode =
    section(className := "already-posted-in")(
      h2()(s"${context.i18n.text.ModalRepost_alreadyPostedIn}:"),
      if (PanelBuild.dialogs)
        PanelNodes.scroll(PanelNodes.Scroll(posted(model)))
      else ScrollArea()(
        ul()(
          model.alreadyPostedIn.reverse.map(cotonoma =>
            li()(
              context.repo.nodes.get(cotonoma.nodeId).map(PartsNode.imgNode(_)),
              span(className := "cotonoma-name")(cotonoma.name),
              spanRootCotonomaMark(cotonoma, context.repo.nodes)
            )
          )*
        )
      )
    )

  private def spanRootCotonomaMark(
      cotonoma: Cotonoma,
      nodes: Nodes
  )(using context: Context): ReactNode =
    Option.when(nodes.isNodeRoot(cotonoma)) {
      span(className := "root-mark")(s"(${context.i18n.text.ModalRepost_root})")
    }
}
