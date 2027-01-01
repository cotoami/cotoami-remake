package cotoami.i18n

import marubinotto.components.{FixedAspectCrop, ImageViewer}
import marubinotto.react.ReactNode

final case class DeleteOthersPrompt(
    author: Option[cotoami.models.Node],
    before: String = "",
    after: String = ""
)

trait Text {
  val Coto: String
  val Cotonoma: String
  val Ito: String
  val Pin: String
  val Node: String
  val Owner: String
  val Server: String
  val Client: String
  val Window: String

  val imageViewer: ImageViewer.Labels

  val Id: String
  val Name: String
  val Password: String

  val OK: String
  val Cancel: String
  val Post: String
  val Clear: String
  val Insert: String
  val Save: String
  val Edit: String
  val Preview: String
  val Delete: String
  val Repost: String
  val Promote: String
  val Traverse: String
  val Select: String
  val Deselect: String
  val Register: String
  val Back: String

  val DeleteCotonoma: String
  val WriteSubcoto: String
  val OpenMap: String
  val CloseMap: String
  val OpenBrowser: String
  val CloseBrowser: String
  val SwapPane: String
  val LightMode: String
  val DarkMode: String
  val MarkAllAsRead: String
  val PostTo: String

  def Edit(what: String): String
  def Coto_inRemoteNode(nodeName: String): String

  val Node_id: String
  val Node_root: String
  val Node_notYetConnected: String
  val Node_settings: String

  val Ito_description_placeholder: String
  val Ito_editPin: String
  val Ito_editIto: String

  val Owner_title: String
  val Owner_changeTitle: String
  val Owner_reason: String
  val Owner_copy: String
  val Owner_confirm: String
  val Owner_show: String
  val Owner_hide: String
  val Owner_newPassword: String
  val Owner_confirmNewPassword: String
  val Owner_change: String
  val Owner_continue: String
  val Owner_mismatch: String
  val Owner_parent: String
  val Owner_warning: String
  val Owner_reminder: String
  val Owner_switched: String

  val Connection_disabled: String
  val Connection_connecting: String
  val Connection_initFailed: String
  val Connection_authenticationFailed: String
  val Connection_sessionExpired: String
  val Connection_disconnected: String
  val Connection_connected: String

  val ChildPrivileges: String
  val ChildPrivileges_asOwner: String
  val ChildPrivileges_canPostCotos: String
  val ChildPrivileges_canEditItos: String
  val ChildPrivileges_canPostCotonomas: String
  val ChildPrivileges_readOnly: String

  val ConfirmDeleteCoto: String
  def ConfirmDeleteOthersCoto(author: Option[cotoami.models.Node]): DeleteOthersPrompt
  val ConfirmDeleteCotonoma: String

  val NavNodes_allNodes: String
  val NavNodes_addNode: String

  val NavCotonomas_current: String
  val NavCotonomas_recent: String

  val PaneStock_map_dockLeft: String
  val PaneStock_map_dockTop: String
  val PaneStock_map_openModeless: String

  val SectionPins_layout_document: String
  val SectionPins_layout_columns: String
  val SectionPins_layout_masonry: String

  val SectionNodeTools_enableSync: String
  val SectionNodeTools_disableSync: String

  val EditorCoto_placeholder_coto: String
  val EditorCoto_placeholder_summary: String
  val EditorCoto_placeholder_newCotonomaName: String
  val EditorCoto_placeholder_cotonomaName: String
  val EditorCoto_placeholder_cotonomaContent: String
  val EditorCoto_inputImage: String
  val EditorCoto_date: String
  val EditorCoto_location: String
  val EditorCoto_help_selectLocation: String
  def EditorCoto_cotonomaAlreadyExists(cotonomaName: String): String

  val ModalConfirm_title: String

  val ModalWelcome_title: String
  val ModalWelcome_recent: String
  val ModalWelcome_new: String
  val ModalWelcome_new_name: String
  val ModalWelcome_new_baseFolder: String
  val ModalWelcome_new_selectBaseFolder: String
  val ModalWelcome_new_folderName: String
  val ModalWelcome_new_create: String
  val ModalWelcome_open: String
  val ModalWelcome_open_folder: String
  val ModalWelcome_open_selectFolder: String
  val ModalWelcome_open_open: String
  val ModalWelcome_update_beforeVersion: String
  val ModalWelcome_update_afterVersion: String
  val ModalWelcome_update_updateNow: String

