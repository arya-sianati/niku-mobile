#!/usr/bin/env python3
"""Localhost-only (127.0.0.1) periodic iOS screenshot viewer for WSL2 / Linux.

Provides a view-only fallback preview on iOS 17–18 (where CoreDevice live HEVC
streaming is unavailable because dtremotedisplayd requires iOS >= 27.0) or whenever
a browser/VNC live stream isn't used. Captures PNG frames via pymobiledevice3's
DVT Screenshot service (no Developer Disk Image required on iOS 17+) or optional
CoreDevice ScreenCaptureService, over a no-root userspace tunnel or tunneld.
"""

from __future__ import annotations

import argparse
import asyncio
import binascii
import contextlib
import dataclasses
import http.server
import ipaddress
import json
import os
import signal
import socketserver
import struct
import sys
import threading
import time
import zlib
from pathlib import Path
from typing import Any, Optional

DEFAULT_VENV_PY = Path("/home/arya/.local/share/niku-ios-preview-venv/bin/python")
DEFAULT_USBMUX_ADDR = "/var/run/usbmuxd"


def _maybe_reexec_into_venv() -> None:
    """Re-exec with the isolated pymobiledevice3 venv if invoked from system Python."""
    try:
        import pymobiledevice3  # noqa: F401
        return
    except ImportError:
        pass
    venv_py = Path(os.environ.get("NIKU_IOS_PREVIEW_VENV", str(DEFAULT_VENV_PY.parent.parent))) / "bin" / "python"
    if venv_py.is_file() and Path(sys.executable).resolve() != venv_py.resolve():
        os.execv(str(venv_py), [str(venv_py), __file__, *sys.argv[1:]])
    raise SystemExit(
        f"pymobiledevice3 not importable and venv python not found at {venv_py}"
    )


def _validate_loopback_bind(bind: str) -> str:
    """Enforce loopback-only binding so debugging/preview surfaces never reach LAN."""
    if bind.lower() == "localhost":
        return "127.0.0.1"
    try:
        addr = ipaddress.ip_address(bind)
    except ValueError as exc:
        raise SystemExit(f"Refusing non-loopback --bind {bind!r}; use 127.0.0.1") from exc
    if not addr.is_loopback:
        raise SystemExit(f"Refusing non-loopback --bind {bind!r}; preview server must bind to 127.0.0.1 only")
    return str(addr)


def _make_synthetic_png(seq: int) -> bytes:
    """Generate a valid minimal solid PNG without external image libraries for --self-test."""
    width, height = 360, 640
    r = (32 + (seq * 29) % 180) & 0xFF
    g = (64 + (seq * 47) % 160) & 0xFF
    b = (128 + (seq * 19) % 120) & 0xFF
    row = b"\x00" + bytes([r, g, b]) * width
    raw = row * height

    def chunk(tag: bytes, data: bytes) -> bytes:
        crc = binascii.crc32(tag + data) & 0xFFFFFFFF
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", crc)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", ihdr)
        + chunk(b"IDAT", zlib.compress(raw, level=1))
        + chunk(b"IEND", b"")
    )


@dataclasses.dataclass
class ViewerState:
    engine: str
    bind: str
    port: int
    udid: Optional[str]
    interval_sec: float
    self_test: bool
    paused: bool = False
    frame_seq: int = 0
    last_capture_ms: float = 0.0
    frame_bytes: Optional[bytes] = None
    error: Optional[str] = None
    connected: bool = False


