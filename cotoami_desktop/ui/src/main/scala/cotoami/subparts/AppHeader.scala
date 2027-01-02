package cotoami.subparts

import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.optionalClasses
import marubinotto.vdom.html as v
import marubinotto.components.{materialSymbol, shiftToolButton, toolButton}

import cotoami.{Context, Into, Model, Msg => AppMsg}
import cotoami.models.{Cotonoma, Node, UiState}
import cotoami.repository.Root
import cotoami.subparts.modeless.ModelessGeomap
import cotoami.subparts.modeless.ModelessNodeProfile

object AppHeader {

  private val mapTip = new marubinotto.vdom.Controller.Kind[(String, Option[String]), Unit]((button, _, _) =>
    new marubinotto.vdom.Controller.Instance[(String, Option[String])] {
      import org.scalajs.dom
      import scala.scalajs.js
      private var hovered = false
      private var shift = false
      private var tips = ("", Option.empty[String])
      private def paint(): Unit =
        button.setAttribute("data-tooltip", tips._2.filter(_ => hovered && shift).getOrElse(tips._1))
      private val key: js.Function1[dom.KeyboardEvent, Unit] = e => {
        shift = e.shiftKey
        paint()
      }
      private val mouse: js.Function1[dom.MouseEvent, Unit] = e => {
        hovered = e.`type` != "mouseleave"
        shift = e.shiftKey
        if (hovered) {
          dom.window.addEventListener("keydown", key)
          dom.window.addEventListener("keyup", key)
        } else stop()
        paint()
      }
      private val events = Seq("mouseenter", "mousemove", "mouseleave")
      private def stop(): Unit = {
        dom.window.removeEventListener("keydown", key)
        dom.window.removeEventListener("keyup", key)
      }
      def mount(input: (String, Option[String])): Unit = {
        events.foreach(button.addEventListener(_, mouse))
        update(input)
      }
      def update(input: (String, Option[String])): Unit = {
        tips = input
        paint()
      }
      def dispose(): Unit = {
        stop()
        events.foreach(button.removeEventListener(_, mouse))
      }
    })

  private[cotoami] def view(model: Model)(using context: Context, dispatch: Into[AppMsg] => Unit) = {
    val text = context.i18n.text
    def tools(ui: UiState) = {
      val browser = context.stockBrowser.opened
      val window = !ui.geomapOpened && context.modeless.geomap.isEmpty
      val tips = (if (ui.geomapOpened) text.CloseMap else text.OpenMap,
        Option.when(window)(s"${text.OpenMap} (${text.Window})"))
      v.div(v.className := "tool-buttons")(
        Option.when(context.repo.cotos.selectedIds.nonEmpty)(
          v.button(v.className := "selected-cotos default tool", v.dataTooltip := text.ModalSelection_title,
            v.dataPlacement := "bottom", v.onClick := (_ => dispatch(Modal.Msg.OpenModal(Modal.Selection()))))(
            PanelNodes.icon("check_box"), v.span(v.className := "count")(context.repo.cotos.selectedIds.size))),
        PanelNodes.tool("open-browser toggle-browser" + (if (browser) " opened" else ""), "language",
          if (browser) text.CloseBrowser else text.OpenBrowser)(
          if (browser) dispatch(PaneStock.Msg.CloseBrowser) else dispatch(PaneStock.Msg.OpenBrowser(""))),
        v.button(v.className := ("default tool toggle-geomap" + (if (ui.geomapOpened) " opened" else "")),
          mapTip.bind(tips)(_ => ()), v.dataPlacement := "bottom", v.onMouseOver := (_.stopPropagation()),
          v.onClick := (e => {
            if (ui.geomapOpened) dispatch(PaneStock.Msg.CloseMap)
            else if (window && e.shiftKey) dispatch(ModelessGeomap.Msg.Open)
            else dispatch(PaneStock.Msg.OpenGeomap)
          }))(PanelNodes.icon("public")),
        PanelNodes.tool("swap-pane", "swap_horiz", text.SwapPane)(dispatch(AppMsg.SwapPane)),
        PanelNodes.tool("toggle-dark-mode", if (ui.isDarkMode) "light_mode" else "dark_mode",
          if (ui.isDarkMode) text.LightMode else text.DarkMode)(
          dispatch(AppMsg.SetTheme(if (ui.isDarkMode) UiState.LightMode else UiState.DarkMode))))
    }
    v.header(v.attr("data-tauri-drag-region") := "deep",
      v.attr("data-os") := model.systemInfo.map(_.os).getOrElse(""))(
      v.div(v.className := "header-content")(
        model.repo.currentFocus.map { focus =>
          val (css, body) = focusView(focus)
          v.section(v.className := css)(body)
        },
        v.section(v.className := "tools")(model.uiState.map(tools),
          v.div(v.className := "search")(searchView(model.search)),
          model.repo.nodes.self.map(node => v.button(v.className := "node-profile default",
            v.title := text.ModelessNodeProfile_title,
            v.onClick := (_ => dispatch(ModelessNodeProfile.Msg.Open(node.id))))(PanelNodes.image(node))))))
  }

