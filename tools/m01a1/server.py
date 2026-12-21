"""Generate synthetic fixtures in a temporary directory and serve only the named paths."""
import hashlib
import re
import subprocess
import tempfile
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path


def generate(folder, name, *args):
    path = Path(folder, name)
    subprocess.run(["ffmpeg", "-nostdin", "-loglevel", "error", *args, str(path)], check=True)
    data = path.read_bytes()
    print(name, len(data), hashlib.sha256(data).hexdigest(), flush=True)
    return data


def fixtures():
    tone = ["-f", "lavfi", "-i", "sine=frequency=440:duration=12"]
    video = ["-f", "lavfi", "-i", "testsrc2=size=320x180:rate=24:duration=4"]
    h264 = ["-c:v", "libx264", "-pix_fmt", "yuv420p", "-movflags", "+faststart"]
    with tempfile.TemporaryDirectory() as folder:
        mp3 = generate(folder, "tone.mp3", *tone, "-c:a", "libmp3lame", "-b:a", "128k")
        mp4 = generate(folder, "clip.mp4", *video, *tone[:-1], "sine=frequency=880:duration=4", *h264, "-c:a", "aac", "-shortest")
        gifv = generate(folder, "silent.mp4", *video, *h264, "-an")
    return {
        "/tone.mp3": ("audio/mpeg", mp3),
        "/tone": ("audio/mpeg", mp3),
        "/tone.mp3?v=1&case=q": ("audio/mpeg", mp3),
        "/tone.mp3?hint=audio": ("audio/mpeg", mp3),
        "/clip.mp4": ("video/mp4", mp4),
        "/silent.mp4": ("video/mp4", gifv),
    }


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass  # Never echo arbitrary request data.

    def do_HEAD(self):
        self.serve(False)

    def do_GET(self):
        self.serve(True)

    def serve(self, body):
        if self.path not in sources:
            self.send_error(404)
            return
        mime, data = sources[self.path]
        size = len(data)
        start, end, status = 0, size - 1, 200
        requested = self.headers.get("Range")
        if body and requested is not None and requested.lower().startswith("bytes=") and "," not in requested:
            match = re.fullmatch(r"bytes=(\d{0,18})-(\d{0,18})", requested.strip(), re.IGNORECASE)
            if match and any(match.groups()):
                left, right = match.groups()
                start = int(left) if left else max(0, size - int(right))
                if left and right:
                    end = min(end, int(right))
                status = 206 if start <= end else 416
            else:
                status = 416
        print(datetime.now(timezone.utc).isoformat(), self.command, self.path,
              status, mime, start, end, size, flush=True)
        self.send_response(status)
        self.send_header("Content-Type", mime)
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Cache-Control", "no-store")
        if status == 206:
            self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
        if status == 416:
            self.send_header("Content-Range", f"bytes */{size}")
        self.send_header("Content-Length", str(end - start + 1 if status != 416 else 0))
        self.end_headers()
        if body and status != 416:
            try:
                self.wfile.write(data[start:end + 1])
            except (BrokenPipeError, ConnectionResetError):
                pass


if __name__ == "__main__":
    sources = fixtures()
    with ThreadingHTTPServer(("127.0.0.1", 18158), Handler) as server:
        print("Listening on http://127.0.0.1:18158", flush=True)
        server.serve_forever()
