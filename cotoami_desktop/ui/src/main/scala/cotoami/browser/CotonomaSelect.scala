package cotoami.browser

import marubinotto.fui.toCmd
import scala.scalajs.js

import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.components.materialSymbol
import marubinotto.fui.Cmd

import cotoami.{Context, Model => CotoamiModel}
import cotoami.backend.{CotonomaBackend, ErrorJson}
import cotoami.models.{Coto, Cotonoma}
import cotoami.subparts.SelectCotonoma
import cotoami.subparts.SelectCotonoma.{
  CotonomaOption,
  ExistingCotonoma,
  NewCotonoma
}

object CotonomaSelect {
  val MaxHistorySize = 10

  case class Model(
      query: String = "",
      options: Seq[CotonomaOption] = Seq.empty,
      history: Seq[Cotonoma] = Seq.empty,
      selected: Option[CotonomaOption] = None,
      pending: Option[SelectCotonoma.Search] = None,
      creating: Boolean = false,
      error: Option[String] = None
  ) {
    def historyOptions: Seq[ExistingCotonoma] =
      history.map(new ExistingCotonoma(_))

    def remember(cotonoma: Cotonoma): Model =
      copy(history =
        (cotonoma +: history.filterNot(_.id == cotonoma.id))
          .take(MaxHistorySize)
      )
  }

  sealed trait Msg

  object Msg {
    case class QueryInput(query: String) extends Msg
    case class CotonomasFetched(
        request: SelectCotonoma.Search,
        result: Either[ErrorJson, js.Array[Cotonoma]]
    ) extends Msg
    case class Selected(option: Option[CotonomaOption]) extends Msg
    case object CreateSelected extends Msg
    case class CotonomaCreated(result: Either[ErrorJson, (Cotonoma, Coto)])
        extends Msg
  }

  sealed trait Effect

  object Effect {
    case class FocusCotonoma(cotonoma: Cotonoma, select: Model) extends Effect
    case class ClearCotonoma(select: Model) extends Effect
  }

  def update(
      msg: Msg,
      model: Model
  )(using context: Context): (Model, Cmd[Msg], Option[Effect]) =
    msg match {
      case Msg.QueryInput(query) =>
        val request = new SelectCotonoma.Search(query)
        if (query.isBlank())
          (
            model.copy(query = query, options = Seq.empty, pending = None, error = None),
            Cmd.none,
            None
          )
        else
          (
            model.copy(query = query, options = Seq.empty, pending = Some(request), error = None),
            CotonomaBackend.fetchByPartial(query, None).toCmd
              .map(Msg.CotonomasFetched(request, _)),
            None
          )

      case Msg.CotonomasFetched(request, _) if !model.pending.contains(request) =>
        (model, Cmd.none, None)

      case Msg.CotonomasFetched(request, Right(cotonomas)) =>
        val query = request.query
        val targetNodeId = context.repo.nodes.current.map(_.id)
        val newCotonoma =
          targetNodeId
            .filter(nodeId =>
              context.repo.nodes.rootCotonomaId(nodeId).isDefined &&
                !cotonomas.exists(cotonoma =>
                  cotonoma.name == query && cotonoma.nodeId == nodeId
                )
            )
            .map(nodeId => new NewCotonoma(query, nodeId))
        (
          model.copy(
            options =
              newCotonoma.toSeq ++ cotonomas.map(new ExistingCotonoma(_)).toSeq,
            pending = None
          ),
          Cmd.none,
          None
        )

      case Msg.CotonomasFetched(_, Left(_)) =>
        (
          model.copy(pending = None),
          Cmd.none,
          None
        )

      case Msg.Selected(Some(option: ExistingCotonoma)) =>
        val select = model.copy(
          query = "",
          options = Seq.empty,
          selected = None,
          pending = None,
          creating = false,
          error = None
        )
        (
          model,
          Cmd.none,
          Some(Effect.FocusCotonoma(option.cotonoma, select))
        )

      case Msg.Selected(option @ Some(_: NewCotonoma)) =>
        (
          model.copy(
            selected = option,
            query = "",
            options = Seq.empty,
            pending = None,
            error = None
          ),
          Cmd.none,
          None
        )

      case Msg.Selected(None) =>
        val select = model.copy(
          query = "",
          selected = None,
          pending = None,
          creating = false,
          error = None
        )
        (
          model,
          Cmd.none,
          Some(Effect.ClearCotonoma(select))
        )

      case Msg.CreateSelected =>
        model.selected match {
          case Some(dest: NewCotonoma) =>
            val cmd =
              context.repo.nodes
                .get(dest.targetNodeId)
                .flatMap(_.rootCotonomaId)
                .map(cotonomaId =>
                  CotonomaBackend.post(dest.name, None, None, cotonomaId).toCmd
                    .map(Msg.CotonomaCreated(_))
                )
                .getOrElse(Cmd.none)
            (
              model.copy(creating = true, error = None),
              cmd,
              None
            )

          case _ =>
            (model, Cmd.none, None)
        }

      case Msg.CotonomaCreated(Right((cotonoma, _))) =>
        val select = model.copy(
          query = "",
          options = Seq.empty,
          selected = None,
          pending = None,
          creating = false,
          error = None
        )
        (
          model,
          Cmd.none,
          Some(Effect.FocusCotonoma(cotonoma, select))
        )

      case Msg.CotonomaCreated(Left(e)) =>
        (
          model.copy(
            creating = false,
            error = Some(e.default_message)
          ),
          Cmd.none,
          None
        )
    }

