"""A stand-in for CNCjs to try "Send to plotter" without the real plotter.
Usage: python dev/bench/fake_cncjs.py PORT SECRET [M28 M29]  (the emulator reaches it at http://10.0.2.2:PORT).
It answers GET /api/controllers with an idle plotter and prints what POST /api/gcode receives.
Without M28 and M29 it reports no GRBL $28/$29, so the app must refuse to send."""
import base64, hashlib, hmac, http.server, json, sys

PORT, SECRET = int(sys.argv[1]), sys.argv[2]
STATUS = {'port': '/dev/ttyFAKE', 'workflow': {'state': 'idle'},
          'controller': {'state': {'status': {'activeState': 'Idle'}},
                         'settings': {'settings': {'$28': sys.argv[3], '$29': sys.argv[4]} if len(sys.argv) > 4 else {}}},
          'sender': {}}


class H(http.server.BaseHTTPRequestHandler):
    def _ok(self):
        try:
            head, body, sig = self.headers.get('Authorization', '')[7:].split('.')
        except ValueError:
            sig, head, body = '', '', ''
        want = base64.urlsafe_b64encode(hmac.new(SECRET.encode(), f'{head}.{body}'.encode(),
                                                 hashlib.sha256).digest()).rstrip(b'=').decode()
        if sig != want:
            self.send_response(401); self.end_headers(); print('refused token', flush=True); return False
        return True

    def do_GET(self):
        if self._ok():
            self.send_response(200); self.end_headers(); self.wfile.write(json.dumps([STATUS]).encode())
            print('status asked', flush=True)

    def do_POST(self):
        if self._ok():
            d = json.loads(self.rfile.read(int(self.headers['Content-Length'])))
            lines = d['gcode'].splitlines()
            print(f"GCODE port={d['port']} name={d['name']} lines={len(lines)} first={lines[0]} last={lines[-1]}", flush=True)
            self.send_response(200); self.end_headers(); self.wfile.write(b'{}')


http.server.ThreadingHTTPServer(('0.0.0.0', PORT), H).serve_forever()
