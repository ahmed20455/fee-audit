#!/usr/bin/env python3
"""Tiny local webhook receiver for testing alerts without Discord or Slack. Listens on 127.0.0.1 only."""
import json
from http.server import BaseHTTPRequestHandler, HTTPServer

MAX_BODY_BYTES = 1_000_000


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def do_POST(self):
        length = int(self.headers.get("Content-Length", 0))
        if length > MAX_BODY_BYTES:
            self.send_response(413)
            self.end_headers()
            return
        raw = self.rfile.read(length)
        try:
            payload = json.loads(raw)
        except json.JSONDecodeError:
            payload = {"raw": raw.decode("utf-8", "replace")}
        print("\n--- webhook received ---")
        print(payload.get("content") or payload.get("text") or payload)
        self.send_response(204)
        self.end_headers()

    def log_message(self, *_):
        pass  # silence the default access log


if __name__ == "__main__":
    print("Listening on http://127.0.0.1:9099/hook  (Ctrl+C to stop)")
    HTTPServer(("127.0.0.1", 9099), Handler).serve_forever()