  private[browser] def tree(
      model: Model,
      app: CotoamiModel,
      dispatch: Msg => Unit
  ): marubinotto.vdom.VNode = {
    import marubinotto.vdom.html as v
    given Context = app
    val focused =
      model.selected
        .orElse(app.repo.currentCotonoma.map(new ExistingCotonoma(_)))
    v.div(v.className := "browser-cotonoma-select-with-create")(
      SelectCotonoma.view(
        className = "browser-cotonoma-select",
        options =
          if (model.query.isBlank()) model.historyOptions
          else model.options,
        placeholder = app.i18n.text.Cotonoma,
        value = focused,
        query = model.query,
        onQuery = Some(input => dispatch(Msg.QueryInput(input))),
        emptyText = app.i18n.text.ModalRepost_typeCotonomaName,
        isLoading = model.pending.nonEmpty,
        isClearable = true,
        onChange = option => {
          dispatch(Msg.Selected(option))
        }
      ),
      model.selected.collect { case _: NewCotonoma =>
        v.button(
          v.className := "browser-action create-cotonoma",
          v.`type` := "button",
          v.title := app.i18n.text.SelectCotonoma_newCotonoma,
          v.ariaLabel := app.i18n.text.SelectCotonoma_newCotonoma,
          v.disabled := model.creating,
          v.ariaBusy := model.creating.toString,
          v.onClick := (_ => dispatch(Msg.CreateSelected))
        )(v.span(v.className := "material-symbols")("add"))
      },
      model.error.map(error => v.div(v.className := "error")(error))
    )
  }

  def view(
      model: Model,
      app: CotoamiModel,
      dispatch: Msg => Unit
  ): ReactNode = {
    given Context = app
    val focused =
      model.selected
        .orElse(app.repo.currentCotonoma.map(new ExistingCotonoma(_)))
    div(className := "browser-cotonoma-select-with-create")(
      SelectCotonoma(
        className = "browser-cotonoma-select",
        options =
          if (model.query.isBlank()) model.historyOptions
          else model.options,
        placeholder = app.i18n.text.Cotonoma,
        value = focused,
        query = model.query,
        onQuery = Some(input => dispatch(Msg.QueryInput(input))),
        emptyText = app.i18n.text.ModalRepost_typeCotonomaName,
        isLoading = model.pending.nonEmpty,
        isClearable = true,
        onChange = option => {
          dispatch(Msg.Selected(option))
        }
      ),
      model.selected.collect { case _: NewCotonoma =>
        button(
          className := "browser-action create-cotonoma",
          `type` := "button",
          title := app.i18n.text.SelectCotonoma_newCotonoma,
          aria - "label" := app.i18n.text.SelectCotonoma_newCotonoma,
          disabled := model.creating,
          aria - "busy" := model.creating.toString,
          onClick := (_ => dispatch(Msg.CreateSelected))
        )(materialSymbol("add"))
      },
      model.error.map(error => div(className := "error")(error))
    )
  }
}
