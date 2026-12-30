package marubinotto.rendering

object TimelineFixture {
  case class Post(id: String, text: String)

  case class Model(
      posts: Vector[Post],
      selected: Option[String] = None,
      query: String = "",
      queryInputKey: Int = 0
  )

  enum Msg {
    case Prepend(post: Post)
    case Edit(id: String, text: String)
    case MoveToFront(id: String)
    case Remove(id: String)
    case Select(id: String)
    case QueryInput(value: String)
    case ClearQuery
  }

  val initial = Model(Vector(
    Post("a", "First"),
    Post("b", "Second"),
    Post("c", "Third")
  ))

  def update(model: Model, msg: Msg): Model = msg match {
    case Msg.Prepend(post) => model.copy(posts = post +: model.posts)
    case Msg.Edit(id, text) =>
      model.copy(posts = model.posts.map {
        case post if post.id == id => post.copy(text = text)
        case post                  => post
      })
    case Msg.MoveToFront(id) =>
      val (front, rest) = model.posts.partition(_.id == id)
      model.copy(posts = front ++ rest)
    case Msg.Remove(id) =>
      model.copy(
        posts = model.posts.filterNot(_.id == id),
        selected = model.selected.filterNot(_ == id)
      )
    case Msg.Select(id)        => model.copy(selected = Some(id))
    case Msg.QueryInput(value) => model.copy(query = value)
    case Msg.ClearQuery =>
      model.copy(query = "", queryInputKey = model.queryInputKey + 1)
  }
}
