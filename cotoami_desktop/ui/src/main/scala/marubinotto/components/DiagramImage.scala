package marubinotto.components

import scala.concurrent.{Future, Promise}
import scala.scalajs.js
import scala.scalajs.js.typedarray.Uint8Array
import org.scalajs.dom
import org.scalajs.macrotaskexecutor.MacrotaskExecutor.Implicits._
import marubinotto.libs.tauri.core

private case class DiagramImage(svg: String) {
  lazy val url =
    "data:image/svg+xml;charset=utf-8," + js.URIUtils.encodeURIComponent(svg)

  private def png(): Future[dom.Blob] = {
    val image = dom.document.createElement("img").asInstanceOf[DecodableImage]
    image.src = url
    image.decode().toFuture.flatMap { _ =>
      val canvas =
        dom.document.createElement("canvas").asInstanceOf[ExportCanvas]
      val scale =
        math.min(2, 4096.0 / math.max(image.naturalWidth, image.naturalHeight))
      canvas.width = math.max(1, math.round(image.naturalWidth * scale).toInt)
      canvas.height = math.max(1, math.round(image.naturalHeight * scale).toInt)
      canvas.getContext("2d").asInstanceOf[dom.CanvasRenderingContext2D]
        .drawImage(image, 0, 0, canvas.width, canvas.height)
      val encoded = Promise[dom.Blob]()
      canvas.toBlob(blob => {
        if (blob == null) encoded.failure(new Exception("PNG export failed"))
        else encoded.success(blob)
      })
      encoded.future
    }
  }

  def save(format: String): Future[Unit] = {
    val image =
      if (format == "png") png()
      else
        Future.successful(
          new dom.Blob(
            js.Array(svg),
            new dom.BlobPropertyBag { `type` = "image/svg+xml" }
          )
        )
    image.flatMap { blob =>
      if (core.isTauri()) blob.arrayBuffer().toFuture.flatMap { buffer =>
        val bytes = js.Dynamic.global.Array.from(new Uint8Array(buffer))
        core.invoke[Unit](
          "save_diagram",
          js.Dynamic.literal(format = format, data = bytes)
        ).toFuture
      }
      else {
        val link = dom.document.createElement("a").asInstanceOf[dom.html.Anchor]
        link.href = dom.URL.createObjectURL(blob)
        link.download = "diagram." + format
        link.click()
        dom.window.setTimeout(() => dom.URL.revokeObjectURL(link.href), 30000)
        Future.successful(())
      }
    }
  }
}

@js.native
private trait DecodableImage extends dom.html.Image {
  def decode(): js.Promise[Unit] = js.native
}

@js.native
private trait ExportCanvas extends dom.html.Canvas {
  def toBlob(callback: js.Function1[dom.Blob, Unit]): Unit = js.native
}
