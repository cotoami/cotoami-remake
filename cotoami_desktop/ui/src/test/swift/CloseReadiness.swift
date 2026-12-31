// Close only a completed disposable app launched by the readiness scripts.
// Match both the identifier and the exact generated bundle path.
import AppKit

let session = CommandLine.arguments[1]
let id = CommandLine.arguments[2]
let suffix = ["Replay":"replay","Checks":"checks","Writes":"writes","Launch":"replay"]
guard let kind = suffix[session], !id.isEmpty, id.allSatisfy({$0.isNumber}) else { exit(2) }
let bundle = URL(fileURLWithPath:"../tauri/target/release/bundle/macos/Readiness \(session) \(id).app", isDirectory:true)
for app in NSRunningApplication.runningApplications(withBundleIdentifier:"app.cotoami.webview" + kind) {
    if app.bundleURL?.standardizedFileURL.path == bundle.standardizedFileURL.path {
        guard app.terminate() else { exit(1) }
        print("Requested normal termination of the disposable \(session) app")
    }
}
