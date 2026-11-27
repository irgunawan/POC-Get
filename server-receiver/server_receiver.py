#!/usr/bin/env python3
"""
POC-Get Standalone Python Server Receiver
Pembuat: irgun.web.id

Jalankan di VPS / Server Linux tanpa perlu Apache/Nginx/PHP:
    python3 server_receiver.py --port 8080 --dir ./reports
"""
import argparse
import cgi
import json
import os
from datetime import datetime
from http.server import BaseHTTPRequestHandler, HTTPServer

SAVE_DIR = "./reports"

class POCGetHandler(BaseHTTPRequestHandler):
    def _set_headers(self, code=200):
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "POST, GET, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, X-POC-Creator, X-POC-Device-ID, X-POC-Device-Model")
        self.end_headers()

    def do_OPTIONS(self):
        self._set_headers(200)

    def do_GET(self):
        self._set_headers(200)
        files = sorted(os.listdir(SAVE_DIR)) if os.path.exists(SAVE_DIR) else []
        self.wfile.write(json.dumps({
            "status": "ready",
            "app": "POC-Get Python Receiver",
            "creator": "irgun.web.id",
            "stored_reports_count": len(files),
            "stored_reports": files[-20:]
        }, indent=2).encode("utf-8"))

    def do_POST(self):
        os.makedirs(SAVE_DIR, exist_ok=True)
        ctype, pdict = cgi.parse_header(self.headers.get("Content-Type", ""))
        saved = []

        if ctype == "multipart/form-data":
            form = cgi.FieldStorage(
                fp=self.rfile,
                headers=self.headers,
                environ={"REQUEST_METHOD": "POST", "CONTENT_TYPE": self.headers["Content-Type"]}
            )
            for field_name in ["file", "report_txt"]:
                if field_name in form:
                    item = form[field_name]
                    if item.filename:
                        safe_name = os.path.basename(item.filename)
                        dest = os.path.join(SAVE_DIR, safe_name)
                        with open(dest, "wb") as f:
                            f.write(item.file.read())
                        saved.append(safe_name)
        else:
            length = int(self.headers.get("Content-Length", 0))
            body = self.rfile.read(length)
            fname = f"POC-Get_Direct_{datetime.now().strftime('%Y%m%d_%H%M%S')}.json"
            with open(os.path.join(SAVE_DIR, fname), "wb") as f:
                f.write(body)
            saved.append(fname)

        self._set_headers(200)
        self.wfile.write(json.dumps({
            "status": "success",
            "creator": "irgun.web.id",
            "saved_files": saved,
            "received_at": datetime.now().isoformat()
        }, indent=2).encode("utf-8"))

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="POC-Get Server Receiver by irgun.web.id")
    parser.add_argument("--port", type=int, default=8080, help="Port HTTP (default: 8080)")
    parser.add_argument("--dir", type=str, default="./reports", help="Direktori penyimpanan laporan")
    args = parser.parse_args()
    SAVE_DIR = args.dir
    os.makedirs(SAVE_DIR, exist_ok=True)
    print(f"[POC-Get Receiver - irgun.web.id] Listening on http://0.0.0.0:{args.port} -> Saving to {os.path.abspath(SAVE_DIR)}")
    HTTPServer(("0.0.0.0", args.port), POCGetHandler).serve_forever()
