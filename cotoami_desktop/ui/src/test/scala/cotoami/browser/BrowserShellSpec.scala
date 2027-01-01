package cotoami.browser

import org.scalatest.funsuite.AnyFunSuite

class BrowserShellSpec extends AnyFunSuite {
  import VBrowserShell.*
  import Msg.*

  private val start = State("", "", false)

  test("native updates retain the edited URL until blur") {
    val editing = update(update(start, Focus), Edit("draft"))
    val changed = update(editing, Snapshot("actual", true, true, false))
    assert(changed.actualUrl == "actual" && changed.draftUrl == "draft")
    assert(changed.loading && changed.canGoBack && !changed.canGoForward)
    assert(update(changed, Blur).draftUrl == "actual")
  }

  test("navigation resets errors and replaces both URLs even during editing") {
    val failed = update(update(start, Focus), Failed("invalid"))
    assert(!failed.loading && failed.error.contains("invalid"))
    val next = update(failed, Navigate("next"))
    assert(next.error.isEmpty && next.loading && next.editing)
    assert(next.actualUrl == "next" && next.draftUrl == "next")
  }

  test("blank child URLs remain empty") {
    assert(BrowserShell.applyStateUrl("about:blank").isEmpty)
    assert(
      BrowserShell.applyStateUrl("tauri://localhost/browser-blank.html").isEmpty
    )
  }
}
