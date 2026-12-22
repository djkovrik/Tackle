"""Extend the M01a.1 loopback server without changing its fixtures."""
from pathlib import Path
import sys
import tempfile
import time
from datetime import datetime, timezone

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from m01a1 import server


def sources():
    data = server.fixtures()
    with tempfile.TemporaryDirectory() as folder:
        motion = server.generate(
            folder, "motion.mp4", "-f", "lavfi", "-i", "testsrc2=size=320x180:rate=24:duration=30",
            "-an", "-c:v", "libx264", "-g", "24", "-pix_fmt", "yuv420p", "-movflags", "+faststart",
        )
        Path(folder, "clip.mp4").write_bytes(data["/clip.mp4"][1])
        remux = server.generate(folder, "remux.mp4", "-i", str(Path(folder, "clip.mp4")),
                                "-map", "0:v:0", "-c:v", "copy", "-an", "-movflags", "+faststart")
    data["/motion.mp4"] = ("video/mp4", motion)
    data["/remux.mp4"] = ("video/mp4", remux)
    for stem in ("/clip", "/silent"):
        data[stem] = data[stem + ".mp4?v=1&case=q"] = data[stem + ".mp4"]
    data["/slow.mp4"] = data["/motion.mp4"]
    return data


class Handler(server.Handler):
    def serve(self, body):
        if self.path == "/missing.mp4":
            print(datetime.now(timezone.utc).isoformat(), self.command, self.path, 404, flush=True)
        if self.path == "/slow.mp4":
            print(datetime.now(timezone.utc).isoformat(), self.command, self.path, "wait 6s", flush=True)
            time.sleep(6)
        super().serve(body)


if __name__ == "__main__":
    server.sources = sources()
    with server.ThreadingHTTPServer(("127.0.0.1", 18158), Handler) as http:
        print("Listening on http://127.0.0.1:18158", flush=True)
        http.serve_forever()
