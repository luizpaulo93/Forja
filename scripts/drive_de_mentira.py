#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Um Google Drive de mentira para o teste dos saves: só a área do app, só o que o Forja pede. Guarda tudo na memória. Uso: drive_de_mentira.py porta"""
import json, re, sys, threading, urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
DRIVE, TRAVA, CONTA = {}, threading.Lock(), [0]


class Atende(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(s, *a): pass
    def manda(s, c, b=b"", **h):
        s.send_response(c); s.send_header("Content-Length", str(len(b)))
        for k, v in h.items(): s.send_header(k, v)
        s.end_headers(); s.wfile.write(b)
    def tudo(s):
        u = urllib.parse.urlparse(s.path); q = dict(urllib.parse.parse_qsl(u.query)); corpo = s.rfile.read(int(s.headers.get("Content-Length") or 0))
        if s.headers.get("Authorization") != "Bearer teste": return s.manda(401, b"{}")
        nome = u.path.rsplit("/", 1)[1]
        with TRAVA:
            if s.command == "GET" and u.path == "/drive/v3/files":
                assert q["spaces"] == "appDataFolder"; de = int(q.get("pageToken", 0)); l = list(DRIVE.items()); r = {"files": [{"id": k, "name": n, "size": str(len(b))} for k, (n, b) in l[de:de + 5]]}
                if de + 5 < len(l): r["nextPageToken"] = str(de + 5)
                return s.manda(200, json.dumps(r).encode())
            if s.command == "GET": return s.manda(200, DRIVE[nome][1]) if nome in DRIVE else s.manda(404)
            if s.command == "DELETE": return s.manda(204 if DRIVE.pop(nome, None) else 404)
            if s.command == "PUT": DRIVE[nome] = (DRIVE[nome][0], corpo); return s.manda(200, b"{}")
            m = re.search(rb'\{"name":"([^"]+)","parents":\["appDataFolder"\]\}', corpo); CONTA[0] += 1; k = f"id_{CONTA[0]}"
            b = corpo[corpo.index(b"octet-stream\r\n\r\n") + 16:corpo.rindex(b"\r\n--forja")] if q.get("uploadType") == "multipart" else b""
            DRIVE[k] = (m[1].decode(), b); onde = {"Location": f"http://{s.headers['Host']}/upload/sessao/{k}"} if q.get("uploadType") == "resumable" else {}
            print("chegou", DRIVE[k][0], len(b), flush=True); s.manda(200, json.dumps({"id": k}).encode(), **onde)
    do_GET = do_POST = do_PUT = do_DELETE = tudo


if __name__ == "__main__": ThreadingHTTPServer(("127.0.0.1", int(sys.argv[1])), Atende).serve_forever()
