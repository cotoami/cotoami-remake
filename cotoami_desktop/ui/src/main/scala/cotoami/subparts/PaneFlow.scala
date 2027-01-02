package cotoami.subparts

import org.scalajs.dom
import org.scalajs.dom.HTMLElement
import marubinotto.react.{Fragment, ReactNode, VDomHost}
import marubinotto.vdom.html as v
import marubinotto.react.html._

import marubinotto.components.toolButton
import cotoami.{Context, Into, Model, Msg => AppMsg}
import cotoami.models.{Coto, UiState}

object PaneFlow {

  final val PaneId = "flow-pane"
  final val PaneName = "PaneFlow"
  final val DefaultWidth = 600

  final val EditorPaneName = "PaneFlow.editor"
  final val EditorDefaultHeight = 300

  def widthIn(uiState: UiState): Int =
    uiState.paneSizes.getOrElse(PaneName, DefaultWidth)

  def currentWidth: Double = dom.document.getElementById(PaneId) match {
    case element: HTMLElement => element.offsetWidth
    case _                    => 0
  }

  private[cotoami] def view(model: Model, uiState: UiState, timeline: TimelineView)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    val lists = new ArticleLists(timeline)
    v.section(v.id := PaneId, v.className := "flow fill")(
      model.repo.cotos.focused match {
        case Some(coto) =>
          v.section(v.className := "focused-coto header-and-body")(
            v.header()(navigation(context.i18n.text.Back)),
            v.div(v.className := "body")(lists.details(coto, c => AppMsg.FocusCoto(c.id))))
        case None =>
          v.group()(
            model.repo.currentCotonoma.filter(_ => model.repo.canPostCoto).map(room =>
              SectionFlowInput.view(model.flowInput, room, lists,
                uiState.paneSizes.getOrElse(EditorPaneName, EditorDefaultHeight),
                size => dispatch(AppMsg.ResizePane(EditorPaneName, size)))),
            SectionTimeline.view(model.timeline, timeline))
      })
  }

  def apply(
      model: Model,
      uiState: UiState
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    dispatch match {
      case cotoami.Main.AppDispatch(_, Some(timeline)) if PanelBuild.timeline && PanelBuild.editor &&
          PanelBuild.lists && PanelBuild.flowHeader =>
        VDomHost("flow-host fill", view(model, uiState, timeline))
      case _ => legacy(model, uiState)
    }

  private def legacy(model: Model, uiState: UiState)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    section(id := PaneId, className := "flow fill")(
      model.repo.cotos.focused.map(focusedCoto(_))
        .getOrElse(timeline(model, uiState))
    )

  private def timeline(
      model: Model,
      uiState: UiState
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    Fragment(
      (model.repo.currentCotonoma, model.repo.canPostCoto) match {
        case (Some(cotonoma), true) =>
          Some(
            SectionFlowInput(
              model.flowInput,
              cotonoma,
              model.geomap,
              uiState.paneSizes.getOrElse(
                EditorPaneName,
                EditorDefaultHeight
              ),
              (newSize) => dispatch(AppMsg.ResizePane(EditorPaneName, newSize))
            )
          )
        case _ => None
      },
      SectionTimeline(model.timeline)
    )

  private def focusedCoto(
      coto: Coto
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "focused-coto header-and-body")(
      if (PanelBuild.flowHeader) VDomHost.header(navigation(context.i18n.text.Back))
      else
        header(
          toolButton(
            classes = "back",
            symbol = "arrow_back",
            tip = Some(context.i18n.text.Back),
            tipPlacement = "right",
            onClick = _ => dom.window.history.back()
          ),
          toolButton(
            classes = "close",
            symbol = "close",
            onClick = _ => dispatch(AppMsg.UnfocusCoto)
          )
        ),
      div(className := "body")(
        SectionCotoDetails(coto)
      )
    )

  private[subparts] def navigation(backLabel: String)(using dispatch: Into[AppMsg] => Unit): marubinotto.vdom.VNode =
    v.group()(
      v.button(
        v.className := "default tool back",
        v.dataTooltip := backLabel,
        v.dataPlacement := "right",
        v.onMouseOver := (_.stopPropagation()),
        v.onClick := (_ => dom.window.history.back())
      )(v.span(v.className := "material-symbols")("arrow_back")),
      v.button(
        v.className := "default tool close",
        v.dataPlacement := "bottom",
        v.onMouseOver := (_.stopPropagation()),
        v.onClick := (_ => dispatch(AppMsg.UnfocusCoto))
      )(v.span(v.className := "material-symbols")("close"))
    )
}
