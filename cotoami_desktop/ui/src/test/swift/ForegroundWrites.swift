// The first launch uses open. Re-open the existing window once for each
// relaunched PID, including when the new process starts behind the previous one.
import AppKit

let id = CommandLine.arguments[1]
guard !id.isEmpty && id.allSatisfy({$0.isNumber}) else { exit(2) }
let bundle = URL(fileURLWithPath:"../tauri/target/release/bundle/macos/Readiness Writes \(id).app", isDirectory:true)
let deadline = Date().addingTimeInterval(900)
var observed = Set<pid_t>()
while observed.count < 18 && Date() < deadline {
    for app in NSRunningApplication.runningApplications(withBundleIdentifier:"app.cotoami.webviewwrites") {
        guard app.bundleURL?.standardizedFileURL.path == bundle.standardizedFileURL.path,
              app.isFinishedLaunching, !app.isTerminated,
              observed.insert(app.processIdentifier).inserted else { continue }
        RunLoop.current.run(until:Date().addingTimeInterval(1))
        if !app.isTerminated && !app.isActive {
            let open = Process()
            open.executableURL = URL(fileURLWithPath:"/usr/bin/open")
            open.arguments = [bundle.standardizedFileURL.path]
            try open.run()
            open.waitUntilExit()
            RunLoop.current.run(until:Date().addingTimeInterval(0.5))
        }
        print("Launch \(observed.count) foreground \(app.isActive)")
        fflush(stdout)
    }
    RunLoop.current.run(until:Date().addingTimeInterval(0.25))
}
