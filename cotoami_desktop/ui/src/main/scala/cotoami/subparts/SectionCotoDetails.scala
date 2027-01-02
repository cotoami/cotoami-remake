package cotoami.subparts

import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.components.{toolButton, ScrollArea}
import cotoami.{Into, Msg => AppMsg}
import cotoami.Context
import cotoami.models.{Coto, Cotonoma, Id, Siblings}
import cotoami.subparts.modeless.ModelessSubcoto

object SectionCotoDetails {

  def apply(
      coto: Coto,
      onNavigate: Coto => Into[AppMsg] = coto => AppMsg.FocusCoto(coto.id)
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    ArticleLists.current.filter(_ => PanelBuild.dialogs).map(lists =>
      marubinotto.react.VDomHost("details-host fill", lists.details(coto, onNavigate))
    ).getOrElse(legacy(coto, onNavigate))

  private def legacy(coto: Coto, onNavigate: Coto => Into[AppMsg])(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    section(className := "coto-details fill")(
      ScrollArea()(
        articleMainCoto(coto, onNavigate),
        context.repo.childrenOf(coto.id).map(sectionSubCotos(_, onNavigate))
      ).withKey(coto.id.uuid) // Reset the state when the coto is changed
    )

  private def articleMainCoto(
      coto: Coto,
      onNavigate: Coto => Into[AppMsg]
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    PartsCoto.article(coto, dispatch, Seq(("main-coto", true)))(
      ToolbarCoto(coto, detail = true),
      PartsCoto.ulParents(
        context.repo.parentsOf(coto.id),
        onNavigate
      ),
      header()(
        PartsCoto.divAttributes(coto),
        PartsCoto.addressAuthor(coto)
      ),
      div(className := "body")(
        PartsCoto.detailContent(coto, true)
      ),
      PartsCoto.articleFooter(coto)
    )

  private def sectionSubCotos(
      subCotos: Siblings,
      onNavigate: Coto => Into[AppMsg]
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    PartsIto.sectionSiblings(subCotos, "sub-cotos") { case (ito, coto, order) =>
      val repo = context.repo
      val addSubCotoTo =
        // In a sibling group that doesn't belong to the same node of the
        // parent coto (non-main group), the default target cotonoma of a new
        // sibling will be the same as that of the neighboring sibling coto.
        if (ito.nodeId != subCotos.parent.nodeId)
          coto.postedInId
        else
          None
      div(className := "sub")(
        divInsertSubCoto(ito.sourceCotoId, Some(ito.order), addSubCotoTo),
        div(className := "sub-coto")(
          PartsCoto.article(coto, dispatch, Seq(("sub-coto", true)))(
            ToolbarCoto(coto, detail = true),
            ToolbarReorder(ito, order, detail = true),
            PartsIto.buttonSubcotoIto(ito, detail = true),
            PartsCoto.ulParents(
              repo.parentsOf(coto.id).filter(_._2.id != ito.id),
              onNavigate
            ),
            header()(
              PartsCoto.divAttributes(coto),
              PartsCoto.addressAuthor(coto)
            ),
            div(className := "body")(
              PartsCoto.detailContent(coto, false)
            ),
            PartsCoto.articleFooter(coto),
            div(className := "padding-bottom")(
              divMoveDownButton(coto, onNavigate)
            )
          )
        ),
        Option.when(order.isLast) {
          divInsertSubCoto(ito.sourceCotoId, None, addSubCotoTo)
        }
      )
    }

  private def divMoveDownButton(
      coto: Coto,
      onClickTagger: Coto => Into[AppMsg]
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): Option[ReactNode] =
    Option.when(context.repo.itos.anyFrom(coto.id)) {
      div(className := "has-outgoing-itos")(
        toolButton(
          symbol = "arrow_downward",
          classes = "move-down",
          onClick = e => {
            e.stopPropagation()
            dispatch(onClickTagger(coto))
          }
        )
      )
    }

  private def divInsertSubCoto(
      sourceCotoId: Id[Coto],
      order: Option[Int],
      defaultCotonomaId: Option[Id[Cotonoma]]
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    div(className := "insert-sub-coto")(
      toolButton(
        symbol = "add_circle",
        tip = Some(context.i18n.text.Insert),
        tipPlacement = "bottom",
        classes = "insert-sub-coto",
        disabled = context.modeless.isOpen(ModelessSubcoto.DialogId),
        onClick = _ =>
          dispatch(
            ModelessSubcoto.Msg.Open(sourceCotoId, order, defaultCotonomaId)
          )
      )
    )
}
