package cotoami.subparts

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import org.scalajs.dom
import org.scalatest.funsuite.AsyncFunSuite
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

@js.native
@JSImport("node:buffer", "resolveObjectURL")
object BlobLookup extends js.Function1[String, js.UndefOr[dom.Blob]] {
  def apply(url: String): js.UndefOr[dom.Blob] = js.native
}

class IconUrlSpec extends AsyncFunSuite {
  override implicit def executionContext: scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor

  test("closing the preview during cropping leaves the save URL alive until failure") {
    val blob = new dom.Blob(js.Array("image"))
    val preview = dom.URL.createObjectURL(blob)
    var save = ""
    val failure = new Exception("crop")
    modals.ModalNodeIcon.withImageUrl(blob) { url =>
      IO {
        save = url
        dom.URL.revokeObjectURL(preview)
        assert(BlobLookup(url).isDefined)
        throw failure
      }
    }.attempt.map { result =>
      assert(result == Left(failure))
      assert(save != preview && !BlobLookup(save).isDefined)
    }.unsafeToFuture()
  }
}
