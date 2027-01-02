import org.scalajs.linker.interface.ModuleSplitStyle

val scala3Version = "3.7.4"

ThisBuild / scalaVersion := scala3Version

val circeVersion = "0.14.17"

lazy val cotoami = project
  .in(file("."))
  .enablePlugins(ScalaJSPlugin)
  .settings(
    scalaModuleInfo := scalaModuleInfo.value.map(
      _.withOverrideScalaVersion(true)
    ),
    Test / parallelExecution := false,
    scalacOptions ++= Seq(
      "-encoding",
      "utf-8",
      "-deprecation",
      "-feature",
      "-language:implicitConversions",
      "-Wunused:all"
    ),

    // We have a `main` method
    scalaJSUseMainModuleInitializer := true,

    // Emit modules in the most Vite-friendly way.
    // For the best feedback loop with Vite,
    // it is recommended to emit small modules for application code.
    scalaJSLinkerConfig ~= {
      _.withModuleKind(ModuleKind.ESModule)
        .withModuleSplitStyle(
          ModuleSplitStyle.SmallModulesFor(List("cotoami"))
        )
    },
    libraryDependencies ++= Seq(
      "org.scala-js" %%% "scalajs-dom" % "2.8.1",
      "org.scala-js" %%% "scala-js-macrotask-executor" % "1.1.1",
      "io.circe" %%% "circe-core" % circeVersion,
      "io.circe" %%% "circe-generic" % circeVersion,
      "io.circe" %%% "circe-parser" % circeVersion,
      "org.typelevel" %%% "cats-effect" % "3.7.1",
      "org.typelevel" %%% "cats-effect-testkit" % "3.7.1" % Test,
      "co.fs2" %%% "fs2-core" % "3.14.0",
      "com.softwaremill.quicklens" %%% "quicklens" % "1.9.15",
      "io.github.cquiroz" %%% "scala-java-time" % "2.6.0",
      "io.github.cquiroz" %%% "scala-java-locales" % "1.5.4",
      "org.scalatest" %%% "scalatest" % "3.2.19" % Test
    ),
    dependencyOverrides ++= Seq(
      "org.scala-lang" % "scala3-library_3" % scala3Version,
      "org.scala-lang" % "scala3-interfaces" % scala3Version,
      "org.scala-lang" % "tasty-core_3" % scala3Version
    )
  )

// Let the linker inline this method. A Scala inline val can leave stale
// call sites in Zinc when switching between instrumented and ordinary builds.
Compile / sourceGenerators += Def.task {
  val file = (Compile / sourceManaged).value / "RenderMetricsBuild.scala"
  val enabled = sys.env.get("VITE_RENDER_METRICS").contains("1")
  IO.write(file, s"""package marubinotto
object RenderMetricsBuild {
  @inline def installed: Boolean = $enabled && scala.scalajs.js.typeOf(RenderMetrics) != "undefined"
}
""")
  Seq(file)
}.taskValue

// Set COTOAMI_VDOM_PATH=0 to restore the React footer on a fresh build.
Compile / sourceGenerators += Def.task {
  val file = (Compile / sourceManaged).value / "FooterBuild.scala"
  val enabled = sys.env.getOrElse("COTOAMI_VDOM_PATH", "1") == "1"
  val fullFooter = enabled && sys.env.get("COTOAMI_VDOM_FOOTER").contains("1")
  val dialogs = enabled && sys.env.get("COTOAMI_VDOM_DIALOGS").contains("1")
  val navigation = enabled && sys.env.get("COTOAMI_VDOM_NAVIGATION").contains("1")
  val lists = enabled && sys.env.get("COTOAMI_VDOM_LISTS").contains("1")
  val timeline = enabled && sys.env.get("COTOAMI_VDOM_TIMELINE").contains("1")
  val messages = enabled && sys.env.get("COTOAMI_VDOM_MESSAGES").contains("1")
  val flowHeader = enabled && sys.env.get("COTOAMI_VDOM_FLOW_HEADER").contains("1")
  val searchHeader = enabled && sys.env.get("COTOAMI_VDOM_SEARCH_HEADER").contains("1")
  val selection = enabled && sys.env.get("COTOAMI_VDOM_SELECTION").contains("1")
  val newPassword = enabled && sys.env.get("COTOAMI_VDOM_NEW_PASSWORD").contains("1")
  val status = enabled && sys.env.get("COTOAMI_VDOM_STATUS").contains("1")
  val browser = enabled && sys.env.get("COTOAMI_VDOM_BROWSER").contains("1")
  val browserRoot = enabled && sys.env.get("COTOAMI_VDOM_BROWSER_ROOT").contains("1")
  val desktopRoot = enabled && sys.env.get("COTOAMI_VDOM_DESKTOP_ROOT").contains("1")
  val editor = enabled && sys.env.get("COTOAMI_VDOM_EDITOR").contains("1")
  IO.write(file, s"""package cotoami.subparts
object FooterBuild {
  @inline def useVDom: Boolean = $enabled
  @inline def fullFooter: Boolean = $fullFooter
}
object PanelBuild {
  @inline def desktopRoot: Boolean = $desktopRoot
  @inline def browserRoot: Boolean = $browserRoot
  @inline def browser: Boolean = $browser
  private lazy val browserWindow = cotoami.browser.App.isCurrentWindow(
    new org.scalajs.dom.URL(org.scalajs.dom.window.location.href))
  @inline def editor: Boolean =
    $editor || (if (desktopRoot == browserRoot) desktopRoot
                else if (browserWindow) browserRoot else desktopRoot)
  @inline def lists: Boolean = $lists
  @inline def timeline: Boolean = $timeline
  @inline def flowHeader: Boolean = $flowHeader
  @inline def searchHeader: Boolean = $searchHeader
  @inline def dialogs: Boolean = $dialogs
  @inline def navigation: Boolean = $navigation
  @inline def messages: Boolean = $messages
  @inline def selection: Boolean = $selection
  @inline def newPassword: Boolean = $newPassword
  @inline def status: Boolean = $status
}
""")
  Seq(file)
}.taskValue
