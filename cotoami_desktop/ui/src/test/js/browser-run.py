"""Run only the dedicated release. Serve two static pages without filesystem access."""
import http.server
import json
from pathlib import Path
import subprocess
import threading
import time


class Pages(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == '/focus':
            self.server.focused = True
            self.send_response(204)
            self.end_headers()
            return
        if self.path not in ('/one', '/two'):
            return self.send_error(404)
        self.send_response(200)
        self.send_header('Content-Type', 'text/html')
        self.end_headers()
        action = "clip" if self.path == "/one" else "post"
        self.wfile.write((f'<title>{self.path}</title>' + """
          <input autofocus onfocus="fetch('/focus')">
          <p style="margin-top:200px">fixture selection</p>
          <div style="height:1500px"></div>
          <script>
          setTimeout(() => {
            scrollTo(0, 100)
            setTimeout(() => {
              getSelection().selectAllChildren(document.querySelector("p"))
              const timer = setInterval(() => {
                const button = document.querySelector('[data-cotoami-clip-action="ACTION"]')
                if (button && button.offsetWidth) {
                  clearInterval(timer)
                  button.click()
                }
              }, 50)
              setTimeout(() => clearInterval(timer), 3000)
            }, 150)
          }, 250)
          </script>""".replace("ACTION", action)).encode())


logs = Path.home() / 'Library/Logs/app.cotoami.webviewchecks/render-metrics'
with http.server.ThreadingHTTPServer(('127.0.0.1', 38176), Pages) as server:
    server.focused = False
    threading.Thread(target=server.serve_forever, daemon=True).start()
    before = set(logs.glob('run-*.json'))
    app = subprocess.Popen(['../tauri/target/release/bundle/macos/Shell Checks.app/Contents/MacOS/Cotoami'])
    try:
        for _ in range(180):
            time.sleep(.25)
            for path in set(logs.glob('run-*.json')) - before:
                data = json.loads(path.read_text())
                if data.get('batch') == 'shell':
                    data['results']['childFocus'] = server.focused
                    print(json.dumps(data['results']))
                    raise SystemExit(0 if server.focused and data['results'].get('ok') else 1)
        raise TimeoutError('no shell results')
    finally:
        app.terminate()
        app.wait(timeout=5)
