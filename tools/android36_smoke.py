"""Run only on a fresh disposable, offline Android 16 phone emulator (English, gestures)."""

import argparse
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.sedsoftware.tackle"
HELP = "What is a server?"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("apk", type=Path)
    parser.add_argument("screenshots", type=Path)
    args = parser.parse_args()

    def adb(*command):
        return subprocess.check_output(["adb", "-s", args.serial, *map(str, command)], timeout=90)

    def shell(*command):
        return adb("shell", *command).decode().strip()

    def require(ok, message):
        if not ok:
            raise RuntimeError(message)

    require(re.fullmatch(r"emulator-\d+", args.serial), "Emulator only")
    require(shell("getprop", "ro.build.version.sdk") == "36", "Expected API 36")
    require(shell("settings", "get", "global", "airplane_mode_on") == "1", "Enable airplane mode")
    require(shell("settings", "get", "global", "wifi_on") == "0", "Disable Wi-Fi")
    require(not shell("pm", "list", "packages", PACKAGE), "Use a fresh AVD without Tackle")
    args.screenshots.mkdir(exist_ok=True)
    adb("install", args.apk)
    require("minSdk=24 targetSdk=36" in shell("dumpsys", "package", PACKAGE), "Unexpected APK SDKs")

    def screen(name):
        time.sleep(2)
        (args.screenshots / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))
        path = f"/sdcard/window-{os.getpid()}-{name}.xml"
        try:
            for _ in range(3):
                result = shell("uiautomator", "dump", path)
                if shell("test", "-s", path, "&&", "echo", "ready", "||", "echo", "wait") == "ready":
                    break
            else:
                raise RuntimeError(f"No UI tree at {name}: {result}")
            tree = ET.fromstring(adb("exec-out", "cat", path))
        finally:
            shell("rm", "-f", path)
        nodes = [n.attrib for n in tree.iter("node") if n.get("package") == PACKAGE]
        require(nodes, "Tackle no longer visible at " + name)
        print(name, len(nodes), "app nodes", flush=True)
        return nodes

    def tap(node):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node["bounds"]))
        shell("input", "tap", (x1 + x2) // 2, (y1 + y2) // 2)

    def has(nodes, label):
        return any(label in n["text"] or label in n["content-desc"] for n in nodes)

    print(shell("am", "start", "-W", "-n", PACKAGE + "/.MainActivity"))
    time.sleep(4)
    login = screen("login")
    require(has(login, "Sign in to Mastodon"), "Expected English sign-in")
    tap(next(n for n in login if n["class"] == "android.widget.EditText"))
    time.sleep(1)
    shell("input", "text", "abc")
    require(has(screen("keyboard"), "abc"), "Input did not reach the server field")
    require("mInputShown=true" in shell("dumpsys", "input_method"), "IME not shown")
    shell("input", "keyevent", "BACK")
    origin = screen("ime-closed")
    require(has(origin, "abc") and "mInputShown=true" not in shell("dumpsys", "input_method"), "IME Back")
    tap(next(n for n in origin if has([n], HELP)))
    require(has(screen("help"), "Example account address"), "Help did not open")
    width, height = map(int, re.findall(r"(\d+)x(\d+)", shell("wm", "size"))[-1])
    # Drag in, return to the same edge and release. No KEYCODE_BACK fallback here.
    y = height // 2
    shell(f"input motionevent DOWN 1 {y}; input motionevent MOVE {width // 6} {y}; "
          f"input motionevent MOVE {width // 4} {y}")
    (args.screenshots / "gesture.png").write_bytes(adb("exec-out", "screencap", "-p"))
    shell(f"input motionevent MOVE 4 {y}; sleep 0.3; input motionevent UP 4 {y}")
    require(has(screen("cancelled"), "Example account address"), "Cancelled Back closed Help")
    shell("input", "swipe", 1, height // 2, width // 2, height // 2, 320)
    returned = screen("back")
    require(has(returned, "abc") and has(returned, "Sign in to Mastodon"), "Back lost form")
    shell("wm", "size", "1920x1440")
    shell("wm", "density", "320")
    wide = screen("wide")
    density = int(re.findall(r"density: (\d+)", shell("wm", "density"))[-1])
    bounds = [list(map(int, re.findall(r"-?\d+", n["bounds"]))) for n in wide]
    require(max(b[2] - b[0] for b in bounds) * 160 >= 600 * density, "App window below 600 dp")
    require(has(wide, "abc") and has(wide, HELP), "Resize lost form")
    print("PASS: Android 16 launch, IME, gesture Back and large window")


if __name__ == "__main__":
    main()
