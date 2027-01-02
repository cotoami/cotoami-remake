import AppKit
import WebKit

final class Probe: NSObject, WKNavigationDelegate {
    func webView(_ view: WKWebView, didFinish navigation: WKNavigation!) {
        guard shell else { poll(view); return }
        // Large inline scripts can stall HTML navigation before didFinish.
        do {
            let script = try String(contentsOfFile: path, encoding: .utf8)
            view.evaluateJavaScript(script + "\n;true") { _, error in
                if let error { print(error); exit(1) }
                self.poll(view)
            }
        } catch { print(error); exit(1) }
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
            if ["readonly-ready", "selection-ready"].contains(value) && footer {
                let selection = value == "selection-ready"
                let finish = selection ? "finishSelectionDialog" : "finishReadOnlyDialog"
                for type in [NSEvent.EventType.keyDown, .keyUp] {
                    let event = NSEvent.keyEvent(with: type, location: .zero,
                        modifierFlags: [], timestamp: ProcessInfo.processInfo.systemUptime,
                        windowNumber: window.windowNumber, context: nil, characters: "\u{1b}",
                        charactersIgnoringModifiers: "\u{1b}", isARepeat: false, keyCode: 53)!
                    window.sendEvent(event)
                }
                window.setContentSize(NSSize(width: 640, height: 480))
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                    view.evaluateJavaScript("\(finish)(); true") { ok, error in
                        guard ok as? Bool == true else {
                            print((error as NSError?)?.userInfo ?? [:])
                            exit(1)
                        }
                        print(selection
                            ? "Selection entry, Escape, resize, outside, overflow, keyed rows, actions, teardown"
                            : "Read-only dialog entry, selection, Escape, resize, outside, three stacked returns and closes")
                        exit(0)
                    }
                }
                return
            }
            if value == "footer-keys" && footer {
                self.checkKeys(view, 0)
                return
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

    // Send events only to this test window. Option-Tab includes buttons in WebKit.
    func checkKeys(_ view: WKWebView, _ step: Int) {
        let stage = step % 5
        let script = [
            "showFooter(\(step >= 5)); document.activeElement.tagName === 'INPUT'",
            "document.activeElement.matches('button.open-messages-view')",
            "document.body.getAttribute('calls') === '1' && !!document.querySelector('.system-messages')",
            """
            (() => {
              if (document.body.getAttribute('calls') !== '2' || document.querySelector('.system-messages')) return false
              const r = document.querySelector('.open-messages-view').getBoundingClientRect()
              return [r.left + r.width/2, r.top + r.height/2]
            })()
            """,
            """
            (() => {
              const panel = document.querySelector('.system-messages')
              const viewport = panel.querySelector('.scroll-viewport')
              if (document.body.getAttribute('calls') !== '3' ||
                  viewport.querySelectorAll('.scroll-content > .entry').length !== 100 ||
                  viewport.scrollTop <= 0 ||
                  Math.abs(viewport.scrollHeight - viewport.clientHeight - viewport.scrollTop) > 1) return false
              const close = panel.querySelector('button.close')
              close.click()
              close.click()
              return !panel.isConnected && document.body.getAttribute('calls') === '4'
            })()
            """
        ][stage]
        view.evaluateJavaScript(script) { value, error in
            if stage == 3, let point = value as? [Double], point.count == 2 {
                let pos = NSPoint(x: point[0], y: view.bounds.height - point[1])
                for type in [NSEvent.EventType.leftMouseDown, .leftMouseUp] {
                    let event = NSEvent.mouseEvent(with: type, location: pos, modifierFlags: [],
                        timestamp: ProcessInfo.processInfo.systemUptime, windowNumber: window.windowNumber,
                        context: nil, eventNumber: step, clickCount: 1, pressure: 1)!
                    let target = view.hitTest(view.convert(pos, from: nil))
                    if type == .leftMouseDown { target?.mouseDown(with: event) }
                    else { target?.mouseUp(with: event) }
                }
            } else if value as? Bool != true {
                print("footer activation step", step, error?.localizedDescription ?? "failed")
                exit(1)
            }
            if step == 9 {
                view.evaluateJavaScript("closeFooter(); !document.querySelector('footer')") { ok, _ in
                    guard ok as? Bool == true else { exit(1) }
                    print("12 layout and selection pairs, both branches Tab, Enter, Space, pointer, panel and teardown")
                    exit(0)
                }
                return
            }
            if stage < 3 {
                let chars = ["\t", "\r", " "][stage]
                for type in [NSEvent.EventType.keyDown, .keyUp] {
                    let event = NSEvent.keyEvent(with: type, location: .zero,
                        modifierFlags: stage == 0 ? [.option] : [], timestamp: ProcessInfo.processInfo.systemUptime,
                        windowNumber: window.windowNumber, context: nil, characters: chars,
                        charactersIgnoringModifiers: chars, isARepeat: false, keyCode: [48, 36, 49][stage])!
                    window.sendEvent(event)
                }
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.2) { self.checkKeys(view, step + 1) }
        }
    }
}

let panes = CommandLine.arguments.last == "panes"
let footer = panes || CommandLine.arguments.last == "footer"
let shell = CommandLine.arguments.last == "shell"
let timeline = shell || CommandLine.arguments.last == "timeline"
let app = NSApplication.shared
let config = WKWebViewConfiguration()
if shell { config.websiteDataStore = .nonPersistent() }
let view = WKWebView(frame: NSRect(x: 0, y: 0, width: 500, height: 300), configuration: config)
let window = NSWindow(contentRect: NSRect(x: 0, y: 0, width: timeline ? 900 : 800, height: timeline ? 800 : 600),
                      styleMask: [.titled, .resizable], backing: .buffered, defer: false)
if timeline || footer || CommandLine.arguments.last == "attached" {
    window.contentView = view
    if timeline || footer {
        app.setActivationPolicy(.regular)
        app.activate(ignoringOtherApps: true)
        window.makeKeyAndOrderFront(nil)
        if footer { window.makeFirstResponder(view) }
    }
    window.orderFrontRegardless()
    print("WebKit", Bundle(for: WKWebView.self).infoDictionary?["CFBundleVersion"] ?? "?")
}
let probe = Probe()
view.navigationDelegate = probe
let path = CommandLine.arguments.dropFirst().first ?? "target/vdom-probe/main.js"
if panes {
    // A file navigation creates a back-forward list for the history probe.
    let page = URL(fileURLWithPath: path)
    view.loadFileURL(page, allowingReadAccessTo: page)
} else if shell {
    view.loadHTMLString("<body></body>", baseURL: URL(string: "https://app.cotoami.local/"))
} else {
    let script = try String(contentsOfFile: path, encoding: .utf8)
    view.loadHTMLString("<body><script>window.onerror=m=>document.body.setAttribute('result',m+' '+document.querySelector('[data-stage]')?.getAttribute('data-stage'))</script><script>\(script)\n</script>", baseURL: timeline ? URL(string: "https://app.cotoami.local/") : nil)
}
DispatchQueue.main.asyncAfter(deadline: .now() + (timeline ? 240 : 15)) { exit(2) }
app.run()
