#!/usr/bin/env python3
"""Zayi Keyboard dictionary sync bridge.

Stores one encrypted blob per user. The blob is encrypted on
the device with a password-derived key (AES-GCM); this server
cannot read learned words. Sign-in checks the SSO password
with zayi-auth inside the network. Deploy blue/green behind
Caddy at keyboard.zayi.my.id. Env: AUTH_URL, SERVICE_SECRET,
DATA_DIR, PORT.
"""
import hashlib
import re
import json
import os
import secrets
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

AUTH_URL = os.environ.get("AUTH_URL", "http://zayi-auth:5072").rstrip("/")
SERVICE_SECRET = os.environ.get("SERVICE_SECRET", "")
DATA_DIR = os.environ.get("DATA_DIR", "/data/keyboard-sync")
PORT = int(os.environ.get("PORT", "8099"))
VERSION = "1.1.0"
UPDATE_DIR = os.environ.get(
    "UPDATE_DIR", os.path.join(DATA_DIR, "app-update"))
_lock = threading.Lock()


def _path(name):
    os.makedirs(DATA_DIR, exist_ok=True)
    return os.path.join(DATA_DIR, name)


def _load(name, default):
    try:
        with open(_path(name)) as fh:
            return json.load(fh)
    except Exception:
        return default


def _save(name, obj):
    tmp = _path(name + ".tmp")
    with open(tmp, "w") as fh:
        json.dump(obj, fh)
    os.chmod(tmp, 0o600)
    os.replace(tmp, _path(name))


def _token_hash(token):
    return hashlib.sha256(token.encode()).hexdigest()


def _user_file(user):
    digest = hashlib.sha256(user.encode()).hexdigest()
    return f"dict-{digest}.json"


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def send_json(self, obj, code=200):
        # Request log: method/path/status only, never body/secrets.
        print(f"{self.command} "
              f"{urllib.parse.urlparse(self.path).path} {code}",
              flush=True)
        body = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(body)

    def read_json(self):
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0 or length > 2_000_000:
            return {}
        try:
            return json.loads(self.rfile.read(length) or b"{}")
        except Exception:
            return {}

    def app_user(self):
        auth = self.headers.get("Authorization", "")
        if not auth.startswith("Bearer "):
            return None
        with _lock:
            rec = _load("tokens.json", {}).get(
                _token_hash(auth[7:].strip()))
        return rec.get("user") if rec else None

    def do_GET(self):
        self.route()

    def do_HEAD(self):
        self.route()

    def do_POST(self):
        self.route()

    def do_PUT(self):
        self.route()

    def do_DELETE(self):
        self.route()

    def route(self):
        path = urllib.parse.urlparse(self.path).path.rstrip("/") or "/"
        try:
            if path == "/health":
                return self.send_json({"ok": True, "version": VERSION})
            # Own-server update mirror (Reader parity): public
            # manifest + APK download with Range resume.
            if path == "/api/app-update" and self.command in (
                    "GET", "HEAD"):
                try:
                    with open(os.path.join(
                            UPDATE_DIR, "manifest.json")) as fh:
                        return self.send_json(json.load(fh))
                except Exception:
                    return self.send_json({"error": "no update"}, 404)
            if path == "/api/app-update/download" and \
                    self.command in ("GET", "HEAD"):
                return self.update_download()
            if path == "/api/app/login" and self.command == "POST":
                return self.login()
            if path == "/api/app/keyboard-dictionary":
                user = self.app_user()
                if not user:
                    return self.send_json({"error": "sign in again"}, 401)
                if self.command == "GET":
                    blob = _load(_user_file(user), None)
                    if not blob:
                        return self.send_json(
                            {"error": "no server copy"}, 404)
                    return self.send_json(blob)
                if self.command == "PUT":
                    data = self.read_json()
                    blob = {
                        "salt": str(data.get("salt", ""))[:200],
                        "iv": str(data.get("iv", ""))[:200],
                        "ciphertext": str(
                            data.get("ciphertext", ""))[:1_500_000],
                        "updated": int(data.get("updated") or
                                       time.time() * 1000),
                    }
                    if not blob["ciphertext"]:
                        return self.send_json({"error": "empty"}, 400)
                    with _lock:
                        _save(_user_file(user), blob)
                    return self.send_json({"ok": True})
                if self.command == "DELETE":
                    with _lock:
                        try:
                            os.remove(_path(_user_file(user)))
                        except FileNotFoundError:
                            pass
                    return self.send_json({"ok": True})
            return self.send_json({"error": "not found"}, 404)
        except Exception:
            return self.send_json({"error": "try again"}, 500)

    def update_download(self):
        try:
            with open(os.path.join(UPDATE_DIR,
                                   "manifest.json")) as fh:
                manifest = json.load(fh)
        except Exception:
            return self.send_json({"error": "no update"}, 404)
        name = os.path.basename(manifest.get("apk_file") or "")
        fpath = os.path.join(UPDATE_DIR, name)
        if not name or not os.path.isfile(fpath):
            return self.send_json({"error": "no update"}, 404)
        size = os.path.getsize(fpath)
        start, end, status = 0, size - 1, 200
        m = re.match(r"bytes=(\d*)-(\d*)",
                     self.headers.get("Range", "") or "")
        if m and (m.group(1) or m.group(2)):
            if m.group(1):
                start = int(m.group(1))
                end = int(m.group(2)) if m.group(2) else size - 1
            else:
                start = max(0, size - int(m.group(2)))
            end = min(end, size - 1)
            if start > end:
                self.send_response(416)
                self.send_header("Content-Range",
                                 "bytes */%d" % size)
                self.end_headers()
                return
            status = 206
        self.send_response(status)
        self.send_header("Content-Type",
                         "application/vnd.android.package-archive")
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(end - start + 1))
        if status == 206:
            self.send_header("Content-Range",
                             "bytes %d-%d/%d" % (start, end, size))
        self.end_headers()
        if self.command == "HEAD":
            return
        with open(fpath, "rb") as fh:
            fh.seek(start)
            remaining = end - start + 1
            while remaining > 0:
                chunk = fh.read(min(65536, remaining))
                if not chunk:
                    break
                self.wfile.write(chunk)
                remaining -= len(chunk)

    def login(self):
        data = self.read_json()
        user = str(data.get("username", "")).strip()
        password = str(data.get("password", ""))
        if not user or not password or not SERVICE_SECRET:
            return self.send_json({"error": "bad login"}, 401)
        req = urllib.request.Request(
            AUTH_URL + "/internal/verify-password",
            data=json.dumps({"username": user,
                             "password": password}).encode(),
            headers={"Content-Type": "application/json",
                     "X-Service-Secret": SERVICE_SECRET,
                     "X-Forwarded-For":
                         self.headers.get("CF-Connecting-IP", "")})
        try:
            with urllib.request.urlopen(req, timeout=20) as resp:
                ok = json.load(resp).get("ok")
        except urllib.error.HTTPError as e:
            return self.send_json({"error": "bad login"},
                                  429 if e.code == 429 else 401)
        except Exception:
            return self.send_json({"error": "try again"}, 502)
        if not ok:
            return self.send_json({"error": "bad login"}, 401)
        token = secrets.token_urlsafe(32)
        with _lock:
            tokens = _load("tokens.json", {})
            tokens[_token_hash(token)] = {
                "user": user, "created": int(time.time())}
            _save("tokens.json", tokens)
        return self.send_json({"token": token, "username": user})


if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
