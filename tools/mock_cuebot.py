#!/usr/bin/env python3
"""Stand-in for Cuebot's custom WebSocket server, for testing ChatLink without Cuebot.

Prints every message the mod sends and sends whatever you type (one command per line).
Standard library only.

  python3 tools/mock_cuebot.py                      # listen on ws://127.0.0.1:9000/
  python3 tools/mock_cuebot.py --port 9001
  python3 tools/mock_cuebot.py --script cmds.txt    # send each line after the mod connects
  python3 tools/mock_cuebot.py --log out.jsonl      # also append every inbound message to a file

Script lines: a command to send, "sleep <seconds>", "wait <spec>" (wait for an inbound message),
"expect <spec>" (fail unless such a message arrived since the last expect), "quit", or "# comment".
A spec is type[:field=value,field=value...], e.g. "wait result:redemptionId=s1,status=done";
"has kills_zombie" checks a field exists. The type may also be an event name ("wait death").
"""
import argparse
import asyncio
import base64
import hashlib
import json
import os
import struct
import sys
import time

GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
clients = set()
WAIT_TIMEOUT = 120
inbox = []  # parsed inbound messages, for wait/expect
inbox_event = None
expect_from = 0
log_file = None


def stamp():
    return time.strftime("%H:%M:%S")


def frame(text: str) -> bytes:
    data = text.encode("utf-8")
    head = bytes([0x81])
    n = len(data)
    if n < 126:
        head += bytes([n])
    elif n < 65536:
        head += bytes([126]) + struct.pack(">H", n)
    else:
        head += bytes([127]) + struct.pack(">Q", n)
    return head + data


async def read_frame(reader):
    b1, b2 = await reader.readexactly(2)
    opcode = b1 & 0x0F
    fin = b1 & 0x80
    n = b2 & 0x7F
    if n == 126:
        n = struct.unpack(">H", await reader.readexactly(2))[0]
    elif n == 127:
        n = struct.unpack(">Q", await reader.readexactly(8))[0]
    mask = await reader.readexactly(4) if b2 & 0x80 else b"\0\0\0\0"
    payload = bytearray(await reader.readexactly(n))
    for i in range(n):
        payload[i] ^= mask[i % 4]
    return opcode, bool(fin), bytes(payload)


def show(text: str):
    global inbox_event
    try:
        msg = json.loads(text)
    except ValueError:
        print(f"{stamp()} <- (not JSON) {text}", flush=True)
        return
    inbox.append(msg)
    if log_file:
        log_file.write(json.dumps(msg) + "\n")
        log_file.flush()
    kind = msg.get("type", "?")
    if kind == "stats":
        keys = {k: v for k, v in msg.items() if k not in ("type", "v")}
        head = ", ".join(f"{k}={keys[k]}" for k in list(keys)[:14])
        more = f" … (+{len(keys) - 14} keys)" if len(keys) > 14 else ""
        print(f"{stamp()} <- stats {head}{more}", flush=True)
    else:
        print(f"{stamp()} <- {json.dumps(msg)}", flush=True)
    if inbox_event:
        inbox_event.set()


async def handle(reader, writer):
    peer = writer.get_extra_info("peername")
    request = await reader.readuntil(b"\r\n\r\n")
    key = None
    for line in request.decode("latin-1").split("\r\n"):
        if line.lower().startswith("sec-websocket-key:"):
            key = line.split(":", 1)[1].strip()
    if not key:
        writer.close()
        return
    accept = base64.b64encode(hashlib.sha1((key + GUID).encode()).digest()).decode()
    writer.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                  f"Sec-WebSocket-Accept: {accept}\r\n\r\n").encode())
    await writer.drain()
    clients.add(writer)
    print(f"{stamp()} ** mod connected from {peer}", flush=True)
    parts = []
    try:
        while True:
            opcode, fin, payload = await read_frame(reader)
            if opcode == 0x8:
                break
            if opcode == 0x9:  # ping -> pong
                writer.write(bytes([0x8A, len(payload)]) + payload)
                continue
            if opcode in (0x1, 0x0):
                parts.append(payload)
                if fin:
                    show(b"".join(parts).decode("utf-8", "replace"))
                    parts = []
    except (asyncio.IncompleteReadError, ConnectionError):
        pass
    finally:
        clients.discard(writer)
        print(f"{stamp()} ** mod disconnected", flush=True)
        writer.close()


