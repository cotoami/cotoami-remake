package marubinotto.examples

/** UTF-16 offsets, as in HTMLTextAreaElement. Only a single list prefix and
  * the first selected line are in scope for this experiment.
  */
object Editing {
  case class Selection(text: String, start: Int, end: Int) {
    def transform(enter: Boolean, outdent: Boolean): Selection = {
      val line = text.lastIndexOf('\n', start - 1) + 1
      val prefix = text.substring(line,start)
      val spaces = prefix.takeWhile(_ == ' ')
      if (enter) {
        val bullet = spaces + "- "
        val insert = if (prefix.startsWith(bullet)) "\n" + bullet else "\n"
        val caret = start + insert.length
        Selection(text.take(start) + insert + text.drop(end),caret,caret)
      } else {
        val remove = if (outdent) text.drop(line).take(2).takeWhile(_ == ' ').length else 0
        val insert = if (outdent) "" else "  "
        def shift(offset: Int) = line.max(offset + insert.length - remove)
        Selection(text.take(line) + insert + text.drop(line + remove),shift(start),shift(end))
      }
    }
  }
}
