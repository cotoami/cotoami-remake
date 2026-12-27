package cotoami.subparts

import scala.scalajs.js
import scala.scalajs.js.Dynamic.{literal => jso}

import marubinotto.react._
import marubinotto.react.{Fragment, React, ReactNode}
import marubinotto.react.Hooks._
import marubinotto.react.html._

import marubinotto.optionalClasses
import marubinotto.libs.lowlight
import marubinotto.libs.tauri
import marubinotto.libs.unified.{rehypePlugins, remarkPlugins}
import marubinotto.components.{materialSymbol, toolButton, ImageViewer, Markdown}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, CotoContent, Cotonoma, Id, Ito, Node, UiState, WaitingPost}
import cotoami.subparts.modeless.ModelessCoto
import cotoami.subparts.modeless.ModelessNodeProfile

object PartsCoto {

  def article(
      coto: Coto,
      dispatch: Into[AppMsg] => Unit,
      classes: Seq[(String, Boolean)] = Seq.empty
  )(children: ReactNode*)(using context: Context): ReactNode =
    marubinotto.react.html.article(
      className := optionalClasses(
        Seq(
          ("coto", true),
          ("selectable", true),
          ("selected", context.repo.cotos.isSelecting(coto.id)),
          ("being-deleted", context.repo.beingDeleted(coto.id))
        ) ++ classes
      ),
      onDoubleClick := (_ => dispatch(ModelessCoto.Msg.Open(coto)))
    )(children*)