def send(text: str):
    if not clients:
        print(f"{stamp()} !! no mod connected; not sent: {text}", flush=True)
        return
    for w in list(clients):
        w.write(frame(text))
    print(f"{stamp()} -> {text}", flush=True)


def matches(msg, spec):
    """type[:field=value[,field=value...]] — the type may also be an event name."""
    kind, _, conds = spec.partition(":")
    if msg.get("type") != kind and msg.get("event") != kind:
        return False
    for cond in filter(None, conds.split(",")):
        field, _, value = cond.partition("=")
        if field.endswith("!"):  # field!=value
            if str(msg.get(field[:-1])).lower() == value.lower():
                return False
        elif field.startswith("has "):
            if field[4:] not in msg:
                return False
        elif str(msg.get(field)).lower() != value.lower():
            return False
    return True


cursor = 0


async def wait_for(spec, timeout=120):
    """Waits for a message after the one the previous wait matched (so nothing that arrived early is missed)."""
    global inbox_event, cursor
    deadline = time.time() + timeout
    while time.time() < deadline:
        for i in range(cursor, len(inbox)):
            if matches(inbox[i], spec):
                cursor = i + 1
                return inbox[i]
        inbox_event = asyncio.Event()
        try:
            await asyncio.wait_for(inbox_event.wait(), timeout=max(0.1, deadline - time.time()))
        except asyncio.TimeoutError:
            pass
    return None


async def run_script(path):
    global expect_from
    failures = 0
    while not clients:
        await asyncio.sleep(0.5)
    for raw in open(path, encoding="utf-8"):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("sleep "):
            await asyncio.sleep(float(line.split()[1]))
        elif line.startswith("wait "):
            m = await wait_for(line.split(None, 1)[1], WAIT_TIMEOUT)
            print(f"{stamp()} ** {'got' if m else 'TIMEOUT waiting for'} {line.split(None, 1)[1]}", flush=True)
            if not m:
                failures += 1
        elif line.startswith("expect "):
            spec = line.split(None, 1)[1]
            ok = any(matches(m, spec) for m in inbox[expect_from:])
            print(f"{stamp()} ** expect {spec}: {'ok' if ok else 'MISSING'}", flush=True)
            failures += 0 if ok else 1
            expect_from = len(inbox)
        elif line == "quit":
            break
        else:
            send(line)
    print(f"{stamp()} ** script finished, {failures} failure(s)", flush=True)
    return failures


async def stdin_loop():
    loop = asyncio.get_running_loop()
    while True:
        line = await loop.run_in_executor(None, sys.stdin.readline)
        if not line:
            await asyncio.sleep(3600)
            continue
        line = line.strip()
        if line:
            send(line)


async def main():
    global log_file
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=9000)
    ap.add_argument("--script")
    ap.add_argument("--log")
    ap.add_argument("--timeout", type=float, default=120, help="seconds each 'wait' may take")
    args = ap.parse_args()
    global WAIT_TIMEOUT
    WAIT_TIMEOUT = args.timeout
    if args.log:
        log_file = open(args.log, "a", encoding="utf-8")
    server = await asyncio.start_server(handle, args.host, args.port)
    print(f"{stamp()} ** mock Cuebot listening on ws://{args.host}:{args.port}/ — type commands, e.g.", flush=True)
    print('     {"cmd":"heal","viewer":"bob","redemptionId":"r1"}   or   spawn tier=low count=2 viewer=amy source=bits', flush=True)
    async with server:
        if args.script:
            failures = await run_script(args.script)
            sys.stdout.flush()
            os._exit(1 if failures else 0)  # an open game connection would keep asyncio alive
        await stdin_loop()


if __name__ == "__main__":
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        pass
