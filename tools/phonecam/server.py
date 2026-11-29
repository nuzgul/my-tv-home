"""Private phone-camera watcher.

Two listeners, both bound to loopback only:
  PUBLIC  (default 8766): phone-facing. Page, pairing, epoch poll, frame upload.
                          Put an HTTPS tunnel in front of THIS port only.
  LOCAL   (default 8765): agent-facing. latest.jpg, status, mark, wait.
                          Never tunnel this port.

Auth: single-use random pairing secret (expires) -> scoped session token (cookie
+ required custom header). Uploads without a valid session are rejected.
Freshness: server-side epoch counter. `wait` bumps the epoch; the phone learns it
via poll/upload responses and stamps each frame with the epoch it had seen when
capture started, so an old capture that uploads late can never satisfy a wait.
"""
import json, os, secrets, sys, threading, time, hmac
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.abspath(os.path.join(HERE, "..", "..", "private", "camera"))
os.makedirs(DATA, exist_ok=True)
PUBLIC_PORT = int(os.environ.get("CAM_PUBLIC_PORT", 8766))
LOCAL_PORT = int(os.environ.get("CAM_LOCAL_PORT", 8765))
PAIR_TTL = 1800
SESSION_TTL = 3 * 3600
MAX_FRAME = 4 * 1024 * 1024

S = {
    "lock": threading.Condition(),
    "pair_secret": None, "pair_expiry": 0,
    "sessions": {},            # token -> expiry
    "epoch": 0,
    "seq": 0, "frame_no": 0, "frame_epoch": -1,
    "recv_mono": None, "recv_wall": None, "meta": {},
    "frame": None,
    "stopped_by_phone": False, "last_poll": 0,
    "shutdown": False,
}
PAGE = open(os.path.join(HERE, "page.html"), "rb").read()


def new_pair():
    with S["lock"]:
        S["pair_secret"] = secrets.token_urlsafe(24)
        S["pair_expiry"] = time.time() + PAIR_TTL
        return S["pair_secret"]


def session_ok(h):
    if h.headers.get("X-TVCam") != "1":
        return False
    ck = h.headers.get("Cookie", "")
    tok = ""
    for part in ck.split(";"):
        k, _, v = part.strip().partition("=")
        if k == "tvcam_sid":
            tok = v
    with S["lock"]:
        exp = S["sessions"].get(tok)
        if exp and exp > time.time():
            return True
    return False


def origin_ok(h):
    o = h.headers.get("Origin")
    if not o:
        return True
    return urlparse(o).netloc == h.headers.get("Host")


class Base(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):  # no request logging (secrets / paths)
        pass

    def send(self, code, body=b"", ctype="application/json", extra=()):
        if isinstance(body, (dict, list)):
            body = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("X-Content-Type-Options", "nosniff")
        for k, v in extra:
            self.send_header(k, v)
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(body)


