#!/usr/bin/env python3
import http.server
import socketserver
import os
import json
import socket

PORT = 8085
SERVER_DIR = os.path.dirname(os.path.abspath(__file__))

def get_lan_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(('8.8.8.8', 80))
        ip = s.getsockname()[0]
    except Exception:
        ip = '127.0.0.1'
    finally:
        s.close()
    return ip

def update_manifest():
    ip = get_lan_ip()
    manifest = {
        "versionCode": 5,
        "versionName": "1.4",
        "apkUrl": f"http://{ip}:{PORT}/NotifyLog.apk",
        "changeLog": "Fixed TopAppBar wrapping/layout mismatch, filtered noise download progress, enabled in-app Wi-Fi auto-updates."
    }
    with open(os.path.join(SERVER_DIR, "update.json"), "w", encoding="utf-8") as f:
        json.dump(manifest, f, indent=2)
    print(f"Update manifest ready: http://{ip}:{PORT}/update.json")

class QuietHandler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=SERVER_DIR, **kwargs)

if __name__ == "__main__":
    os.chdir(SERVER_DIR)
    update_manifest()
    print(f"Starting NotifyLog Wi-Fi Update Server on port {PORT}...")
    with socketserver.TCPServer(("", PORT), QuietHandler) as httpd:
        try:
            httpd.serve_forever()
        except KeyboardInterrupt:
            pass
