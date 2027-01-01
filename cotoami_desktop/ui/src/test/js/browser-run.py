"""Run only the dedicated release. Serve two static pages without filesystem access."""
import http.server
import json
from pathlib import Path
import subprocess
import threading
import time


class Pages(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path not in ('/one', '/two'):
            return self.send_error(404)
        self.send_response(200)
        self.send_header('Content-Type', 'text/html')
        self.end_headers()
        self.wfile.write(f'<title>{self.path}</title><input autofocus>'.encode())


logs = Path.home() / 'Library/Logs/app.cotoami.webviewchecks/render-metrics'
with http.server.HTTPServer(('127.0.0.1', 38176), Pages) as server:
    threading.Thread(target=server.serve_forever, daemon=True).start()
    before = set(logs.glob('run-*.json'))
    app = subprocess.Popen(['../tauri/target/release/bundle/macos/Shell Checks.app/Contents/MacOS/Cotoami'])
    try:
        for _ in range(180):
            time.sleep(.25)
            for path in set(logs.glob('run-*.json')) - before:
                data = json.loads(path.read_text())
                if data.get('batch') == 'shell':
                    print(json.dumps(data['results']))
                    raise SystemExit(0 if data['results'].get('ok') else 1)
        raise TimeoutError('no shell results')
    finally:
        app.terminate()
        app.wait(timeout=5)
