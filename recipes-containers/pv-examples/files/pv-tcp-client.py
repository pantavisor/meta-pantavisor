#!/usr/bin/env python3
# Consumer side of the xconnect examples with TCP addresses. TARGET is a port
# on 127.0.0.1 or the path of a unix socket.
#
#   pv-tcp-client                  hold port 4009 until /run/release-port
#                                  exists, then only wait
#   pv-tcp-client echo PORT MIB    send MIB of random data and compare what
#                                  comes back, reading it late
#   pv-tcp-client halfclose TARGET MIB
#                                  the same, but stop sending before reading
#   pv-tcp-client digest TARGET MIB
#                                  send, stop sending, read the answer
#   pv-tcp-client no-length PORT   read an answer that ends with the connection
#   pv-tcp-client proxy PORT MIB   CONNECT through a proxy and echo through it
#   pv-tcp-client download PORT MIB
#   pv-tcp-client upload PORT MIB  a large HTTP body in either direction
#   pv-tcp-client upgrade PORT     switch protocols and exchange lines
#   pv-tcp-client events PORT      read a stream and time its lines
#   pv-tcp-client connect PORT     say how a connection ends
#   pv-tcp-client crowd PORT N     open N connections and count the served ones
#   pv-tcp-client stuck PORT       time a connection whose provider never answers
import hashlib
import os
import socket
import sys
import threading
import time


def dial(target, timeout=60):
    if target.startswith('/'):
        conn = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
        conn.settimeout(timeout)
        conn.connect(target)
        return conn
    return socket.create_connection(('127.0.0.1', int(target)), timeout)


def read_exact(conn, size, data=b''):
    received = bytearray(data)
    while len(received) < size:
        chunk = conn.recv(65536)
        if not chunk:
            break
        received += chunk
    return bytes(received)


def read_to_end(conn, data=b''):
    return read_exact(conn, float('inf'), data)


def read_head(conn):
    head = b''
    while b'\r\n\r\n' not in head:
        chunk = conn.recv(65536)
        if not chunk:
            break
        head += chunk
    head, _, rest = head.partition(b'\r\n\r\n')
    return head.decode().split('\r\n'), rest


def header(lines, name):
    for line in lines[1:]:
        key, _, value = line.partition(':')
        if key.lower() == name.lower():
            return value.strip()
    return ''


def same(sent, received):
    return "yes" if hashlib.sha256(sent).digest() == \
        hashlib.sha256(received).digest() else "no"


def send_in_background(conn, data, then_stop=False):
    def send():
        conn.sendall(data)
        if then_stop:
            conn.shutdown(socket.SHUT_WR)
    threading.Thread(target=send, daemon=True).start()


def echo(target, mib, then_stop):
    data = os.urandom(mib * 1024 * 1024)
    conn = dial(target)
    send_in_background(conn, data, then_stop)
    # a slow reader, so the data piles up on the way
    time.sleep(3)
    start = time.monotonic()
    received = read_to_end(conn) if then_stop else read_exact(conn, len(data))
    conn.close()
    print("%d MiB sent, %d bytes back, same sha256: %s" %
          (mib, len(received), same(data, received)))
    if then_stop:
        print("end seen within 20 s: %s" %
              ("yes" if time.monotonic() - start < 20 else "no"))


def digest(target, mib):
    data = os.urandom(mib * 1024 * 1024)
    conn = dial(target)
    start = time.monotonic()
    send_in_background(conn, data, True)
    answer = read_to_end(conn).decode().split()
    expected = [str(len(data)), hashlib.sha256(data).hexdigest()]
    print("answer after the end of %d MiB is right: %s" %
          (mib, "yes" if answer == expected else "no"))
    print("end seen within 20 s: %s" %
          ("yes" if time.monotonic() - start < 20 else "no"))


def no_length(target):
    conn = dial(target)
    start = time.monotonic()
    conn.sendall(b'GET /no-length HTTP/1.1\r\nHost: localhost\r\n\r\n')
    lines, rest = read_head(conn)
    body = read_to_end(conn, rest)
    took = time.monotonic() - start
    print("took %.3f s" % took, file=sys.stderr)
    print("body: %s" % body.decode().strip())
    print("end seen within 5 s: %s" % ("yes" if took < 5 else "no"))


def proxy(port, mib):
    data = os.urandom(mib * 1024 * 1024)
    conn = dial(port)
    conn.sendall(b'CONNECT echo.example:8081 HTTP/1.1\r\n'
                 b'Host: echo.example:8081\r\nX-PV-Client: forged\r\n\r\n')
    lines, rest = read_head(conn)
    print(lines[0])
    print("caller the proxy saw: %s" % header(lines, 'X-Seen-Client'))
    send_in_background(conn, data)
    received = read_exact(conn, len(data), rest)
    conn.close()
    print("%d MiB through the tunnel and back, same sha256: %s" %
          (mib, same(data, received)))


