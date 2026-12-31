import AppKit
import WebKit

final class Probe: NSObject, WKNavigationDelegate {
    func webView(_ view: WKWebView, didFinish navigation: WKNavigation!) {
        view.evaluateJavaScript("document.body.getAttribute('result')") { result, error in
            guard let value = result as? String else {
                print(error?.localizedDescription ?? "Probe failed")
                exit(1)
            }
            print(value)
            guard value.hasPrefix("events=") else { exit(1) }
            exit(0)
        }
    }
}

let app = NSApplication.shared
let view = WKWebView(frame: NSRect(x: 0, y: 0, width: 500, height: 300))
let probe = Probe()
view.navigationDelegate = probe
let script = try String(contentsOfFile: "target/vdom-probe/main.js", encoding: .utf8)
view.loadHTMLString("<body><script>window.onerror=m=>document.body.setAttribute('result',m)</script><script>\(script)\n</script>", baseURL: nil)
DispatchQueue.main.asyncAfter(deadline: .now() + 15) { exit(2) }
app.run()
