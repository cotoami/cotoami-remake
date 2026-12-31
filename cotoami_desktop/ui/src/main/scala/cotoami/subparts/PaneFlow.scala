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

  def apply(
      model: Model,
      uiState: UiState
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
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
      if (PanelBuild.flowHeader) navigation(context.i18n.text.Back)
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

  private def navigation(backLabel: String)(using dispatch: Into[AppMsg] => Unit): ReactNode =
    VDomHost.header(v.group()(
      v.button(
        v.className := "default tool back",
        v.attr("data-tooltip") := backLabel,
        v.attr("data-placement") := "right",
        v.onMouseOver := (_.stopPropagation()),
        v.onClick := (_ => dom.window.history.back())
      )(v.span(v.className := "material-symbols")("arrow_back")),
      v.button(
        v.className := "default tool close",
        v.attr("data-placement") := "bottom",
        v.onMouseOver := (_.stopPropagation()),
        v.onClick := (_ => dispatch(AppMsg.UnfocusCoto))
      )(v.span(v.className := "material-symbols")("close"))
    ))
}