  val ModalAppUpdate_title: String
  val ModalAppUpdate_beforeNewVersion: String
  val ModalAppUpdate_beforeCurrentVersion: String
  val ModalAppUpdate_restart: String

  val ModalInputOwnerPassword_title: String
  val ModalInputOwnerPassword_message: String
  val ModalInputOwnerPassword_incorrect: String

  val ModalInputClientPassword_title: String
  val ModalInputClientPassword_message: String

  val ModalNewClientPassword_title: String
  val ModalNewClientPassword_message: String

  val ModalSelection_title: String
  val ModalSelection_clear: String

  val ModalNewIto_title: String
  val ModalNewIto_reverse: String
  val ModalNewIto_clearSelection: String
  val ModalNewIto_connect: String

  val FieldImageMaxSize: String
  val FieldImageMaxSize_placeholder: String

  val FieldOwnerPassword: String

  val SelfNodeServer_title: String
  val SelfNodeServer_url: String
  val SelfNodeServer_clientNodes: String
  val SelfNodeServer_anonymousRead: String
  val SelfNodeServer_confirmEnableAnonymousRead: String
  val SelfNodeServer_anonymousConnections: String

  val AsServer_title: String
  val AsServer_url: String
  val AsServer_connection: String

  val AsClient_title: String
  val AsClient_resetPassword: String
  val AsClient_confirmResetPassword: String
  val AsClient_lastLogin: String
  val AsClient_remoteAddress: String

  val AsChild_title: String

  val ModalIncorporate_title: String
  val ModalIncorporate_nodeUrl: String
  val ModalIncorporate_incorporate: String

  val ModalPromote_title: String
  val ModalPromote_confirm: String

  val ModalEditIto_disconnect: String
  val ModalEditIto_confirmDisconnect: String

  val ModalRepost_title: String
  val ModalRepost_repostTo: String
  val ModalRepost_typeCotonomaName: String
  val ModalRepost_root: String
  val ModalRepost_alreadyPostedIn: String

  val SelectCotonoma_loading: String
  val SelectCotonoma_newCotonoma: String

  val ModalClients_title: String
  val ModalClients_add: String
  val ModalClients_connecting: String
  val ModalClients_nodes: String
  val ModalClients_noClients: String
  val ModalClients_column_name: String
  val ModalClients_column_lastLogin: String
  val ModalClients_column_status: String
  val ModalClients_column_enabled: String

  val ModalNewClient_title: String
  val ModalNewClient_registered: String

  val ModalSwitchNode_title: String
  val ModalSwitchNode_switch: String
  val ModalSwitchNode_message: String

  val iconCrop: FixedAspectCrop.Labels
  val ModalNodeIcon_title: String
  val ModalNodeIcon_inputImage: ReactNode

  val ModelessGeomap_title: String
  val ModelessNewCoto_title: String
  val ModelessNewCoto_confirmDiscardDraft: String
  val ModelessSubcoto_title: String
  val ModelessNodeProfile_title: String
  val ModelessNodeProfile_selfNode: String
  val ModelessNodeProfile_switched: String
  val ModelessNodeProfile_description: String

  val BrowserShell_forward: String
  val BrowserShell_reload: String
  val BrowserShell_trail: String
  val BrowserShell_trailEmpty: String
  val BrowserShell_downloads: String
  val BrowserShell_downloadsEmpty: String
  val BrowserShell_downloadStatusDownloading: String
  val BrowserShell_downloadStatusFinished: String
  val BrowserShell_downloadStatusFailed: String
  val BrowserShell_addressPlaceholder: String
  val BrowserShell_go: String
  val BrowserShell_loadingPage: String
  val BrowserShell_pageReady: String
  val BrowserShell_invalidUrl: String
  val BrowserShell_clipSelection: String
  val BrowserShell_openInWindow: String
  val BrowserShell_close: String
}

object Text {
  def inLang(lang: String, script: String): Text =
    (lang, script) match {
      case ("de", _)                   => text.de
      case ("es", _)                   => text.es
      case ("fr", _)                   => text.fr
      case ("ja", _)                   => text.ja
      case ("ko", _)                   => text.ko
      case ("zh", "Hans") | ("zh", "") => text.zh_cn
      case ("zh", "Hant")              => text.zh_tw
      case _                           => text.en
    }
}
