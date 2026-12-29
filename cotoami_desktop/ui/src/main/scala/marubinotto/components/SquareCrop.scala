package marubinotto.components

/** A square selection in source pixels, independent of the preview size. */
case class SquareCrop private (
    width: Int,
    height: Int,
    zoom: Int,
    x: Double,
    y: Double
) {
  import SquareCrop.*

  val side: Int = math.max(1, math.round(math.min(width, height) * 100.0 / zoom).toInt)
  val area: Area = Area(math.round(x).toInt, math.round(y).toInt, side)

  private def bounded(left: Double, top: Double): SquareCrop =
    copy(
      x = left.max(0).min(width - side),
      y = top.max(0).min(height - side)
    )

  def zoomTo(percent: Int): SquareCrop = {
    val next = copy(zoom = percent.max(MinZoom).min(MaxZoom))
    val shift = (side - next.side) / 2.0
    next.bounded(x + shift, y + shift)
  }

  def drag(dx: Double, dy: Double, previewSize: Double): SquareCrop =
    if (previewSize <= 0) this
    else bounded(x - dx * side / previewSize, y - dy * side / previewSize)
}

object SquareCrop {
  val MinZoom = 100
  val MaxZoom = 300
  case class Area(x: Int, y: Int, side: Int)

  def centered(width: Int, height: Int): SquareCrop = {
    require(width > 0 && height > 0)
    val side = math.min(width, height)
    SquareCrop(width, height, MinZoom, (width - side) / 2.0, (height - side) / 2.0)
  }
}
