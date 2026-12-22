"""Reuse the isolated launchers and the real audio/feed smoke screen."""
import argparse
from pathlib import Path
import shutil
import subprocess
import sys

here = Path(__file__).resolve().parent
parser = argparse.ArgumentParser()
parser.add_argument("target", choices=("desktop", "android", "ios"))
parser.add_argument("destination", type=Path)
args = parser.parse_args()
dest = args.destination.resolve()
subprocess.run([sys.executable, str(here.parent / "m01a1/stage.py"), args.target, str(dest)], check=True)
entry = {
    "desktop": "desktopMain/kotlin/main.kt",
    "android": "androidMain/kotlin/ProbeActivity.kt",
    "ios": "iosMain/kotlin/MainViewController.kt",
}[args.target]
path = dest / "composeApp/src" / entry
source = path.read_text(encoding="utf-8")
if source.count("AudioProbe") != 2:
    raise ValueError("Unexpected launcher")
path.write_text(source.replace("AudioProbe", "VideoProbe").replace("M01a.1", "M01b.1"), encoding="utf-8")
if args.target == "android":
    build = dest / "composeApp/build.gradle.kts"
    source = build.read_text(encoding="utf-8")
    if source.count("com.sedsoftware.tackle.m01a1") != 1:
        raise ValueError("Unexpected application ID")
    build.write_text(source.replace("com.sedsoftware.tackle.m01a1", "com.sedsoftware.tackle.m01b1"), encoding="utf-8")

for platform in ("common", args.target):
    folder = dest / "shared/compose/src" / (platform + "Main") / "kotlin/com/sedsoftware/tackle/compose/ui/media"
    shutil.copyfile(here / (platform + ".kt"), folder / "VideoProbe.kt" if platform == "common" else folder / "Candidate.kt")

if args.target == "desktop":
    # Share the existing one-shot JavaFX startup with the Viewer and smoke screen.
    attachment = folder / "AttachmentPlayer.kt"
    source = attachment.read_text(encoding="utf-8")
    if source.count("private val runtime = DesktopMediaRuntime") != 1:
        raise ValueError("Unexpected JavaFX startup")
    attachment.write_text(source.replace("private val runtime =", "internal val runtime ="), encoding="utf-8")