class Public(Base):
    def do_GET(self):
        p = urlparse(self.path).path
        if p == "/":
            self.send(200, open(os.path.join(HERE, "page.html"), "rb").read(), "text/html; charset=utf-8",
                      [("Content-Security-Policy", "default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data:; connect-src 'self'")])
        elif p == "/api/epoch":
            if not session_ok(self):
                return self.send(401, {"error": "no session"})
            with S["lock"]:
                S["last_poll"] = time.time()
                e = S["epoch"]
            self.send(200, {"epoch": e})
        else:
            self.send(404, {"error": "not found"})

    def do_POST(self):
        p = urlparse(self.path).path
        n = int(self.headers.get("Content-Length") or 0)
        if n > MAX_FRAME:
            return self.send(413, {"error": "too large"})
        if not origin_ok(self):
            return self.send(403, {"error": "origin"})
        body = self.rfile.read(n) if n else b""
        if p == "/api/pair":
            try:
                given = json.loads(body).get("secret", "")
            except Exception:
                return self.send(400, {"error": "bad"})
            with S["lock"]:
                ok = (S["pair_secret"] and time.time() < S["pair_expiry"]
                      and hmac.compare_digest(given, S["pair_secret"]))
                if not ok:
                    return self.send(403, {"error": "invalid or expired pairing"})
                S["pair_secret"] = None  # single use
                tok = secrets.token_urlsafe(32)
                S["sessions"][tok] = time.time() + SESSION_TTL
            ck = f"tvcam_sid={tok}; Max-Age={SESSION_TTL}; Path=/; HttpOnly; Secure; SameSite=Strict"
            return self.send(200, {"ok": True}, extra=[("Set-Cookie", ck)])
        if not session_ok(self):
            return self.send(401, {"error": "no session"})
        if p == "/api/frame":
            h = self.headers
            try:
                no = int(h.get("X-Frame-No", "0")); ep = int(h.get("X-Epoch", "-1"))
            except ValueError:
                return self.send(400, {"error": "bad headers"})
            if body[:2] != b"\xff\xd8":
                return self.send(400, {"error": "not jpeg"})
            with S["lock"]:
                if no <= S["frame_no"]:
                    return self.send(409, {"error": "non-monotonic", "epoch": S["epoch"]})
                S["frame"] = body
                S["frame_no"] = no; S["frame_epoch"] = ep
                S["seq"] += 1
                S["recv_mono"] = time.monotonic(); S["recv_wall"] = time.time()
                S["meta"] = {"w": h.get("X-W"), "h": h.get("X-H"), "bytes": len(body),
                             "phone_ts_ms": h.get("X-Captured-Ms"), "vis": h.get("X-Vis")}
                S["stopped_by_phone"] = False
                tmp = os.path.join(DATA, "latest.tmp"); 
                with open(tmp, "wb") as f: f.write(body)
                os.replace(tmp, os.path.join(DATA, "latest.jpg"))
                e = S["epoch"]
                S["lock"].notify_all()
            return self.send(200, {"ok": True, "epoch": e})
        if p == "/api/stopped":
            with S["lock"]:
                S["stopped_by_phone"] = True
            return self.send(200, {"ok": True})
        self.send(404, {"error": "not found"})


class Local(Base):
    def do_GET(self):
        u = urlparse(self.path); q = parse_qs(u.query)
        if u.path == "/latest.jpg":
            with S["lock"]:
                f = S["frame"]
            return self.send(200, f, "image/jpeg") if f else self.send(404, {"error": "no frame"})
        if u.path == "/status":
            return self.send(200, status())
        if u.path == "/wait":
            settle = float(q.get("settle", ["3"])[0]); timeout = float(q.get("timeout", ["30"])[0])
            time.sleep(settle)
            with S["lock"]:
                S["epoch"] += 1; target = S["epoch"]
                end = time.monotonic() + timeout
                while not (S["frame_epoch"] >= target and S["frame"]):
                    left = end - time.monotonic()
                    if left <= 0:
                        st = status(); st["fresh"] = False
                        return self.send(504, st)
                    S["lock"].wait(left)
            st = status(); st["fresh"] = True; st["target_epoch"] = target
            return self.send(200, st)
        if u.path == "/pair":
            return self.send(200, {"secret": new_pair()})
        if u.path == "/shutdown":
            S["shutdown"] = True
            return self.send(200, {"ok": True})
        self.send(404, {"error": "not found"})


def status():
    with S["lock"]:
        age = None if S["recv_mono"] is None else round(time.monotonic() - S["recv_mono"], 1)
        return {"seq": S["seq"], "frame_no": S["frame_no"], "frame_epoch": S["frame_epoch"],
                "epoch": S["epoch"], "age_s": age, "meta": S["meta"],
                "phone_stopped": S["stopped_by_phone"],
                "phone_polling_age_s": round(time.time() - S["last_poll"], 1) if S["last_poll"] else None,
                "paired_sessions": sum(1 for e in S["sessions"].values() if e > time.time())}


def main():
    pub = ThreadingHTTPServer(("127.0.0.1", PUBLIC_PORT), Public)
    loc = ThreadingHTTPServer(("127.0.0.1", LOCAL_PORT), Local)
    for s in (pub, loc):
        threading.Thread(target=s.serve_forever, daemon=True).start()
    print(f"phonecam up: public(tunnel me) 127.0.0.1:{PUBLIC_PORT}  local(agent) 127.0.0.1:{LOCAL_PORT}", flush=True)
    while not S["shutdown"]:
        time.sleep(0.5)
    # revoke everything and delete captures
    S["sessions"].clear(); S["pair_secret"] = None
    for fn in os.listdir(DATA):
        try: os.remove(os.path.join(DATA, fn))
        except OSError: pass
    pub.shutdown(); loc.shutdown()
    print("phonecam stopped, sessions revoked, captures deleted", flush=True)


if __name__ == "__main__":
    main()
