package cotoami.subparts

import cotoami.{Context, Into, Main, Model, Msg}
import cotoami.subparts.modeless.*
import marubinotto.vdom.{VNode, html as v}

/** Complete desktop tree for the isolated renderer comparison. */
private[cotoami] object AppView {
  def apply(model: Model, timeline: TimelineView, send: Msg => Unit): VNode = {
    given Context = model
    given (Into[Msg] => Unit) = Main.AppDispatch(send, Some(timeline))
    val lists = new ArticleLists(timeline)
    val panels = model.modeless
    v.group()(
      AppHeader.view(model),
      AppBody.view(model, timeline),
      v.footer()(AppFooter.content(model.path, model.messages.lastEntry)),
      Option.when(model.viewMessages.open)(
        v.section(v.className := "system-messages")(ViewMessages.content(model.viewMessages))),
      v.group()(panels.cotos.map(m => v.group(Some(m.instanceId))(ModelessCoto.view(m, lists)))),
      panels.editCoto.map(ModelessEditCoto.view(_, lists)),
      panels.geomap.map(_ => v.div(v.className := "modeless-dialog-layer",
        v.zIndex := panels.dialogZIndex(ModelessGeomap.DialogId).toString)(ModelessGeomap.panel)),
      panels.newCoto.map(ModelessNewCoto.view(_, lists)),
      panels.nodeProfile.map(ModelessNodeProfile.view(_, lists)),
      panels.subcoto.map(ModelessSubcoto.view(_, lists)),
      Modal.topDialog(model, Some(lists)).map(_.view)
    )
  }
}
