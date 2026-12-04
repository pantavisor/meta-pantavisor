#!/usr/bin/env python3
from http.server import BaseHTTPRequestHandler, HTTPServer
from socketserver import ThreadingMixIn
import json
import socket
import os

# X-PV-Client of every request any connection has carried.
SEEN = []

class SimpleHandler(BaseHTTPRequestHandler):
    # Keep-alive: one connection carries many requests.
    protocol_version = "HTTP/1.1"

    def setup(self):
        super().setup()
        # One handler per connection, so this counts requests on it.
        self.requests = 0

    def address_string(self):
        # Unix sockets don't have a traditional address
        return "unix-client"

    def reply(self, code, body):
        self.send_response(code)
        self.send_header('Content-type', 'application/json')
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def read_chunked(self):
        # http.server does not decode chunked bodies.
        size = 0
        while True:
            line = self.rfile.readline(65537)
            n = int(line.split(b';')[0].strip(), 16)
            if n == 0:
                break
            size += len(self.rfile.read(n))
            self.rfile.readline()
        while self.rfile.readline(65537).strip():
            pass
        return size

    def read_body(self):
        if 'chunked' in self.headers.get('Transfer-Encoding', '').lower():
            return self.read_chunked()
        return len(self.rfile.read(int(self.headers.get('Content-Length', 0))))

    def info(self, body_bytes=None):
        self.requests += 1
        SEEN.append(self.headers.get('X-PV-Client'))
        if self.path == '/forged':
            # How many requests carried the X-PV-Client "forged".
            self.reply(200, json.dumps(
                {"forged_requests": SEEN.count('forged')}).encode())
            return
        if self.path != '/info':
            self.reply(404, b'{"error": "not found"}')
            return
        # pv-xconnect names the consumer; a request without it did not
        # come through the mesh.
        client = self.headers.get('X-PV-Client')
        if not client:
            self.reply(403, b'{"error": "X-PV-Client is missing"}')
            return
        data = {
            "service": "network-manager-mock",
            "status": "online",
            "role": self.headers.get('X-PV-Role', ''),
            "client": client,
            "request": self.requests
        }
        if body_bytes is not None:
            data["body_bytes"] = body_bytes
        self.reply(200, json.dumps(data).encode())

    def do_GET(self):
        self.info()

    def do_POST(self):
        self.info(self.read_body())

# A kept-alive connection must not block other consumers.
class UnixHTTPServer(ThreadingMixIn, HTTPServer):
    daemon_threads = True

    def server_bind(self):
        self.socket.bind(self.server_address)
        self.server_address = self.socket.getsockname()

def run(socket_path='/run/nm/api.sock'):
    if os.path.exists(socket_path):
        os.remove(socket_path)
    os.makedirs(os.path.dirname(socket_path), exist_ok=True)
    
    server_address = socket_path
    httpd = UnixHTTPServer(server_address, SimpleHandler, bind_and_activate=False)
    httpd.socket = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
    httpd.server_bind()
    httpd.server_activate()
    
    print(f"Starting mock REST server on {socket_path}...")
    httpd.serve_forever()

if __name__ == '__main__':
    import sys
    path = sys.argv[1] if len(sys.argv) > 1 else '/run/nm/api.sock'
    run(path)
