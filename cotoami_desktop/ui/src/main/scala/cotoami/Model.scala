package cotoami

import scala.scalajs.js
import org.scalajs.dom.URL
import com.softwaremill.quicklens._

import marubinotto.facade.Nullable
import marubinotto.libs.tauri

import cotoami.backend._
import cotoami.repository._
import cotoami.models._
import cotoami.subparts._
import cotoami.subparts.modeless.ModelessCoto
import cotoami.subparts.modeless.ModelessDialogId
import cotoami.subparts.modeless.ModelessEditCoto
import cotoami.subparts.modeless.ModelessGeomap
import cotoami.subparts.modeless.ModelessNewCoto
import cotoami.subparts.modeless.ModelessNodeProfile
import cotoami.subparts.modeless.ModelessSubcoto

trait Context {
  def time: Time
  def i18n: I18n
  def resourceDir: Option[String]
  def hasOwnerPassword: Boolean
  def databaseFolder: Option[String]
  def uiState: Option[UiState]
  def repo: Root
  def geomap: SectionGeomap.Model
  def modeless: ModelessState
  def stockBrowser: PaneStock.BrowserModel

  // Synchronously convert a device file path to an URL that can be loaded by the webview.
  def resolveResource(path: String): Option[String] = {
    val platformPath =
      path
        .replace("/", tauri.path.sep())
        .stripPrefix(tauri.path.sep())
    resourceDir match {
      case Some(dir) => {
        val absPath = dir + tauri.path.sep() + platformPath
        Some(tauri.core.convertFileSrc(absPath))
      }
      case None => None
    }
  }
}

case class Model(
    url: URL,
    time: Time = Time(),
    i18n: I18n = I18n(),

    // Initial data to be loaded in Main.init()
    systemInfo: Option[SystemInfoJson] = None,
    resourceDir: Option[String] = None,
    hasOwnerPassword: Boolean = false,
    databaseFolder: Option[String] = None, // saved in sessionStorage
    uiState: Option[UiState] = None, // saved in localStorage

    // Repository root
    repo: Root = Root(),

    // Status of syncing with parent nodes
    parentSync: ParentSync = ParentSync(),

    // subparts
    modalStack: Modal.Stack = Modal.Stack(),
    modeless: ModelessState = ModelessState(),
    viewMessages: ViewMessages.Model = ViewMessages.Model(),
    navCotonomas: NavCotonomas.Model = NavCotonomas.Model(),
    nodeTools: SectionNodeTools.Model = SectionNodeTools.Model(),
    search: PaneSearch.Model = PaneSearch.Model(),
    stockBrowser: PaneStock.BrowserModel = PaneStock.BrowserModel(),
    flowInput: SectionFlowInput.Model,
    timeline: SectionTimeline.Model = SectionTimeline.Model(),
    traversals: SectionTraversals.Model = SectionTraversals.Model(),
    geomap: SectionGeomap.Model
) extends Context {
  def path: String = url.pathname + url.search + url.hash

  def focusModelessDialog(dialogId: ModelessDialogId): Model =
    copy(modeless = modeless.focusDialog(dialogId))

  def closeModelessDialog(dialogId: ModelessDialogId): Model =
    copy(modeless = modeless.closeDialog(dialogId))

  def setSystemInfo(info: SystemInfoJson): Model =
    this
      .modify(_.systemInfo).setTo(Some(info))
      .modify(_.time).using(
        _.setZoneOffsetInSeconds(info.time_zone_offset_in_sec)
      )
      .modify(_.i18n).using(i18n =>
        Nullable.toOption(info.locale)
          .map(I18n.fromBcp47)
          .getOrElse(i18n)
      )
      .modify(_.resourceDir).setTo(Nullable.toOption(info.resource_dir))
      .modify(
        _.modalStack.modals.each.when[Modal.Welcome].model.baseFolder
      ).setTo(Nullable.toOption(info.app_data_dir).getOrElse(""))

  def messages: SystemMessages = viewMessages.messages

  def info(message: String, details: Option[String] = None): Model =
    this.modify(_.viewMessages.messages).using(_.info(message, details))
  def error(message: String, details: Option[String] = None): Model =
    this.modify(_.viewMessages.messages).using(_.error(message, details))
  def error(message: String, error: ErrorJson): Model =
    this.modify(_.viewMessages.messages).using(
      _.error(message, Some(js.JSON.stringify(error)))
    )

  def changeUrl(url: URL): Model =
    copy(
      url = url,
      traversals = SectionTraversals.Model()
    )
}

case class ModelessState(
    dialogOrder: Seq[ModelessDialogId] = Seq.empty,
    cotos: Seq[ModelessCoto.Model] = Seq.empty,
    editCoto: Option[ModelessEditCoto.Model] = None,
    geomap: Option[ModelessGeomap.Model] = None,
    newCoto: Option[ModelessNewCoto.Model] = None,
    nodeProfile: Option[ModelessNodeProfile.Model] = None,
    subcoto: Option[ModelessSubcoto.Model] = None
) {
  def nonEmpty: Boolean =
    cotos.nonEmpty ||
      editCoto.nonEmpty ||
      geomap.nonEmpty ||
      newCoto.nonEmpty ||
      nodeProfile.nonEmpty ||
      subcoto.nonEmpty

  def isOpen(dialogId: ModelessDialogId): Boolean =
    dialogId match {
      case ModelessDialogId.CotoDetails(instanceId) =>
        cotos.exists(_.instanceId == instanceId)
      case ModelessDialogId.EditCoto => editCoto.nonEmpty
      case ModelessDialogId.Geomap   => geomap.nonEmpty
      case ModelessDialogId.NewCoto  => newCoto.nonEmpty
      case ModelessDialogId.NodeProfile => nodeProfile.nonEmpty
      case ModelessDialogId.Subcoto  => subcoto.nonEmpty
    }

  def focusDialog(dialogId: ModelessDialogId): ModelessState =
    copy(dialogOrder = dialogOrder.filterNot(_ == dialogId) :+ dialogId)

  def closeDialog(dialogId: ModelessDialogId): ModelessState =
    copy(dialogOrder = dialogOrder.filterNot(_ == dialogId))

  def dialogZIndex(dialogId: ModelessDialogId): Int =
    20 + dialogOrder.indexOf(dialogId).max(0)
}