  def addressAuthor(
      coto: Coto
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    address(className := "author")(
      context.repo.nodes.get(coto.postedById).map(PartsNode.spanNode)
    )

  // Display the author only if it is a remote node.
  def addressRemoteAuthor(
      coto: Coto
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): Option[ReactNode] =
    Option.when(Some(coto.postedById) != context.repo.nodes.selfId) {
      addressAuthor(coto)
    }

  def divAttributes(
      coto: Coto
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    div(className := "attributes")(
      ulOtherCotonomas(coto),
      buttonDateTimeRange(coto),
      buttonGeolocation(coto),
      Option.when(context.repo.pinned(coto.id)) {
        div(className := "pinned", title := "Pinned")(
          materialSymbol("push_pin")
        )
      },
      Option.when(!context.repo.nodes.isSelf(coto.nodeId)) {
        context.repo.nodes.get(coto.nodeId).map { node =>
          div(
            className := "remote-node-icon",
            title := context.i18n.text.Coto_inRemoteNode(node.name),
            onClick := (_ => dispatch(ModelessNodeProfile.Msg.Open(node.id)))
          )(
            PartsNode.imgNode(node)
          )
        }
      }
    )

  private def ulOtherCotonomas(
      coto: Coto
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    ul(className := "other-cotonomas")(
      coto.postedInIds
        .filter(id =>
          context.repo.cotonomas.focusedId match {
            case Some(focusedId) => id != focusedId
            case None            => !context.repo.nodes.isCurrentNodeRoot(id)
          }
        )
        .map(context.repo.cotonomas.get)
        .flatten
        .reverse
        .map(cotonoma =>
          li(key := cotonoma.id.uuid)(
            a(
              className := "also-posted-in",
              onClick := ((e) => {
                e.preventDefault()
                e.stopPropagation()
                dispatch(AppMsg.FocusCotonoma(cotonoma))
              })
            )(cotonoma.name)
          )
        )*
    )

  def divContent(
      coto: Coto,
      collapsibleContentOpened: Boolean = false
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    div(className := "content")(
      context.repo.cotonomas.asCotonoma(coto) match {
        case Some(cotonoma) =>
          Fragment(
            sectionCotonomaLinkLabel(cotonoma),
            sectionCotonomaContent(coto)
          )
        case None =>
          sectionCotoContent(
            coto,
            collapsibleContentOpened,
            Some(url => dispatch(PaneStock.Msg.OpenBrowser(url)))
          )
      }
    )

  def sectionCotonomaLinkLabel(
      cotonoma: Cotonoma
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "cotonoma-label")(
      a(
        className := "cotonoma",
        title := cotonoma.name,
        onClick := ((e) => {
          e.preventDefault()
          dispatch(AppMsg.FocusCotonoma(cotonoma))
        })
      )(
        context.repo.nodes.get(cotonoma.nodeId).map(PartsNode.imgNode(_)),
        cotonoma.name
      )
    )

  def sectionCotonomaLabel(
      cotonoma: Cotonoma
  )(using context: Context): ReactNode =
    sectionCotonomaLabel(cotonoma.name, cotonoma.nodeId)

  def sectionCotonomaLabel(
      cotonomaName: String,
      nodeId: Id[Node]
  )(using context: Context): ReactNode =
    section(className := "cotonoma-label")(
      span(className := "cotonoma")(
        context.repo.nodes.get(nodeId).map(PartsNode.imgNode(_)),
        cotonomaName
      )
    )

  def divContentPreview(
      coto: Coto,
      collapsibleContentOpened: Boolean = false
  )(using context: Context): ReactNode =
    div(className := "content")(
      context.repo.cotonomas.asCotonoma(coto) match {
        case Some(cotonoma) =>
          Fragment(
            sectionCotonomaLabel(cotonoma),
            sectionCotonomaContent(coto)
          )

        case None => sectionCotoContent(coto, collapsibleContentOpened)
      }
    )

  def divWaitingPostContent(
      post: WaitingPost
  )(using context: Context): ReactNode =
    div(className := "content")(
      post.nameAsCotonoma
        .map(sectionCotonomaLabel(_, post.postedIn.nodeId))
        .getOrElse(sectionCotoContent(post, true))
    )

  private def sectionCotoContent(
      cotoContent: CotoContent,
      collapsibleContentOpened: Boolean,
      onBrowserUrl: Option[String => Unit] = None
  )(using context: Context): ReactNode =
    section(className := "coto-content")(
      cotoContent.mediaUrl.map(sectionMediaContent),
      cotoContent.summary.map(summary => {
        CollapsibleContent(
          summary = summary,
          details = sectionTextContent(
            cotoContent.content,
            onBrowserUrl
          ),
          opened = collapsibleContentOpened
        ): ReactNode
      }).getOrElse(
        sectionTextContent(
          cotoContent.content,
          onBrowserUrl
        )
      )
    )

  def sectionCotonomaContent(cotoContent: CotoContent)(using
      context: Context
  ): Option[ReactNode] =
    Option.when(
      cotoContent.content.map(!_.isBlank()).getOrElse(false) ||
        cotoContent.mediaUrl.isDefined
    ) {
      section(className := "coto-content cotonoma-content")(
        cotoContent.mediaUrl.map(sectionMediaContent),
        sectionTextContent(cotoContent.content)
      )
    }

  object CollapsibleContent {
    case class Props(
        summary: String,
        details: ReactNode,
        opened: Boolean = false
    )

    def apply(
        summary: String,
        details: ReactNode,
        opened: Boolean = false
    ) =
      component(Props(summary, details, opened))

    val component = FunctionalComponent[Props] { props =>
      val (opened, setOpened) = useState(props.opened)

      div(className := "collapsible-content")(
        section(className := "summary")(
          button(
            className := "content-toggle default",
            onClick := (e => {
              e.stopPropagation()
              setOpened(!opened)
            })
          )(
            if (opened)
              materialSymbol("keyboard_double_arrow_up")
            else
              materialSymbol("keyboard_double_arrow_down")
          ),
          span(
            className := "summary",
            onClick := (e => {
              e.stopPropagation()
              setOpened(!opened)
            })
          )(props.summary)
        ),
        Option.when(opened) {
          div(className := "details")(props.details)
        }
      )
    }
  }

  def sectionTextContent(content: Option[String])(using
      context: Context
  ): ReactNode =
    sectionTextContent(content, None)

  private def sectionTextContent(
      content: Option[String],
      onBrowserUrl: Option[String => Unit]
  )(using context: Context): ReactNode =
    section(className := "text-content")(
      Markdown(
        remarkPlugins = Seq(
          remarkPlugins.Breaks,
          remarkPlugins.RemarkGfm
        ),
        rehypePlugins = Seq(
          js.Tuple2(rehypePlugins.ExternalLinks, jso(target = "_blank")),
          js.Tuple2(
            rehypePlugins.Highlight,
            jso(
              languages = lowlight.all,
              detect = false,
              plainText = js.Array("mermaid")
            )
          )
        ),
        components = markdownComponents(onBrowserUrl),
        dark = context.uiState.fold(UiState.DefaultTheme == UiState.DarkMode)(_.isDarkMode)
      )(content)
    )

  @js.native
  private trait MarkdownAnchorProps extends js.Object {
    val children: js.Any = js.native
    val href: js.UndefOr[String] = js.native
    val rel: js.UndefOr[String] = js.native
    val target: js.UndefOr[String] = js.native
    val title: js.UndefOr[String] = js.native
  }

  private def markdownComponents(onBrowserUrl: Option[String => Unit])(using
      context: Context
  ) = js.Dynamic
    .literal(
      pre = Markdown.Pre,
      a = React.component((props: MarkdownAnchorProps) => {
        val href = props.href.getOrElse("")
        val anchorProps = js.Dynamic.literal(
          href = props.href,
          rel = props.rel,
          target = props.target,
          title = props.title,
          onClick = ((e: js.Dynamic) => {
            val isPlainLeftClick =
              !e.defaultPrevented.asInstanceOf[Boolean] &&
                e.button.asInstanceOf[Int] == 0 &&
                !e.metaKey.asInstanceOf[Boolean] &&
                !e.ctrlKey.asInstanceOf[Boolean] &&
                !e.shiftKey.asInstanceOf[Boolean] &&
                !e.altKey.asInstanceOf[Boolean]
            if (isPlainLeftClick && tauri.isSupportedBrowserUrl(href)) {
              e.preventDefault()
              e.stopPropagation()
              onBrowserUrl match {
                case Some(open) => open(href)
                case None =>
                  cotoami.browser.openUrlInBrowser(
                    href,
                    Some(context.i18n.locale.toLanguageTag()),
                    context.databaseFolder,
                    context.repo.nodes.focusedId.map(_.uuid),
                    context.repo.cotonomas.focusedId.map(_.uuid),
                    context.uiState.map(_.theme)
                  )
              }
            }
          }): js.Function1[js.Dynamic, Unit]
        )
        React.createElement(
          "a",
          anchorProps.asInstanceOf[js.Dictionary[js.Any]],
          ReactNode.fromJs(props.children)
        )
      })
    )
    .asInstanceOf[js.Object]

  def sectionMediaContent(urlAndType: (String, String)): ReactNode = {
    val (url, mediaType) = urlAndType
    section(className := "media-content")(
      if (mediaType.startsWith("image/")) {
        Some(
          ImageViewer.zoomable(
            url = url,
            alt = "Image content",
            className = "media-image"
          )
        )
      } else {
        None
      }
    )
  }

  def ulParents(
      parents: Seq[(Coto, Ito)],
      onClickTagger: Coto => Into[AppMsg],
      displayAuthorIcon: Boolean = false
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): Option[ReactNode] =
    Option.when(!parents.isEmpty) {
      ul(className := "parents")(
        parents.map { case (parent, ito) =>
          li(key := ito.id.uuid)(
            button(
              className := "parent default",
              onClick := (_ => dispatch(onClickTagger(parent)))
            )(
              Option.when(
                displayAuthorIcon &&
                  !context.repo.nodes.isSelf(parent.postedById)
              ) {
                context.repo.nodes.get(parent.postedById)
                  .map(PartsNode.imgNode(_, "author"))
              },
              parent.abbreviate
            )
          )
        }
      )
    }

  def divOpenDetailsButton(
      coto: Coto,
      onClickTagger: Coto => Into[AppMsg]
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): Option[ReactNode] =
    Option.when(context.repo.itos.anyFrom(coto.id)) {
      div(className := "has-details")(
        toolButton(
          symbol = "view_headline",
          classes = "open-details",
          onClick = e => {
            e.stopPropagation()
            dispatch(onClickTagger(coto))
          }
        )
      )
    }

  def articleFooter(
      coto: Coto
  )(using context: Context): ReactNode =
    footer()(
      time(
        className := "posted-at",
        title := context.time.formatDateTime(coto.createdAt),
        onClick := (e => {
          e.stopPropagation()
        })
      )(
        context.time.display(coto.createdAt)
      )
    )

  def buttonGeolocation(
      coto: Coto
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): Option[ReactNode] =
    coto.geolocation.map { location =>
      val focused = context.geomap.isFocusing(location)
      button(
        className := optionalClasses(
          Seq(
            ("geolocation", true),
            ("default", true),
            ("focused", focused)
          )
        ),
        onClick := (e => {
          e.stopPropagation()
          dispatch(
            if (focused)
              SectionGeomap.Msg.FocusLocation(None)
            else
              PaneStock.Msg.FocusGeolocation(location)
          )
        })
      )(
        materialSymbol("location_on")
      )
    }

  def buttonDateTimeRange(
      coto: Coto
  )(using
      context: Context
  ): Option[ReactNode] =
    coto.dateTimeRange.map(range =>
      button(
        className := "time-range default",
        title := context.time.formatDateTime(range.start),
        onClick := (e => {
          e.stopPropagation()
        })
      )(
        materialSymbol("calendar_month"),
        span(className := "date")(
          context.time.formatDate(range.start)
        )
      )
    )
}
