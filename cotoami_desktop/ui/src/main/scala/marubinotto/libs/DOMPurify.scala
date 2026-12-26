package marubinotto.libs

import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

@js.native
@JSImport("dompurify", JSImport.Default)
object DOMPurify extends js.Object {
  def sanitize(input: String, config: js.Object): String = js.native
}
