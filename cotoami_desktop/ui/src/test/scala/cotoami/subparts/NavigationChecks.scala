package cotoami.subparts

import cotoami.{Into, Model, Msg}
import cotoami.models.*
import cotoami.subparts.modals.*
import marubinotto.react.{ReactNode, html}
import org.scalajs.dom

private class PanelObserver extends scala.scalajs.js.Object {
  def observe(element: scala.scalajs.js.Any): Unit = ()
  def unobserve(element: scala.scalajs.js.Any): Unit = ()
  def disconnect(): Unit = ()
}

object NavigationChecks {
  def run(base: Model, host: dom.Element, render: ReactNode => Unit): Unit = {
    val date = "2026-01-01T00:00:00"
    val node = Node(Id("n"), new dom.Blob(scala.scalajs.js.Array("icon")), "N", None, 1, date)
    val a = Cotonoma(Id("a"), node.id, Id("p"), "<a>", date, date)
    val b = a.copy(id = Id("b"), name = "部屋")
    var calls = Vector.empty[(Int, Msg)]
    def send(i: Int): Into[Msg] => Unit = m => calls :+= (i -> m.into)
    def el(css: String) = host.querySelector(css).asInstanceOf[dom.HTMLElement]
    def button(css: String) = el(css).asInstanceOf[dom.html.Button]
    def show(i: Int): Unit = {
      val rooms = base.repo.cotonomas.putAll(Seq(a, b)).copy(
        focusedId = Some(b.id), superIds = Seq(a.id))
      given Model = base.copy(repo = base.repo.copy(cotonomas = rooms),
        i18n = I18n.fromBcp47(if (i == 1) "en" else "ja"))
      given (Into[Msg] => Unit) = send(i)
      import SectionPins.Layout
      val parent = Coto(a.cotoId, node.id, None, node.id, Some("parent"),
        None, None, None, None, false, None, None, date, date)
      val ito = Ito(Id("i"), node.id, node.id, parent.id, b.cotoId, None, None, 0, date, date)
      render(html.div()(
        SectionPins.layoutSwitch(if (i == 1) a else b,
          if (i == 1) Layout.Document else Layout.Masonry(491)),
        SectionPins.sectionSuperCotonomas(),
        SectionTraversals.divParents(Seq(parent -> ito), i),
        NavNodes(summon[Model], UiState()),
        NavCotonomas(NavCotonomas.Model(loadingRecent = i == 2), SectionNodeTools.Model())(node)
      ))
    }
    show(1)
    val columns = button(".layout-columns")
    val tip = columns.getAttribute("data-tooltip")
    val viewport = el(".scroll-viewport")
    val parent = button(".parent")
    val link = el(".of-focused a")
    require(link.textContent == "<a>" && button(".layout-document.selected").disabled)
    button(".layout-document").click()
    button(".all").click()
    columns.focus()
    show(2)
    require(dom.document.activeElement == columns && tip != columns.getAttribute("data-tooltip"))
    require(button(".layout-masonry.selected").disabled && viewport == el(".scroll-viewport"))
    require(el(".scroll-content .more").getAttribute("aria-busy") == "true")
    columns.click()
    link.click()
    parent.click()
    button(".fold").click()
    button(".more-sub-cotonomas").click()
    el("a.home").click()
    require(calls == Vector(
      SectionPins.Msg.SwitchLayout(b.id, SectionPins.Layout.Columns).into,
      Msg.FocusCotonoma(a), SectionTraversals.Msg.StepToParent(2, parentId = a.cotoId).into,
      Msg.SetPaneOpen(NavNodes.PaneName, false), NavCotonomas.Msg.FetchMoreSubs.into,
      Msg.UnfocusCotonoma
    ).map(2 -> _), calls.toString)
    render(ReactNode.empty)
    columns.click()
    parent.click()
    link.click()
    require(calls.size == 6)
    show(3)
    require(columns != button(".layout-columns"))
    given Model = base
    given (Into[Msg] => Unit) = send(4)
    def confirm(lang: String, author: Option[Node]): Unit = {
      val text = I18n.fromBcp47(lang).text
      val message = text.ConfirmDeleteOthersCoto(author)
      render(ModalConfirm(ModalConfirm.Model(message, Msg.UnfocusNode)))
    }
    val css = "section.confirmation-message .delete-others-coto"
    confirm("en", Some(node))
    require(el(css).textContent == "As an owner, you are about to delete a coto posted by:N")
    require(el(css + " img.node-icon").getAttribute("alt") == "N")
    el(css + " .node").click()
    require(calls.last == (4 -> modeless.ModelessNodeProfile.Msg.Open(node.id).into))
    calls = calls.dropRight(1)
    confirm("ja", Some(node))
    require(el(css).textContent == "N さんの投稿をオーナーとして削除してもよろしいですか？")
    confirm("ja", None)
    require(el(css).textContent == " さんの投稿をオーナーとして削除してもよろしいですか？")
    render(ModalConfirm(ModalConfirm.Model("message", Msg.UnfocusNode)))
    require(el("section.confirmation-message").textContent == "message")
    val ok = button(".buttons button:last-child")
    button(".buttons .cancel").click()
    ok.click()
    require(calls.takeRight(2).map(_._2) == Vector(
      Modal.Msg.CloseModal(classOf[Modal.Confirm]).into, ModalConfirm.Msg.Confirm.into))
    val done = ParentSyncEnd(node.id, Some(2d -> 4d), None)
    def sync(state: ParentSync): Unit =
      render(ModalParentSync(ModalParentSync.Model(), state))
    val progress = ParentSyncProgress(Id("other"), 1, 5)
    val initial = ParentSync().progress(progress)
    sync(initial)
    require(el("h1").textContent.endsWith("Syncing with Remote Nodes"))
    require(el(".syncing h2").textContent == "Syncing" && el(".synced") == null)
    require(el(".not-found").textContent == s"Node not found: ${progress.nodeId}")
    val bar = el("progress")
    require(el(".progress").textContent == "1/5")
    val mixed = initial.end(done).progress(progress.copy(progress = 3))
    sync(mixed)
    require(bar == el("progress") && bar.getAttribute("value") == "3")
    require(el(".progress").textContent == "3/5" && el(".synced h2").textContent == "Synced")
    require(el(".range").textContent == "2 to 4")
    val close = button(".synced button")
    require(close.disabled && el("progress").getAttribute("max") == "5")
    close.click()
    require(calls.size == 8 && close.textContent == "OK")
    sync(mixed.end(ParentSyncEnd(progress.nodeId, None, Some("<offline>"))))
    require(el(".syncing") == null && el(".error").textContent == "<offline>")
    require(el(".synced li:first-child .result") == null)
    require(close == button(".synced button") && !close.disabled && el(".changes").textContent == "(3 changes)")
    close.click()
    ok.click()
    require(calls.size == 9 && calls.last._2 == ModalParentSync.Msg.Close.into)
    val other = node.copy(id = Id("remote"), name = "<remote>")
    try {
      val server = Server(ServerNode(other.id, date, "", false), None,
        Some(Server.NotConnected.Connecting(None)), None)
      val nodes = base.repo.nodes.put(node).put(other).copy(
        localId = Some(node.id), selfSettings = Some(LocalNode(node.id, None, false, None)),
        focusedId = Some(other.id),
        parents = base.repo.nodes.parents.append(ParentNode(other.id, date, 0, None, None, false)),
        servers = base.repo.nodes.servers.put(server))
      val model = base.copy(repo = base.repo.copy(nodes = nodes))
      locally {
        import marubinotto.vdom.{Root, html as v}
        val container = dom.document.createElement("div")
        val root = new Root(container)
        var events = Vector.empty[Msg]
        given (Msg => Unit) = msg => events :+= msg
        def showFrame(ui: UiState, browserOpen: Boolean): Unit =
          root.render(AppBody.frame(model.copy(uiState = Some(ui)))(
            v.div()("nodes"), v.div()("rooms"),
            AppMain.frame(ui, browserOpen, v.div()("flow"), v.div()("stock")),
            sys.error("inactive search was evaluated")
          ))
        try {
          showFrame(UiState(), false)
          assert(container.querySelectorAll(".split-pane").length == 2)
          assert(container.querySelector(".stock .pane-toggle") != null)
          showFrame(UiState().swapPane, true)
          assert(container.querySelector(".stock .pane-toggle") == null)
          assert(container.querySelector(".flow.split-pane-right") != null)
          showFrame(UiState().setPaneOpen(PaneFlow.PaneName, false), false)
          container.querySelector(".flow.folded").asInstanceOf[dom.HTMLElement].click()
          assert(events == Vector(AppMain.Msg.SetPaneFlowOpen(true).into))
        } finally root.unmount()
      }
      locally {
        given Model = model
        var events = Vector.empty[Msg]
        given (Into[Msg] => Unit) = msg => events :+= msg.into
        val container = dom.document.createElement("div")
        val root = marubinotto.vdom.Root(container)
        val stack = Modal.Stack().open(Modal.ParentSync()).open(Modal.SwitchNode(node, other))
        def showStack(value: Modal.Stack): Unit =
          root.render(Modal.topDialog(model.copy(modalStack = value)).get.view)
        try {
          showStack(stack)
          val close = container.querySelector("dialog.switch-node[open] header .close").asInstanceOf[dom.html.Button]
          close.click()
          showStack(stack.close(classOf[Modal.SwitchNode]))
          close.click()
          require(events == Vector(Modal.Msg.CloseModal(classOf[Modal.SwitchNode]).into))
          require(container.querySelector("dialog.parent-sync header .close") == null)
          require(container.querySelector("dialog.parent-sync[open]") != null)
          root.render(PaneStock.mapContent(model, UiState()))
          container.querySelector(".change-split-orientation").asInstanceOf[dom.html.Button].click()
          require(events.last == PaneStock.Msg.SetMapOrientation(true).into)
        } finally root.unmount()
      }
      def switch(lang: String, busy: Boolean, error: Option[String] = None): Unit = {
        val ctx = model.copy(i18n = I18n.fromBcp47(lang))
        val text = ctx.i18n.text
        render(ModalSwitchNode(ModalSwitchNode.Model(node, other, busy, error))(using ctx, send(4)))
        require(el("h1").textContent.endsWith(text.ModalSwitchNode_title))
        require(el(".preview p").textContent == text.ModalSwitchNode_message)
        require(button(".buttons button:last-child").textContent == text.ModalSwitchNode_switch)
        require(button(".buttons .cancel").textContent == text.Cancel)
      }
      switch("en", false)
      val action = button(".buttons button:last-child")
      require(el(".current .name").textContent == node.name)
      require(el(".current .is-local").textContent == "(local)")
      require(el(".switching-to .is-local") == null)
      require(el(".switching-to .name").textContent == other.name)
      action.click()
      switch("ja", true)
      require(action == button(".buttons button:last-child"))
      require(action.disabled && action.getAttribute("aria-busy") == "true")
      action.click()
      switch("ja", false, Some("<offline>"))
      require(el("section.error").textContent == "<offline>")
      require(!action.disabled && action.getAttribute("aria-busy") == "false")
      el(".switching-to .node").click()
      button(".buttons .cancel").click()
      render(ReactNode.empty)
      action.click()
      require(calls.drop(9) == Vector(
        4 -> ModalSwitchNode.Msg.Switch.into,
        4 -> modeless.ModelessNodeProfile.Msg.Open(other.id).into,
        4 -> Modal.Msg.CloseModal(classOf[Modal.SwitchNode]).into
      ))
      calls = calls.dropRight(2)
      def navigation(pending: Boolean): Unit = render(html.div()(
        NavNodes(model, UiState())(using model, send(5)),
        NavCotonomas(NavCotonomas.Model(), SectionNodeTools.Model(pending))(other)(using model, send(5))
      ))
      navigation(false)
      require(button("li.parent button").disabled && el(".status .busy") != null)
      button("li.self button").click()
      val toggle = el(".sync-switch input").asInstanceOf[dom.html.Input]
      val details = el("details")
      details.setAttribute("open", "")
      toggle.click()
      require(toggle.checked && calls.last._2 == SectionNodeTools.Msg.SetSyncDisabled(other.id, true).into)
      navigation(true)
      require(toggle.disabled && details == el("details") && details.hasAttribute("open"))
      val clients = Seq(node, other).map(n => ClientNode(n.id, date, None, false, None))
      def clientsView(pending: Boolean): Unit = render(ModalClients(new ModalClients.Model(
        clientNodes = PaginatedItems(items = clients, totalItems = 2),
        togglingDisabled = if (pending) Set(other.id) else Set.empty
      ))(using model, send(6)))
      clientsView(false)
      require(button(".client .settings button").disabled)
      val enabled = el(".client + .client input").asInstanceOf[dom.html.Input]
      enabled.click()
      require(enabled.checked && calls.last._2 == ModalClients.Msg.SetDisabled(other.id, true).into)
      clientsView(true)
      require(enabled.disabled)
      val db = scala.scalajs.js.Dynamic.literal(folder = "/test", name = "<fixture>", icon = "")
        .asInstanceOf[cotoami.backend.DatabaseOpenedJson]
      def recent(busy: Boolean): Unit = render(ModalWelcome.sectionRecent(
        ModalWelcome.Model(None, processing = busy), Seq(db)))
      recent(false)
      val open = button(".database")
      open.click()
      recent(true)
      require(open.disabled && calls.last._2 == ModalWelcome.Msg.OpenDatabaseIn("/test").into)
      if (PanelBuild.dialogs) {
        val repeated = clients :+ clients.last
        render(ModalClients(new ModalClients.Model(clientNodes = PaginatedItems(items = repeated)))(
          using model, send(6)))
        require(host.querySelectorAll(".row.client").length == 3)
        val completed = ParentSync().end(done)
        sync(completed)
        val previous = el(".synced li")
        sync(completed.end(done.copy(range = None, error = Some("<error>"))))
        require(el(".synced li:last-child") == previous)
        require(host.querySelectorAll(".synced li").length == 2 && el(".error").textContent == "<error>")
      }
      val post = Coto(a.cotoId, node.id, None, node.id, Some("post"),
        None, None, None, None, false, None, None, date, date)
      render(ModalRepost.sectionAlreadyPostedIn(ModalRepost.Model(post, post, Seq(a, b)))(using model))
      require(el(".cotonoma-name").textContent == b.name)
      render(ReactNode.empty)
      require(calls.size == 14, calls.toString)
      render(html.div()(
        AppMain.flowPaneToggle, AppMain.stockPaneToggle, paneToggle(NavCotonomas.PaneName)
      ))
      button(".fold").click()
      button(".pane-toggle + .pane-toggle .unfold").click()
      button(".pane-toggle:last-child .fold").click()
      require(calls.takeRight(3).map(_._2) == Vector(
        AppMain.Msg.SetPaneFlowOpen(false).into,
        AppMain.Msg.SetPaneStockOpen(true).into,
        Msg.SetPaneOpen(NavCotonomas.PaneName, false)
      ))
      import modeless.{ModelessNodeProfile, SectionAsServer}
      def profile(n: Node, value: Server): Unit = {
        val profile = ModelessNodeProfile.Model(n.id)(using model)._1
        render(html.div()(
          ModelessNodeProfile.divSidebar(n, profile)(using model, send(7)),
          ModelessNodeProfile.fieldId(n)(using model),
          ModelessNodeProfile.fieldName(n, None, profile)(using model, send(7)),
          SectionAsServer(value)(using model)
        ))
      }
      profile(other, server)
      val idInput = el(".node-id input").asInstanceOf[dom.html.Input]
      val nameInput = el(".node-name input").asInstanceOf[dom.html.Input]
      require(idInput.readOnly && idInput.value == other.id.uuid)
      require(nameInput.readOnly && nameInput.value == other.name)
      val url = el(".server-url input").asInstanceOf[dom.html.Input]
      val disclosure = el(".server-connection details")
      disclosure.setAttribute("open", "")
      url.focus()
      require(url.readOnly && el(".node-relationship .privileges li") != null)
      profile(node, server.copy(server = server.server.copy(urlPrefix = "https://example.org")))
      require(idInput.value == node.id.uuid && nameInput.value == node.name)
      require(dom.document.activeElement == url && url.value == "https://example.org")
      require(disclosure == el(".server-connection details") && disclosure.hasAttribute("open"))
      import Server.NotConnected
      val labels = model.i18n.text
      def checkServer(
          state: Option[NotConnected],
          css: String,
          title: String,
          message: Option[String] = None
      ): Unit = {
        profile(node, server.copy(notConnected = state))
        require(el(s".server-connection details.$css") == disclosure)
        require(disclosure.hasAttribute("open") && dom.document.activeElement == url)
        require(el(".server-connection summary .name").textContent == title)
        require(Option(el(".server-connection p.message")).map(_.textContent) == message)
        require(disclosure.classList.contains("no-message") == message.isEmpty)
        require((el(".server-connection .busy[aria-busy=true]") != null) == (css == "connecting"))
      }
      checkServer(Some(NotConnected.Connecting(Some("retry"))), "connecting",
        labels.Connection_connecting, Some("retry"))
      checkServer(Some(NotConnected.InitFailed("<bad>")), "error.init-failed",
        labels.Connection_initFailed, Some("<bad>"))
      checkServer(Some(NotConnected.Unauthorized), "error.authentication-failed",
        labels.Connection_authenticationFailed)
      checkServer(Some(NotConnected.SessionExpired), "error.session-expired",
        labels.Connection_sessionExpired)
      checkServer(Some(NotConnected.Disconnected(Some("offline"))), "disconnected",
        labels.Connection_disconnected, Some("offline"))
      checkServer(Some(NotConnected.Disabled), "disabled", labels.Connection_disabled)
      checkServer(None, "connected", labels.Connection_connected)
      val edit = button(".sidebar .edit")
      edit.click()
      render(ReactNode.empty)
      edit.click()
      require(calls.size == 18 && calls.last._1 == 7)
      import modeless.SectionAsClient
      def clientPanel(n: Node): Unit = render(SectionAsClient(new SectionAsClient.Model(
        n.id, client = Some(Client(n, clients.find(_.nodeId == n.id).get,
          Some(ActiveClient(n.id, "127.0.0.1"))))
      ))(using model, send(8)))
      clientPanel(node)
      val reset = button(".reset-password")
      require(reset.disabled && el(".remote-address input").asInstanceOf[dom.html.Input].readOnly)
      clientPanel(other)
      reset.click()
      render(ReactNode.empty)
      reset.click()
      require(calls.size == 19 && calls.last._1 == 8)
      import cotoami.backend.{ClientNodeSession, ClientNodeSessionJson}
      val session = ClientNodeSession(
        scala.scalajs.js.Dynamic.literal(child_privileges = null).asInstanceOf[ClientNodeSessionJson],
        other, None)
      val timeline = new TimelineView(_.run())
      def showDialog(app: Model, i: Int, modal: Modal): Unit = {
        val state = app.copy(modalStack = app.modalStack.open(modal))
        val dispatch = cotoami.Main.AppDispatch(m => calls :+= (i -> m), Some(timeline))
        if (PanelBuild.dialogs && PanelBuild.lists)
          require(Modal.topDialog(state)(using state, dispatch).isDefined)
        render(Modal(state)(using state, dispatch))
      }
      def preview(busy: Boolean): Unit = showDialog(model, 9, Modal.Incorporate(ModalIncorporate.Model(
        nodeSession = Some(session), incorporating = busy)))
      preview(false)
      val add = button(".incorporate .buttons button:last-child")
      button(".incorporate button.cancel").click()
      add.click()
      preview(true)
      require(add.disabled && button(".incorporate button.cancel").disabled)
      val edge = Ito(Id("edge"), node.id, node.id, a.cotoId, Id("target"), None, None, 0, date, date)
      val source = Coto(edge.sourceCotoId, node.id, None, node.id, Some("source"),
        None, None, None, None, false, None, None, date, date)
      val pin = base.copy(i18n = I18n.fromBcp47("ja"), repo = base.repo.copy(
        cotonomas = base.repo.cotonomas.putAll(Seq(a)).copy(focusedId = Some(a.id)),
        cotos = base.repo.cotos.putAll(Seq(source,
          source.copy(id = edge.targetCotoId, content = Some("target"))))))
      def showPin(value: String, busy: Boolean = false): Unit =
        showDialog(pin, 10, Modal.EditIto(ModalEditIto.Model(edge, value, disconnecting = busy)))
      showPin("")
      val field = el(".ito input.description").asInstanceOf[dom.html.Input]
      val cut = button(".edit-ito .disconnect")
      require(el(".edit-ito h1").textContent.contains(pin.i18n.text.Pin))
      require(el(".source-coto").textContent.contains("source"))
      require(el(".target-coto").textContent.contains("target"))
      require(field.placeholder == pin.i18n.text.Ito_description_placeholder)
      require(field.getAttribute("aria-invalid") == "" && button(".edit-ito .save").disabled)
      require(cut.textContent.contains(pin.i18n.text.ModalEditIto_disconnect))
      cut.click()
      showPin("x" * (Ito.DescriptionMaxLength + 1), true)
      require(field.getAttribute("aria-invalid") == "true" && el(".ito .validation-error") != null)
      require(cut.disabled && cut.getAttribute("aria-busy") == "true")
      def editEdge(saving: Boolean): Unit =
        showDialog(base, 4, Modal.EditIto(ModalEditIto.Model(edge, "edited", saving = saving)))
      editEdge(false)
      val save = button(".edit-ito .save")
      require(el(".edit-ito h1").textContent.contains(base.i18n.text.Ito))
      require(field == el(".ito input.description") && field.value == "edited")
      require(field.getAttribute("aria-invalid") == "false" && el(".ito .validation-error") == null)
      if (PanelBuild.dialogs) {
        import scala.scalajs.js
        field.value = "説明"
        field.dispatchEvent(js.Dynamic.newInstance(js.Dynamic.global.globalThis.window.Event)(
          "input", js.Dynamic.literal(bubbles = true)).asInstanceOf[dom.Event])
        require(calls.last == (4 -> ModalEditIto.Msg.DescriptionInput("説明").into))
        calls = calls.init
      }
      save.click()
      editEdge(true)
      require(save.disabled && button(".disconnect").disabled)
      render(ReactNode.empty)
      add.click()
      save.click()
      require(calls.drop(19).map(_._2) == Vector(ModalIncorporate.Msg.Cancel.into,
        ModalIncorporate.Msg.Incorporate.into,
        Modal.Msg.OpenModal(Modal.Confirm(pin.i18n.text.ModalEditIto_confirmDisconnect,
          ModalEditIto.Msg.Disconnect(edge.id))).into, ModalEditIto.Msg.Save.into))
      val one = pin.copy(repo = pin.repo.copy(cotos = pin.repo.cotos.select(edge.targetCotoId)))
      val create = ModalNewIto.Model(source.id)
      val text = pin.i18n.text
      def showNew(m: ModalNewIto.Model): Unit = showDialog(one, 11, Modal.NewIto(m))
      showNew(create)
      require(el(".new-ito h1").textContent.contains(text.ModalNewIto_title))
      require(el(".source").textContent.contains("source") && el(".target").textContent.contains("target"))
      val reverse = button("button.reverse")
      val connect = button("button.connect")
      val clear = el("#clear-selection").asInstanceOf[dom.html.Input]
      require(reverse.textContent == text.ModalNewIto_reverse && connect.textContent == text.ModalNewIto_connect)
      require(clear.checked && el("label.clear-selection").textContent == text.ModalNewIto_clearSelection)
      reverse.click()
      clear.click()
      connect.click()
      showNew(create.copy(toSelection = false, clearSelection = false,
        descriptionInput = "x" * (Ito.DescriptionMaxLength + 1)))
      require(el(".source .selection").textContent.contains("target"))
      require(!clear.checked && connect.disabled && el(".ito .validation-error") != null)
      showNew(create.copy(connecting = true))
      require(clear.disabled && connect.disabled && connect.getAttribute("aria-busy") == "true")
      val many = one.copy(repo = one.repo.copy(cotos = one.repo.cotos.select(Id("third"))))
      showDialog(many, 12, Modal.NewIto(create))
      require(el(".ito input") == null && button("button.selection").textContent == s"${text.ModalSelection_title} (2)")
      button("button.selection").click()
      require(calls.takeRight(4).map(_._2) == Vector(ModalNewIto.Msg.Reverse.into,
        ModalNewIto.Msg.ClearSelectionToggled.into, ModalNewIto.Msg.Connect.into,
        Modal.Msg.OpenModal(Modal.Selection(false)).into))
      if (PanelBuild.dialogs && PanelBuild.selection && PanelBuild.lists) {
        import scala.scalajs.js
        val both = one.copy(repo = one.repo.copy(cotos = one.repo.cotos.select(source.id)))
        showDialog(both, 14, Modal.Selection())
        val close = button("dialog.selection button.close")
        close.focus()
        val row = el("[data-flip-id=target]")
        val rect = row.getBoundingClientRect()
        var reads = Vector.empty[Boolean]
        row.asInstanceOf[js.Dynamic].getBoundingClientRect = (() => {
          reads :+= (el(".selected-cotos [data-flip-id=p]") != null)
          rect
        }): js.Function0[js.Any]
        showDialog(one, 15, Modal.Selection())
        require(reads.headOption.contains(true) && reads.lastOption.contains(false))
        require(el("[data-flip-id=target]") eq row)
        showDialog(one, 16, Modal.Confirm("test", ModalSelection.Msg.Clear))
        require(button("dialog.confirm button.close") == close && dom.document.activeElement == close)
        val count = reads.size
        showDialog(one, 17, Modal.Selection())
        require(button("dialog.selection button.close") == close && dom.document.activeElement == close)
        require(reads.size == count)
        render(ReactNode.empty)
      }
      if (PanelBuild.dialogs && PanelBuild.lists) {
        val disabled = new SelectCotonoma.ExistingCotonoma(a, true)
        val dest = new SelectCotonoma.ExistingCotonoma(b)
        val repost = ModalRepost.Model(source, source, Seq(a), options = Seq(disabled, dest))
        showDialog(pin, 18, Modal.Repost(repost))
        val field = el(".repost input").asInstanceOf[dom.html.Input]
        field.click()
        require(el(".select-menu .highlighted").textContent.contains(b.name))
        field.value = "部"
        import scala.scalajs.js
        def event(name: String): Unit = field.dispatchEvent(
          js.Dynamic.newInstance(js.Dynamic.global.window.Event)(name).asInstanceOf[dom.Event])
        event("input")
        require(el(".select-menu .highlighted") == null)
        showDialog(pin, 19, Modal.Repost(repost.copy(query = "部")))
        require(field == el(".repost input"))
        def enter(): Unit = field.dispatchEvent(js.Dynamic.newInstance(
          js.Dynamic.global.window.KeyboardEvent)("keydown", js.Dynamic.literal(key = "Enter")).asInstanceOf[dom.Event])
        val count = calls.size
        event("compositionstart")
        enter()
        require(calls.size == count)
        event("compositionend")
        enter()
        require(calls.last == (19 -> ModalRepost.Msg.CotonomaSelected(Some(dest)).into))
        require(el(".select-menu") == null && field.value.isEmpty)
        showDialog(pin, 20, Modal.Repost(repost.copy(dest = Some(dest))))
        button(".select-clear").click()
        require(calls.last == (20 -> ModalRepost.Msg.CotonomaSelected(None).into))
        field.click()
      }
      if (PanelBuild.dialogs && PanelBuild.lists) {
        import modeless.ModelessCoto
        val graph = pin.copy(repo = pin.repo.copy(nodes = nodes, cotonomas = base.repo.cotonomas, itos = pin.repo.itos.put(edge)))
        val receiver = cotoami.Main.AppDispatch(m => calls :+= (25 -> m), Some(timeline))
        val detail = ModelessCoto.Model(source)
        render(ModelessCoto(detail)(using graph, receiver))
        val scroll = el(".modeless-host .scroll-viewport")
        require(scroll != null && el(".sub .body").textContent.contains("target"))
        render(ModelessCoto(detail.copy(cotoId = edge.targetCotoId))(using graph, receiver))
        require(el(".modeless-host .scroll-viewport") != scroll)
        require(el(".main-coto .body").textContent.contains("target"))
        button(".main-coto button.parent").click()
        require(calls.last == (25 -> ModelessCoto.Msg.Show(detail.instanceId, source).into))
        render(ReactNode.empty)
      }
      if (PanelBuild.editor && PanelBuild.timeline && PanelBuild.flowHeader && PanelBuild.lists) {
        val receiver = cotoami.Main.AppDispatch(m => calls :+= (26 -> m), Some(timeline))
        val state = pin.timeline.copy(queryInput = "fixture", scrollToLatestKey = 2,
          scrollPos = Some(a.id -> 350.0), cotoIds = PaginatedIds(Set(source.id), Seq(source.id)))
        def flow(t: SectionTimeline.Model): Unit = {
          val app = pin.copy(timeline = t)
          render(PaneFlow(app, UiState())(using app, receiver))
        }
        flow(state)
        val port = el(".flow-host .coto-flow .scroll-viewport")
        require(port.scrollTop == 350 && el(".posts").textContent.contains("source"))
        port.scrollTop = 378
        flow(state.copy(newPostsAvailable = true))
        require(el(".coto-flow .scroll-viewport") == port && port.scrollTop == 378)
        button(".new-message-indicator").click()
        require(calls.last == (26 -> SectionTimeline.Msg.JumpToLatest.into))
        render(ReactNode.empty)
        require(calls.last == (26 -> SectionTimeline.Msg.ScrollAreaUnmounted(a.id, 378).into))
        val editor = SectionFlowInput.view(pin.flowInput, a, new ArticleLists(timeline)(using pin, receiver),
          300, _ => ())(using pin, receiver)
        render(marubinotto.react.VDomHost("test-input", editor))
        require(el(".flow-input textarea") != null)
        button(".new-coto").click()
        render(ReactNode.empty)
      }
      locally {
        import scala.scalajs.js
        import SectionPins.Layout
        val g = js.Dynamic.global.globalThis
        val previous = g.IntersectionObserver
        val resize = g.ResizeObserver
        val raf = g.window.requestAnimationFrame
        val cancel = g.window.cancelAnimationFrame
        val container = dom.document.createElement("div")
        host.appendChild(container)
        val root = new marubinotto.vdom.Root(container)
        val graph = pin.copy(repo = pin.repo.copy(nodes = nodes, itos = pin.repo.itos.put(edge)))
        var received = Vector.empty[Msg]
        def draw(state: Model): Unit =
          root.render(AppView(state, timeline, msg => received :+= msg))
        def desktop(layout: SectionPins.Layout) =
          graph.copy(uiState = Some(UiState().setPaneOpen(PaneStock.PaneName, true).setPinsLayout(a.id, layout)))
        try {
          g.IntersectionObserver = js.constructorOf[PanelObserver]
          g.ResizeObserver = js.constructorOf[PanelObserver]
          g.window.requestAnimationFrame = ((_: js.Any) => 1): js.Function1[js.Any, Int]
          g.window.cancelAnimationFrame = ((_: Int) => ()): js.Function1[Int, Unit]
          draw(base)
          require(container.querySelector("#app-body main") == null)
          val document = desktop(Layout.Document)
          draw(document)
          require(container.querySelector("nav.nodes") != null)
          require(container.querySelector("#pin-edge").textContent.contains("target"))
          container.querySelector("#toc-pin-edge button").asInstanceOf[dom.html.Button].click()
          require(received.last == SectionPins.Msg.ScrollToPin(edge).into, received.toString)
          draw(desktop(Layout.Columns))
          require(container.querySelector(".columns-layout .scrollable-sub-cotos") != null)
          draw(desktop(Layout.Masonry(250)))
          require(container.querySelector(".masonry-item #pin-edge") != null)
          val traversal = new SectionTraversals.Traversal(source.id, Seq(edge.targetCotoId), "fixture")
          draw(document.copy(traversals = SectionTraversals.Model(Seq(traversal))))
          require(container.querySelector("#traversal-0-step-0").textContent.contains("target"))
          container.querySelector(".close-traversal").asInstanceOf[dom.html.Button].click()
          require(received.last == SectionTraversals.Msg.CloseTraversal(0).into)
          val settings = ModelessNodeProfile.Model(other.id)(using graph)._1
          draw(document.copy(modeless = document.modeless.copy(nodeProfile = Some(settings))))
          require(container.querySelector(".modeless-node-profile .server-url") != null)
          require(container.querySelector(".modeless-node-profile .resize-handle") == null)
          val selected = document.copy(modalStack = Modal.Stack().open(Modal.Selection()))
          draw(selected)
          val close = container.querySelector("dialog .close").asInstanceOf[dom.html.Button]
          close.focus()
          draw(selected.copy(modalStack = selected.modalStack.open(Modal.Confirm("test", ModalSelection.Msg.Clear))))
          require(dom.document.activeElement == close)
          draw(selected)
          require(dom.document.activeElement == close)
          draw(base)
        } finally {
          root.unmount()
          container.remove()
          g.IntersectionObserver = previous
          g.ResizeObserver = resize
          g.window.requestAnimationFrame = raf
          g.window.cancelAnimationFrame = cancel
        }
      }
      val initial = ModalPromote.Model(source)._1
      def promote(m: ModalPromote.Model): Unit =
        if (PanelBuild.editor && PanelBuild.dialogs && PanelBuild.lists) showDialog(pin, 13, Modal.Promote(m))
        else render(ModalPromote(m)(using pin, send(13)))
      promote(initial)
      require(el(".promote h1").textContent.contains(text.ModalPromote_title))
      require(el(".cotonoma-form input") != null && el(".coto-form textarea") != null)
      val promoteButton = button("button.promote")
      val previewButton = button("button.preview")
      require(promoteButton.disabled && promoteButton.textContent == text.Promote)
      val ready = initial.copy(cotonomaForm = initial.cotonomaForm.copy(
        nameInput = "room", validation = marubinotto.Validation.Result.validated),
        cotoForm = initial.cotoForm.copy(contentInput = "body"))
      promote(ready)
      require(!promoteButton.disabled && !previewButton.disabled && previewButton.textContent == text.Preview)
      previewButton.click()
      promoteButton.click()
      promote(ready.copy(promoting = true))
      require(promoteButton.disabled && promoteButton.getAttribute("aria-busy") == "true")
      require(calls.takeRight(2).map(_._2) == Vector(
        ModalPromote.Msg.CotoFormMsg(EditorCoto.CotoForm.Msg.TogglePreview).into,
        Modal.Msg.OpenModal(Modal.Confirm(text.ModalPromote_confirm, ModalPromote.Msg.Promote)).into))
      if (PanelBuild.editor && PanelBuild.dialogs && PanelBuild.lists) {
        val name = el(".cotonoma-form input")
        val media = ready.cotoForm.copy(mediaBlob = Some(new dom.Blob(scala.scalajs.js.Array("test"))))
        promote(ready.copy(cotoForm = media))
        val image = el(".media-content img")
        val url = image.getAttribute("src")
        require(url.nonEmpty && el(".cotonoma-form input") == name)
        promote(ready.copy(cotoForm = media.copy(inPreview = true)))
        require(el(".coto-preview .text-content").textContent.contains("body"))
        require(el(".media-content img").getAttribute("src") == url)
        promote(ready)
        require(el(".media-content img") == null && el(".coto-form textarea") != null)
      }
      if (PanelBuild.editor && PanelBuild.dialogs && PanelBuild.lists) {
        import modeless.{ModelessEditCoto, ModelessNewCoto, ModelessSubcoto}
        def receive(id: Int) = cotoami.Main.AppDispatch(m => calls :+= (id -> m), Some(timeline))
        val fresh = ModelessNewCoto.Model(cotoForm = ready.cotoForm, posting = false)
        render(ModelessNewCoto(fresh)(using pin, receive(21)))
        val field = el(".modeless-new-coto textarea")
        require(field != null && el(".modeless-host .input-image") != null)
        render(ModelessNewCoto(fresh.copy(error = Some("retry")))(using pin, receive(22)))
        require(el(".modeless-new-coto textarea") == field && el(".error").textContent == "retry")
        button("button.post").click()
        require(calls.last == (22 -> ModelessNewCoto.Msg.Post.into))
        render(ReactNode.empty)
        render(ModelessEditCoto(ModelessEditCoto.Model(source)._1)(using pin, receive(23)))
        require(el(".modeless-edit-coto textarea") != null)
        button(".modeless-edit-coto .close").click()
        require(calls.last == (23 -> ModelessEditCoto.Msg.Close.into))
        render(ReactNode.empty)
        val dest = new SelectCotonoma.ExistingCotonoma(a)
        render(ModelessSubcoto(ModelessSubcoto.Model(source.id, Seq(dest), None))(using pin, receive(24)))
        require(el(".modeless-subcoto .source").textContent.contains("source"))
        el(".post-to input").click()
        el(".post-to .highlighted").click()
        require(calls.last == (24 -> ModelessSubcoto.Msg.TargetCotonomaSelected(Some(dest)).into))
      }
      render(ReactNode.empty)
      val icon = ModalNodeIcon.Model()
      def showIcon(state: ModalNodeIcon.Model, lang: String): Unit = {
        val ctx = base.copy(i18n = I18n.fromBcp47(lang))
        render(ModalNodeIcon(state)(using ctx, send(6)))
        val text = ctx.i18n.text
        if (state.sourceImage.isEmpty) {
          val (drop, select) = text.ModalNodeIcon_inputImage
          require(el(".input-file label").textContent == drop + select)
          require(el(".input-file label br") != null)
        } else {
          require(el(".crop-frame").getAttribute("aria-label") == text.iconCrop.move)
          require(el(".crop input").getAttribute("aria-label") == text.iconCrop.zoom)
        }
      }
      showIcon(icon, "en")
      showIcon(icon, "ja")
      val blob = new dom.Blob(scala.scalajs.js.Array("image"))
      val selected = icon.copy(sourceImage = Some(blob))
      showIcon(selected, "en")
      val ok = button(".buttons button:last-child")
      require(ok.disabled)
      val previewUrl = el(".crop img").getAttribute("src")
      val cropped = selected.copy(area = Some(marubinotto.components.SquareCrop.Area(0, 0, 10)))
      showIcon(cropped, "ja")
      require(!ok.disabled && el(".crop img").getAttribute("src") == previewUrl)
      ok.click()
      showIcon(cropped.copy(saving = true), "ja")
      require(ok.disabled && ok.getAttribute("aria-busy") == "true")
      ok.click()
      button(".buttons .cancel").click()
      require(calls.takeRight(2).map(_._2) == Vector(
        ModalNodeIcon.Msg.Save.into,
        Modal.Msg.CloseModal(classOf[Modal.NodeIcon]).into))
      render(ReactNode.empty)
    } finally {
      node.revokeIconUrl()
      other.revokeIconUrl()
    }
  }
}