  def apply(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    header(
      data - "tauri-drag-region" := "deep",
      data - "os" := model.systemInfo.map(_.os).getOrElse("")
    )(
      div(
        className := "header-content"
      )(
        model.repo.currentFocus.map(sectionCurrentFocus),
        section(className := "tools")(
          model.uiState.map(divToolButtons),
          divSearch(model.search),
          model.repo.nodes.self.map(buttonNodeProfile)
        )
      )
    )

  private def focusView(
      focus: (Node, Option[Cotonoma])
  )(using context: Context, dispatch: Into[AppMsg] => Unit): (String, marubinotto.vdom.VNode) = {
    val (node, cotonoma) = focus
    val css = optionalClasses(Seq(
      "current-focus" -> true,
      "cotonoma-focused" -> cotonoma.isDefined
    ))
    (css, v.group()(
        v.a(
          v.className := "node-home",
          v.title := node.name,
          v.onClick := (e => { e.preventDefault(); dispatch(AppMsg.FocusNode(node.id)) })
        )(PanelNodes.image(node), v.span(v.className := "node-name")(node.name)),
        cotonoma.map(room => v.group()(
          v.span(v.className := "material-symbols arrow")("chevron_right"),
          v.h1(v.className := "current-cotonoma")(room.name),
          context.repo.cotonomas.totalPostsInFocus.map(posts => v.group()(
            v.span(v.className := "total-posts")(s"(${context.i18n.format(posts.max(0))})"),
            Option.when(posts <= 0 && context.repo.canDeleteEmpty(room))(
              PanelNodes.tool("delete-cotonoma", "delete", context.i18n.text.DeleteCotonoma)(
                confirmDelete(room)
              )
            )
          ))
        )),
        Option.when(context.repo.geolocationInFocus.isDefined)(
          v.button(
            v.className := "default tool geolocation",
            v.dataPlacement := "bottom",
            v.onMouseOver := (_.stopPropagation()),
            v.onClick := (_ => dispatch(PaneStock.Msg.DisplayGeolocationInFocus))
          )(PanelNodes.icon("location_on"))
        )
      ))
  }

  private def sectionCurrentFocus(
      focus: (Node, Option[Cotonoma])
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val (node, cotonoma) = focus
    val css = optionalClasses(Seq(
      "current-focus" -> true,
      "cotonoma-focused" -> cotonoma.isDefined
    ))
    if (PanelBuild.dialogs) PanelNodes.sectionHost(focusView(focus))
    else section(className := css)(
      a(
        className := "node-home",
        title := node.name,
        onClick := ((e) => {
          e.preventDefault()
          dispatch(AppMsg.FocusNode(node.id))
        })
      )(
        PartsNode.imgNode(node),
        span(className := "node-name")(node.name)
      ),
      cotonoma.map(fragmentCurrentCotonoma),
      Option.when(context.repo.geolocationInFocus.isDefined)(
        toolButton(
          classes = "geolocation",
          symbol = "location_on",
          onClick = _ => dispatch(PaneStock.Msg.DisplayGeolocationInFocus)
        )
      )
    )
  }

  private def fragmentCurrentCotonoma(
      cotonoma: Cotonoma
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    Fragment(
      materialSymbol("chevron_right", "arrow"),
      h1(className := "current-cotonoma")(cotonoma.name),
      context.repo.cotonomas.totalPostsInFocus.map(posts =>
        Fragment(
          span(className := "total-posts")(
            s"(${context.i18n.format(posts.max(0))})"
          ),
          Option.when(posts <= 0 && context.repo.canDeleteEmpty(cotonoma)) {
            buttonDeleteCotonoma(cotonoma)
          }
        )
      )
    )

  private def buttonDeleteCotonoma(cotonoma: Cotonoma)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    toolButton(
      classes = "delete-cotonoma",
      symbol = "delete",
      tip = Some(context.i18n.text.DeleteCotonoma),
      onClick = _ => confirmDelete(cotonoma)
    )

  private def confirmDelete(cotonoma: Cotonoma)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Unit =
    dispatch(Modal.Msg.OpenModal(Modal.Confirm(
      context.i18n.text.ConfirmDeleteCotonoma,
      Root.Msg.DeleteCotonoma(cotonoma)
    )))

  private def searchView(
      search: PaneSearch.Model
  )(using dispatch: Into[AppMsg] => Unit): marubinotto.vdom.VNode = {
    import PaneSearch.Msg._
      def query(e: org.scalajs.dom.Event) =
        e.target.asInstanceOf[org.scalajs.dom.html.Input].value
      v.group()(
        v.input(
          v.`type` := "search",
          v.name := "query",
          v.key := search.queryInputKey.toString,
          v.valueAttr := search.queryInput,
          v.onInput := (e => dispatch(QueryInput(query(e)))),
          v.onCompositionStart := (_ => dispatch(ImeCompositionStart)),
          v.onCompositionEnd := (e => dispatch(ImeCompositionEnd(query(e))))
        ),
        Option.when(!search.queryInput.isBlank)(
          v.button(v.className := "clear default", v.onClick := (_ => dispatch(ClearQuery)))(
            PanelNodes.icon("close")
          )
        )
      )
  }

  private def divSearch(
      search: PaneSearch.Model
  )(using dispatch: Into[AppMsg] => Unit): ReactNode = {
    import PaneSearch.Msg._
    if (PanelBuild.dialogs) marubinotto.react.VDomHost("search", searchView(search))
    else div(className := "search")(
      input(
        `type` := "search",
        name := "query",
        key := search.queryInputKey.toString(),
        defaultValue := search.queryInput,
        onChange := (e => dispatch(QueryInput(e.currentTarget.value))),
        onCompositionStart := (_ => dispatch(ImeCompositionStart)),
        onCompositionEnd := (e => dispatch(ImeCompositionEnd(e.currentTarget.value)))
      ),
      Option.when(!search.queryInput.isBlank) {
        button(
          className := "clear default",
          onClick := (_ => dispatch(ClearQuery))
        )(materialSymbol("close"))
      }
    )
  }

  private def divToolButtons(
      uiState: UiState
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    div(className := "tool-buttons")(
      Option.when(!context.repo.cotos.selectedIds.isEmpty) {
        button(
          className := "selected-cotos default tool",
          data - "tooltip" := context.i18n.text.ModalSelection_title,
          data - "placement" := "bottom",
          onClick := (_ => dispatch(Modal.Msg.OpenModal(Modal.Selection())))
        )(
          materialSymbol("check_box"),
          span(className := "count")(context.repo.cotos.selectedIds.size)
        )
      },
      toolButton(
        classes = optionalClasses(
          Seq(
            ("open-browser", true),
            ("toggle-browser", true),
            ("opened", context.stockBrowser.opened)
          )
        ),
        symbol = "language",
        tip = Some(
          if (context.stockBrowser.opened) context.i18n.text.CloseBrowser
          else context.i18n.text.OpenBrowser
        ),
        onClick = _ =>
          if (context.stockBrowser.opened)
            dispatch(PaneStock.Msg.CloseBrowser)
          else
            dispatch(PaneStock.Msg.OpenBrowser(""))
      ),
      buttonGeomap(uiState),
      toolButton(
        classes = "swap-pane",
        symbol = "swap_horiz",
        tip = Some(context.i18n.text.SwapPane),
        onClick = _ => dispatch(AppMsg.SwapPane)
      ),
      toolButton(
        classes = "toggle-dark-mode",
        symbol = if (uiState.isDarkMode) "light_mode" else "dark_mode",
        tip = Some(
          if (uiState.isDarkMode) context.i18n.text.LightMode
          else context.i18n.text.DarkMode
        ),
        onClick = (_ => {
          val theme =
            if (uiState.isDarkMode) UiState.LightMode
            else UiState.DarkMode
          dispatch(AppMsg.SetTheme(theme))
        })
      )
    )

  private def buttonGeomap(uiState: UiState)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    GeomapButton(uiState)

  private def buttonNodeProfile(
      node: Node
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    button(
      className := "node-profile default",
      title := context.i18n.text.ModelessNodeProfile_title,
      onClick := (_ => dispatch(ModelessNodeProfile.Msg.Open(node.id)))
    )(
      PartsNode.imgNode(node)
    )

  private object GeomapButton {
    def apply(uiState: UiState)(using
        context: Context,
        dispatch: Into[AppMsg] => Unit
    ): ReactNode = {
      val canOpenModelessGeomap = context.modeless.geomap.isEmpty
      shiftToolButton(
        classes = optionalClasses(
          Seq(
            ("toggle-geomap", true),
            ("opened", uiState.geomapOpened)
          )
        ),
        symbol = "public",
        tip =
          if (uiState.geomapOpened) context.i18n.text.CloseMap
          else context.i18n.text.OpenMap,
        shiftTip = Option.when(!uiState.geomapOpened && canOpenModelessGeomap) {
          s"${context.i18n.text.OpenMap} (${context.i18n.text.Window})"
        },
        onClick = e => {
          if (uiState.geomapOpened)
            dispatch(PaneStock.Msg.CloseMap)
          else if (e.shiftKey && canOpenModelessGeomap)
            dispatch(ModelessGeomap.Msg.Open)
          else
            dispatch(PaneStock.Msg.OpenGeomap)
        }
      )
    }
  }
}