HTML_PAGE = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Niku iOS Screenshot Viewer (127.0.0.1)</title>
<style>
  :root { color-scheme: dark; font-family: system-ui, -apple-system, sans-serif; }
  body { margin: 0; background: #0f1116; color: #e8ecf1; display: flex; flex-direction: column; min-height: 100vh; }
  header { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; padding: 10px 16px; background: #171b23; border-bottom: 1px solid #262c38; }
  .badge { font-size: 12px; padding: 3px 8px; border-radius: 999px; background: #232a36; color: #9fb0c7; }
  .badge.ok { background: #173626; color: #6ee7a8; }
  .badge.err { background: #3b1a1f; color: #fca5a5; }
  button, select { background: #232a36; color: #e8ecf1; border: 1px solid #353e4e; border-radius: 6px; padding: 5px 10px; cursor: pointer; font-size: 13px; }
  button:hover { background: #2d3647; }
  main { flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 16px; gap: 10px; }
  img { max-height: calc(100vh - 130px); max-width: 96vw; border-radius: 16px; border: 1px solid #2b3242; background: #090b0f; object-fit: contain; }
  .note { font-size: 12px; color: #94a3b8; text-align: center; max-width: 680px; }
  #errbox { color: #fca5a5; font-size: 13px; max-width: 720px; text-align: center; }
</style>
</head>
<body>
<header>
  <strong>iOS Screenshot Preview (127.0.0.1)</strong>
  <span id="statusBadge" class="badge">connecting...</span>
  <span id="metaBadge" class="badge">frame #0</span>
  <label>Interval
    <select id="intervalSel">
      <option value="0.5">0.5s</option>
      <option value="1.0">1.0s</option>
      <option value="1.5" selected>1.5s</option>
      <option value="3.0">3.0s</option>
      <option value="5.0">5.0s</option>
    </select>
  </label>
  <button id="pauseBtn" type="button">Pause</button>
  <button id="captureBtn" type="button">Capture Now</button>
  <a id="dlLink" href="/frame.png" download="ios-screen.png"><button type="button">Download PNG</button></a>
</header>
<main>
  <div id="errbox"></div>
  <img id="screen" alt="iPhone screen preview waiting for first capture">
  <div class="note">
    View-only periodic PNG capture (DVT / CoreDevice). Interact directly on your physical iPhone,
    or on iOS 27+ run <code>./scripts/ios-preview.sh --mode web</code> in Chrome for live 60fps mirroring + mouse/keyboard control.
  </div>
</main>
<script>
const img = document.getElementById('screen');
const statusBadge = document.getElementById('statusBadge');
const metaBadge = document.getElementById('metaBadge');
const errbox = document.getElementById('errbox');
const pauseBtn = document.getElementById('pauseBtn');
const intervalSel = document.getElementById('intervalSel');
let lastSeq = -1;
let paused = false;

async function poll() {
  try {
    const res = await fetch('/status.json', { cache: 'no-store' });
    const s = await res.json();
    paused = Boolean(s.paused);
    pauseBtn.textContent = paused ? 'Resume' : 'Pause';
    if (String(s.interval_sec) !== intervalSel.value) {
      for (const opt of intervalSel.options) {
        if (Math.abs(parseFloat(opt.value) - s.interval_sec) < 0.05) { intervalSel.value = opt.value; break; }
      }
    }
    statusBadge.textContent = s.error ? 'error' : (s.connected ? (s.engine + ' connected') : 'waiting');
    statusBadge.className = 'badge ' + (s.error ? 'err' : (s.connected ? 'ok' : ''));
    metaBadge.textContent = `frame #${s.frame_seq} · ${s.last_capture_ms.toFixed(0)} ms · ${Math.round(s.frame_bytes / 1024)} KB`;
    errbox.textContent = s.error || '';
    if (s.frame_seq > 0 && s.frame_seq !== lastSeq) {
      lastSeq = s.frame_seq;
      img.src = `/frame.png?seq=${s.frame_seq}&t=${Date.now()}`;
    }
  } catch (e) {
    statusBadge.textContent = 'server unreachable';
    statusBadge.className = 'badge err';
    errbox.textContent = String(e);
  }
}

pauseBtn.addEventListener('click', async () => {
  await fetch('/config', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ paused: !paused })
  });
  poll();
});

intervalSel.addEventListener('change', async () => {
  await fetch('/config', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ interval_sec: parseFloat(intervalSel.value) })
  });
  poll();
});

document.getElementById('captureBtn').addEventListener('click', async () => {
  await fetch('/capture', { method: 'POST' });
  setTimeout(poll, 150);
});

setInterval(poll, 450);
poll();
</script>
</body>
</html>
"""


class _ReusableThreadingHTTPServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True


def _build_handler(
    state: ViewerState,
    lock: threading.Lock,
    loop: asyncio.AbstractEventLoop,
    capture_now: asyncio.Event,
) -> type[http.server.BaseHTTPRequestHandler]:
    class Handler(http.server.BaseHTTPRequestHandler):
        def _send_json(self, code: int, payload: dict[str, Any]) -> None:
            raw = json.dumps(payload).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)

        def do_GET(self) -> None:  # noqa: N802
            path = self.path.split("?", 1)[0]
            if path == "/":
                raw = HTML_PAGE.encode("utf-8")
                self.send_response(200)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Cache-Control", "no-store")
                self.send_header("Content-Length", str(len(raw)))
                self.end_headers()
                self.wfile.write(raw)
                return
            if path == "/status.json":
                with lock:
                    payload = {
                        "mode": "screenshots",
                        "engine": state.engine,
                        "bind": state.bind,
                        "port": state.port,
                        "udid": state.udid,
                        "paused": state.paused,
                        "interval_sec": state.interval_sec,
                        "frame_seq": state.frame_seq,
                        "last_capture_ms": state.last_capture_ms,
                        "frame_bytes": len(state.frame_bytes) if state.frame_bytes else 0,
                        "connected": state.connected,
                        "error": state.error,
                        "self_test": state.self_test,
                    }
                self._send_json(200, payload)
                return
            if path == "/frame.png":
                with lock:
                    data = state.frame_bytes
                if not data:
                    self._send_json(503, {"error": "no frame captured yet"})
                    return
                self.send_response(200)
                self.send_header("Content-Type", "image/png")
                self.send_header("Cache-Control", "no-store")
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)
                return
            self._send_json(404, {"error": "not found"})

        def do_POST(self) -> None:  # noqa: N802
            path = self.path.split("?", 1)[0]
            if path == "/capture":
                loop.call_soon_threadsafe(capture_now.set)
                self._send_json(200, {"ok": True})
                return
            if path == "/config":
                length = min(int(self.headers.get("Content-Length", "0") or 0), 4096)
                raw = self.rfile.read(length) if length > 0 else b"{}"
                try:
                    data = json.loads(raw.decode("utf-8"))
                    if not isinstance(data, dict):
                        raise ValueError("JSON object expected")
                    with lock:
                        if "paused" in data:
                            state.paused = bool(data["paused"])
                        if "interval_sec" in data:
                            state.interval_sec = max(0.25, min(30.0, float(data["interval_sec"])))
                        should_wake = not state.paused
                except (ValueError, TypeError):
                    self._send_json(400, {"error": "invalid config payload"})
                    return
                if should_wake:
                    loop.call_soon_threadsafe(capture_now.set)
                self._send_json(200, {"ok": True})
                return
            self._send_json(404, {"error": "not found"})

        def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
            return

    return Handler


async def _wait_for_next_tick(capture_now: asyncio.Event, state: ViewerState, lock: threading.Lock, stop: asyncio.Event) -> bool:
    """Wait until interval expires or immediate capture is requested; return False on stop."""
    while not stop.is_set():
        with lock:
            paused = state.paused
            interval = state.interval_sec
        capture_task = asyncio.create_task(capture_now.wait())
        stop_task = asyncio.create_task(stop.wait())
        try:
            done, _ = await asyncio.wait(
                [capture_task, stop_task],
                timeout=None if paused else interval,
                return_when=asyncio.FIRST_COMPLETED,
            )
            for t in done:
                t.result()
        finally:
            for t in (capture_task, stop_task):
                if not t.done():
                    t.cancel()
                    with contextlib.suppress(asyncio.CancelledError):
                        await t
        if stop.is_set():
            return False
        capture_now.clear()
        return True
    return False


async def _capture_loop(
    args: argparse.Namespace,
    state: ViewerState,
    lock: threading.Lock,
    capture_now: asyncio.Event,
    stop: asyncio.Event,
) -> None:
    if args.self_test:
        with lock:
            state.connected = True
        while not stop.is_set():
            t0 = time.monotonic()
            png = _make_synthetic_png(state.frame_seq + 1)
            dt = (time.monotonic() - t0) * 1000.0
            with lock:
                state.frame_bytes = png
                state.frame_seq += 1
                state.last_capture_ms = dt
                state.error = None
            if not await _wait_for_next_tick(capture_now, state, lock, stop):
                break
        return

    from pymobiledevice3.remote.core_device.screen_capture_service import ScreenCaptureService
    from pymobiledevice3.remote.remote_service_discovery import RemoteServiceDiscoveryService
    from pymobiledevice3.remote.rsd_tunnel import PreferredRsdTunnel
    from pymobiledevice3.services.dvt.instruments.dvt_provider import DvtProvider
    from pymobiledevice3.services.dvt.instruments.screenshot import Screenshot
    from pymobiledevice3.tunneld.api import get_tunneld_device_by_udid, get_tunneld_tunnels

    while not stop.is_set():
        tunnel_handle: Optional[PreferredRsdTunnel] = None
        rsd: Optional[RemoteServiceDiscoveryService] = None
        try:
            if args.rsd:
                rsd = RemoteServiceDiscoveryService((args.rsd[0], int(args.rsd[1])))
                await rsd.connect()
            elif args.tunnel is not None:
                udid = args.tunnel
                if not udid:
                    tunnels = await get_tunneld_tunnels()
                    if not tunnels:
                        raise RuntimeError("No running tunnels found in tunneld (127.0.0.1:49151)")
                    udid = next(iter(tunnels))
                rsd = await get_tunneld_device_by_udid(udid)
                if rsd is None:
                    raise RuntimeError(f"UDID {udid!r} not found in tunneld")
            else:
                tunnel_handle = PreferredRsdTunnel(serial=args.udid)
                rsd = await tunnel_handle.aopen()

            if args.engine == "core-device":
                async with ScreenCaptureService(rsd) as sc:
                    with lock:
                        state.connected = True
                        state.error = None
                    while not stop.is_set():
                        t0 = time.monotonic()
                        resp = await sc.capture_screenshot()
                        png = resp["image"]
                        dt = (time.monotonic() - t0) * 1000.0
                        with lock:
                            state.frame_bytes = png
                            state.frame_seq += 1
                            state.last_capture_ms = dt
                            state.error = None
                        if not await _wait_for_next_tick(capture_now, state, lock, stop):
                            break
            else:
                async with DvtProvider(rsd) as dvt, Screenshot(dvt) as sc:
                    with lock:
                        state.connected = True
                        state.error = None
                    while not stop.is_set():
                        t0 = time.monotonic()
                        png = await sc.get_screenshot()
                        dt = (time.monotonic() - t0) * 1000.0
                        with lock:
                            state.frame_bytes = png
                            state.frame_seq += 1
                            state.last_capture_ms = dt
                            state.error = None
                        if not await _wait_for_next_tick(capture_now, state, lock, stop):
                            break
        except asyncio.CancelledError:
            raise
        except Exception as exc:
            with lock:
                state.connected = False
                state.error = f"{type(exc).__name__}: {exc}"
            with contextlib.suppress(asyncio.TimeoutError, asyncio.CancelledError):
                await asyncio.wait_for(stop.wait(), timeout=2.0)
        finally:
            if tunnel_handle is not None:
                with contextlib.suppress(Exception):
                    await tunnel_handle.aclose()
            elif rsd is not None:
                with contextlib.suppress(Exception):
                    await rsd.close()


async def _amain(args: argparse.Namespace) -> int:
    bind = _validate_loopback_bind(args.bind)
    if "USBMUXD_SOCKET_ADDRESS" not in os.environ and Path(DEFAULT_USBMUX_ADDR).is_socket():
        os.environ["USBMUXD_SOCKET_ADDRESS"] = DEFAULT_USBMUX_ADDR

    state = ViewerState(
        engine=args.engine,
        bind=bind,
        port=args.port,
        udid=args.udid,
        interval_sec=max(0.25, args.interval),
        self_test=args.self_test,
    )
    lock = threading.Lock()
    loop = asyncio.get_running_loop()
    capture_now = asyncio.Event()
    stop = asyncio.Event()

    handler_cls = _build_handler(state, lock, loop, capture_now)
    httpd = _ReusableThreadingHTTPServer((bind, args.port), handler_cls)
    actual_port = int(httpd.server_address[1])
    with lock:
        state.port = actual_port

    server_thread = threading.Thread(target=httpd.serve_forever, daemon=True)
    server_thread.start()

    for sig in (signal.SIGINT, signal.SIGTERM):
        with contextlib.suppress(NotImplementedError):
            loop.add_signal_handler(sig, stop.set)

    print(f"Screenshot viewer listening strictly on http://{bind}:{actual_port}/", flush=True)
    if args.self_test:
        print("Mode: --self-test (synthetic PNG frames; no iPhone required)", flush=True)

    task = asyncio.create_task(_capture_loop(args, state, lock, capture_now, stop))
    try:
        await stop.wait()
    finally:
        task.cancel()
        with contextlib.suppress(asyncio.CancelledError, Exception):
            await task
        httpd.shutdown()
        httpd.server_close()
    return 0


def parse_args(argv: Optional[list[str]] = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Serve periodic iOS PNG screenshots strictly on 127.0.0.1."
    )
    parser.add_argument("--bind", default="127.0.0.1", help="Loopback bind host (127.0.0.1 only)")
    parser.add_argument("--port", type=int, default=8080, help="TCP port (0 for ephemeral port)")
    parser.add_argument("--udid", default=None, help="Target USB iOS UDID")
    parser.add_argument(
        "--tunnel",
        default=None,
        help="Optional tunneld UDID (empty string picks first tunneld entry)",
    )
    parser.add_argument(
        "--rsd",
        nargs=2,
        metavar=("HOST", "PORT"),
        default=None,
        help="Explicit RSD host and port",
    )
    parser.add_argument(
        "--engine",
        choices=("dvt", "core-device"),
        default="dvt",
        help="Screenshot engine: 'dvt' (iOS 17+/27.2, no DDI needed on iOS 17+) or 'core-device' (needs DDI)",
    )
    parser.add_argument("--interval", type=float, default=1.5, help="Refresh interval in seconds")
    parser.add_argument(
        "--self-test",
        action="store_true",
        help="Serve synthetic PNG frames for local HTTP verification without an iPhone",
    )
    return parser.parse_args(argv)


def main() -> int:
    args = parse_args()
    _validate_loopback_bind(args.bind)
    if not args.self_test:
        _maybe_reexec_into_venv()
    return asyncio.run(_amain(args))


if __name__ == "__main__":
    raise SystemExit(main())
