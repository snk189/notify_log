#!/usr/bin/env python3
import http.server
import socketserver
import os
import json
import socket
import threading
import time

HTTP_PORT = 8085
UDP_BROADCAST_PORT = 8086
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
    apk_path = os.path.join(SERVER_DIR, "NotifyLog.apk")
    apk_size = os.path.getsize(apk_path) if os.path.exists(apk_path) else 0
    manifest = {
        "serverName": "NotifyLog-UpdateServer",
        "serverIp": ip,
        "serverPort": HTTP_PORT,
        "versionCode": 6,
        "versionName": "1.5",
        "apkUrl": f"http://{ip}:{HTTP_PORT}/NotifyLog.apk",
        "apkSize": apk_size,
        "changeLog": "Distinct colors for Reactions, Replies & Messages; TopAppBar overlap fix; WhatsApp 1:1 notification deduplication; Remove Duplicates button with deleted count; improved MediaStore & Private/ folder media linking."
    }
    with open(os.path.join(SERVER_DIR, "update.json"), "w", encoding="utf-8") as f:
        json.dump(manifest, f, indent=2)
    print(f"[HTTP] Update manifest ready: http://{ip}:{HTTP_PORT}/update.json")
    return manifest

def run_udp_beacon():
    """Broadcasts a beacon every 1.5 seconds so phones on the same Wi-Fi find the server without typing IP."""
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    print(f"[BEACON] UDP Discovery Beacon active on port {UDP_BROADCAST_PORT}...")
    while True:
        try:
            ip = get_lan_ip()
            payload = json.dumps({
                "magic": "NOTIFYLOG_UPDATE_BEACON",
                "ip": ip,
                "port": HTTP_PORT,
                "versionCode": 6,
                "versionName": "1.5"
            }).encode('utf-8')
            # Broadcast to 255.255.255.255 and subnet broadcast
            sock.sendto(payload, ('<broadcast>', UDP_BROADCAST_PORT))
            parts = ip.split('.')
            if len(parts) == 4:
                subnet_broadcast = f"{parts[0]}.{parts[1]}.{parts[2]}.255"
                sock.sendto(payload, (subnet_broadcast, UDP_BROADCAST_PORT))
        except Exception as e:
            pass
        time.sleep(1.5)

class CustomHTTPHandler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=SERVER_DIR, **kwargs)

    def end_headers(self):
        # Enable CORS so any client or web preview can inspect it
        self.send_header('Access-Control-Allow-Origin', '*')
        self.send_header('Access-Control-Allow-Methods', 'GET, OPTIONS')
        self.send_header('Cache-Control', 'no-cache, no-store, must-revalidate')
        super().end_headers()

    def do_GET(self):
        # Special ping endpoint to test connection immediately
        if self.path == "/ping":
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.end_headers()
            self.wfile.write(b'{"status":"ok","server":"NotifyLog-UpdateServer"}')
            return
        super().do_GET()

if __name__ == "__main__":
    os.chdir(SERVER_DIR)
    update_manifest()
    
    beacon_thread = threading.Thread(target=run_udp_beacon, daemon=True)
    beacon_thread.start()

    print(f"[HTTP] Starting NotifyLog Wi-Fi Update Server on port {HTTP_PORT}...")
    with socketserver.TCPServer(("", HTTP_PORT), CustomHTTPHandler) as httpd:
        try:
            httpd.serve_forever()
        except KeyboardInterrupt:
            pass
