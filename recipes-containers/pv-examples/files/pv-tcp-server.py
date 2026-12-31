#!/usr/bin/env python3
# Serves on loopback for the xconnect examples with TCP addresses:
#   127.0.0.1:8080             HTTP, answers with the identity pv-xconnect added
#   [::1]:8083                 the same HTTP server on IPv6
#   /run/tcp-server/api.sock   the same HTTP server on a unix socket
#   /run/tcp-server/proxy.sock HTTP proxy for CONNECT, to a port on 127.0.0.1
#   127.0.0.1:8081             sends every byte back
#   127.0.0.1:8082             reads to the end, then answers size and sha256
#   127.0.0.1:8084             never answers a new connection
from http.server import BaseHTTPRequestHandler, HTTPServer
from socketserver import BaseRequestHandler, ThreadingMixIn
from socketserver import ThreadingTCPServer, ThreadingUnixStreamServer
import hashlib
import json
import os
import socket
import threading
import time

SOCKET_PATH = '/run/tcp-server/api.sock'
PROXY_PATH = '/run/tcp-server/proxy.sock'
# New on every start, so a caller can tell that the server was restarted
INSTANCE = os.urandom(4).hex()


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def setup(self):
        super().setup()
        self.requests = 0

    def log_message(self, fmt, *args):
        pass

    def client(self):
        return ",".join(self.headers.get_all('X-PV-Client', []))

    def reply(self, body, headers=()):
        self.send_response(200)
        for name, value in headers:
            self.send_header(name, value)
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        self.requests += 1
        if self.path.startswith('/blob/'):
            data = os.urandom(int(self.path[6:]) * 1024 * 1024)
            self.reply(data, [('X-Sha256', hashlib.sha256(data).hexdigest())])
        elif self.path == '/events':
            self.events()
        elif self.path == '/no-length':
            self.no_length()
        elif self.path == '/upgrade':
            self.upgrade()
        else:
            family = self.server.address_family
            self.reply(json.dumps({
                "via": {socket.AF_UNIX: "unix", socket.AF_INET6: "tcp6"}
                .get(family, "tcp"),
                "role": self.headers.get('X-PV-Role', ''),
                "client": self.client(),
                "request": self.requests,
                "instance": INSTANCE,
            }).encode(), [('Content-Type', 'application/json')])

    def do_POST(self):
        # a slow reader, so the body piles up on the way
        time.sleep(3)
        data = self.rfile.read(int(self.headers['Content-Length']))
        self.reply(("%d %s" % (len(data),
                               hashlib.sha256(data).hexdigest())).encode())

    # a line every 100 ms, each in its own chunk
    def events(self):
        self.send_response(200)
        self.send_header('Content-Type', 'text/event-stream')
        self.send_header('Transfer-Encoding', 'chunked')
        self.end_headers()
        for i in range(100):
            line = b"data: %d\n\n" % i
            self.wfile.write(b"%x\r\n%s\r\n" % (len(line), line))
            time.sleep(0.1)
        self.wfile.write(b"0\r\n\r\n")

    # an answer that only the end of the connection marks as complete
    def no_length(self):
        self.send_response(200)
        self.send_header('Connection', 'close')
        self.end_headers()
        self.wfile.write(b"the whole answer\n")

    # switches protocols, then answers line by line
    def upgrade(self):
        self.send_response(101)
        self.send_header('Upgrade', 'websocket')
        self.send_header('Connection', 'Upgrade')
        self.send_header('X-Seen-Client', self.client())
        self.end_headers()
        while True:
            line = self.rfile.readline()
            if not line:
                break
            self.wfile.write(b"echo " + line)
        self.close_connection = True


class TcpHTTPServer(ThreadingMixIn, HTTPServer):
    daemon_threads = True


class Tcp6HTTPServer(TcpHTTPServer):
    address_family = socket.AF_INET6


class UnixHTTPServer(TcpHTTPServer):
    address_family = socket.AF_UNIX

    def server_bind(self):
        self.socket.bind(self.server_address)


def relay(source, sink):
    while True:
        data = source.recv(65536)
        if not data:
            break
        sink.sendall(data)
    sink.shutdown(socket.SHUT_WR)


class Proxy(BaseRequestHandler):
    def handle(self):
        head = b''
        while b'\r\n\r\n' not in head:
            data = self.request.recv(65536)
            if not data:
                return
            head += data
        head, early = head.split(b'\r\n\r\n', 1)
        lines = head.decode().split('\r\n')
        method, target = lines[0].split()[:2]
        if method != 'CONNECT':
            self.request.sendall(b'HTTP/1.1 405 Method Not Allowed\r\n\r\n')
            return
        seen = ",".join(line.split(':', 1)[1].strip() for line in lines[1:]
                        if line.lower().startswith('x-pv-client:'))
        # whatever the host, the port is one of this container
        port = int(target.rsplit(':', 1)[1])
        with socket.create_connection(('127.0.0.1', port)) as upstream:
            self.request.sendall(
                b'HTTP/1.1 200 Connection established\r\n'
                b'X-Seen-Client: %s\r\n\r\n' % seen.encode())
            upstream.sendall(early)
            back = threading.Thread(target=relay,
                                    args=(upstream, self.request), daemon=True)
            back.start()
            relay(self.request, upstream)
            back.join()


class Echo(BaseRequestHandler):
    def handle(self):
        while True:
            data = self.request.recv(65536)
            if not data:
                break
            self.request.sendall(data)


class Digest(BaseRequestHandler):
    def handle(self):
        size = 0
        digest = hashlib.sha256()
        while True:
            data = self.request.recv(65536)
            if not data:
                break
            size += len(data)
            digest.update(data)
        self.request.sendall(("%d %s\n" % (size, digest.hexdigest())).encode())


class TcpServer(ThreadingTCPServer):
    # many connections may arrive at once
    request_queue_size = 512
    daemon_threads = True
    allow_reuse_address = True


class UnixServer(ThreadingUnixStreamServer):
    daemon_threads = True


if __name__ == '__main__':
    os.makedirs(os.path.dirname(SOCKET_PATH), exist_ok=True)
    for path in (SOCKET_PATH, PROXY_PATH):
        if os.path.exists(path):
            os.remove(path)
    servers = [
        TcpHTTPServer(('127.0.0.1', 8080), Handler),
        UnixHTTPServer(SOCKET_PATH, Handler),
        UnixServer(PROXY_PATH, Proxy),
        TcpServer(('127.0.0.1', 8081), Echo),
        TcpServer(('127.0.0.1', 8082), Digest),
    ]
    try:
        servers.append(Tcp6HTTPServer(('::1', 8083), Handler))
    except OSError as error:
        print("No IPv6 loopback: %s" % error, flush=True)
    # one connection fills the queue of this port, further ones get no answer
    stuck = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    stuck.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    stuck.bind(('127.0.0.1', 8084))
    stuck.listen(0)
    held = socket.create_connection(('127.0.0.1', 8084))
    for server in servers[1:]:
        threading.Thread(target=server.serve_forever, daemon=True).start()
    print("Serving on loopback and in /run/tcp-server", flush=True)
    servers[0].serve_forever()
