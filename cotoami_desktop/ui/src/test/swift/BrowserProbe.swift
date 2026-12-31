import AppKit
import WebKit

final class Probe: NSObject, WKNavigationDelegate {
    func webView(_ view: WKWebView, didFinish navigation: WKNavigation!) {
        poll(view)
    }

    func poll(_ view: WKWebView) {
        view.evaluateJavaScript("document.body.getAttribute('result')") { result, error in
            if result is NSNull && error == nil {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) { self.poll(view) }
                return
            }
            guard let value = result as? String else {
                print(error?.localizedDescription ?? "Probe failed")
                exit(1)
            }
            if value == "resize" && view.window != nil {
                view.window?.setContentSize(NSSize(width: 800, height: 740))
                view.evaluateJavaScript("document.body.removeAttribute('result')") { _, _ in self.poll(view) }
                return
            }
            print(value)
            guard value.hasPrefix("events=") || value.hasPrefix("bridge ") || value.hasPrefix("interactions ") else { exit(1) }
            exit(0)
        }
    }
}

let timeline = CommandLine.arguments.last == "timeline"
let app = NSApplication.shared
let view = WKWebView(frame: NSRect(x: 0, y: 0, width: 500, height: 300))
let window = NSWindow(contentRect: NSRect(x: 0, y: 0, width: timeline ? 900 : 800, height: timeline ? 800 : 600),
                      styleMask: [.titled, .resizable], backing: .buffered, defer: false)
if timeline || CommandLine.arguments.last == "attached" {
    window.contentView = view
    if timeline {
        app.setActivationPolicy(.regular)
        app.activate(ignoringOtherApps: true)
        window.makeKeyAndOrderFront(nil)
    }
    window.orderFrontRegardless()
    print("WebKit", Bundle(for: WKWebView.self).infoDictionary?["CFBundleVersion"] ?? "?")
}
let probe = Probe()
view.navigationDelegate = probe
let path = CommandLine.arguments.dropFirst().first ?? "target/vdom-probe/main.js"
let script = try String(contentsOfFile: path, encoding: .utf8)
view.loadHTMLString("<body><script>window.onerror=m=>document.body.setAttribute('result',m+' '+document.querySelector('[data-stage]')?.getAttribute('data-stage'))</script><script>\(script)\n</script>", baseURL: timeline ? URL(string: "https://app.cotoami.local/") : nil)
DispatchQueue.main.asyncAfter(deadline: .now() + (timeline ? 240 : 15)) { exit(2) }
app.run()