def download(port, mib):
    conn = dial(port)
    conn.sendall(b'GET /blob/%d HTTP/1.1\r\nHost: localhost\r\n\r\n' % mib)
    lines, rest = read_head(conn)
    time.sleep(3)
    body = read_exact(conn, int(header(lines, 'Content-Length')), rest)
    conn.close()
    print("downloaded %d bytes, same sha256: %s" % (
        len(body), "yes" if hashlib.sha256(body).hexdigest() ==
        header(lines, 'X-Sha256') else "no"))


def upload(port, mib):
    data = os.urandom(mib * 1024 * 1024)
    conn = dial(port)
    conn.sendall(b'POST /upload HTTP/1.1\r\nHost: localhost\r\n'
                 b'Content-Length: %d\r\n\r\n' % len(data))
    send_in_background(conn, data)
    lines, rest = read_head(conn)
    answer = read_exact(conn, int(header(lines, 'Content-Length')), rest)
    conn.close()
    size, digest = answer.decode().split()
    print("uploaded %s bytes, same sha256: %s" % (
        size, "yes" if digest == hashlib.sha256(data).hexdigest() else "no"))


def upgrade(port):
    conn = dial(port, 20)
    conn.sendall(b'GET /upgrade HTTP/1.1\r\nHost: localhost\r\n'
                 b'Connection: Upgrade\r\nUpgrade: websocket\r\n\r\n')
    lines, rest = read_head(conn)
    print(lines[0])
    print("caller: %s" % (header(lines, 'X-Seen-Client') or "none"))
    reader = conn.makefile('rb')
    for word in (b'one', b'two', b'three'):
        conn.sendall(word + b'\n')
        print(reader.readline().decode().strip())


def events(port):
    conn = dial(port, 20)
    start = time.monotonic()
    conn.sendall(b'GET /events HTTP/1.1\r\nHost: localhost\r\n\r\n')
    reader = conn.makefile('rb')
    times = []
    while True:
        line = reader.readline()
        if not line or line == b'0\r\n':
            break
        if line.startswith(b'data: '):
            times.append(time.monotonic() - start)
    print("%d lines" % len(times))
    if len(times) < 2:
        return
    gap = max(b - a for a, b in zip(times, times[1:]))
    print("first %.2f s, last %.2f s, longest gap %.2f s" %
          (times[0], times[-1], gap), file=sys.stderr)
    print("lines arrived as they were sent: %s" % (
        "yes" if times[0] < 3 and times[-1] - times[0] > 8 and gap < 2
        else "no"))


def connect(port):
    try:
        conn = dial(port, 10)
        conn.sendall(b'hello')
        print("closed" if not conn.recv(5) else "answered")
    except ConnectionRefusedError:
        print("refused")
    except (ConnectionResetError, BrokenPipeError):
        print("reset")
    except socket.timeout:
        print("no answer")


def crowd(port, count):
    conns = []
    for _ in range(count):
        conn = dial(port)
        conn.sendall(b'x')
        conn.setblocking(False)
        conns.append(conn)
    time.sleep(3)
    served = 0
    for conn in conns:
        try:
            served += conn.recv(1) == b'x'
        except BlockingIOError:
            pass
    print("%d of %d connections served" % (served, count))
    for conn in conns:
        conn.close()
    time.sleep(2)
    connect(port)


def stuck(port):
    conn = dial(port, 30)
    start = time.monotonic()
    try:
        conn.sendall(b'hello')
        end = "closed" if not conn.recv(5) else "answered"
    except (ConnectionResetError, BrokenPipeError):
        end = "reset"
    except socket.timeout:
        end = "no answer"
    took = time.monotonic() - start
    print("took %.1f s" % took, file=sys.stderr)
    print("%s after about 10 s: %s" % (end, "yes" if 8 < took < 20 else "no"))


def hold():
    held = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    held.bind(('127.0.0.1', 4009))
    held.listen(1)
    while not os.path.exists('/run/release-port'):
        time.sleep(1)
    held.close()
    while True:
        time.sleep(3600)


if __name__ == '__main__':
    command = sys.argv[1] if len(sys.argv) > 1 else 'hold'
    args = sys.argv[2:]
    if command == 'echo':
        echo(args[0], int(args[1]), False)
    elif command == 'halfclose':
        echo(args[0], int(args[1]), True)
    elif command == 'digest':
        digest(args[0], int(args[1]))
    elif command == 'no-length':
        no_length(args[0])
    elif command == 'proxy':
        proxy(args[0], int(args[1]))
    elif command == 'download':
        download(args[0], int(args[1]))
    elif command == 'upload':
        upload(args[0], int(args[1]))
    elif command == 'upgrade':
        upgrade(args[0])
    elif command == 'events':
        events(args[0])
    elif command == 'connect':
        connect(args[0])
    elif command == 'crowd':
        crowd(args[0], int(args[1]))
    elif command == 'stuck':
        stuck(args[0])
    else:
        hold()
