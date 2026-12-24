"""Read-only regression checks for the pre-promotion DESIGN.3 review snapshot."""
import argparse
import hashlib
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
DOC = ROOT / "docs/design"
SRC = ROOT / "shared/compose/src"
PACKAGE = "kotlin/com/sedsoftware/tackle/compose"
IMAGES = SRC / "test/snapshots/images"
PREFIX = "com.sedsoftware.tackle.compose_ScreenTest_render"
THEMES = ("light", "dark")


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def digest(path):
    data = path.read_bytes()
    require(data.startswith(b"\x89PNG\r\n\x1a\n"), f"Expected PNG (git lfs pull): {path}")
    return hashlib.sha256(data).hexdigest()


def manifest(paths, expected):
    lines = []
    for path in sorted(paths, key=lambda p: p.as_posix()):
        lines.append(f"{digest(path)}  {path.relative_to(ROOT).as_posix()}\n")
    actual = hashlib.sha256("".join(lines).encode()).hexdigest()
    require(actual == expected, f"Archive changed: {actual}")
    print(len(lines), actual)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--renders", action="store_true", help="also compare candidate record output")
    args = parser.parse_args()
    data = (DOC / "review-data.js").read_text(encoding="utf-8").splitlines()
    ids = re.findall(r'^\| \[(M[\w.]+)\]', (DOC / "implementation-progress.md").read_text(encoding="utf-8"), re.M)
    require(len(ids) == 82 and ids == [line.split('"')[1] for line in data if line.startswith('"M')], "Iteration mismatch")
    versions_order = ids + ["review-1", "review-2"]
    scenes = [json.loads(line.rstrip(",")) for line in data if line.startswith("[")]
    test = (SRC / "androidUnitTest" / PACKAGE / "ScreenTest.kt").read_text(encoding="utf-8")
    migrated, added = test.split("val migrated = setOf(")[1].split("val candidates = migrated + setOf(")
    registered = set(re.findall(r'"(\w+)"', migrated))
    new = set(re.findall(r'"(\w+)"', added.split("private fun checkGoldens")[0]))
    require(len(registered) == 217 and len(new) == 664 and not registered & new, "Registry changed")
    preview = SRC / "commonMain" / PACKAGE / "preview"
    sources = [(name, p.name) for p in preview.glob("*.kt")
               for name in re.findall(r'fun Preview(\w+)\(\)', p.read_text(encoding="utf-8"))]
    require(sorted(sources) == sorted((n, f) for n, f, _, _ in scenes), "Preview index changed")
    require(len({row[0] for row in scenes}) == len(scenes) == 883, "Unexpected scene count")
    originals, archive, output = set(), set(), {}
    for name, _, original, versions in scenes:
        require(original == (name not in new), f"Invalid historical flag: {name}")
        require(bool(versions) == (name in registered | new), f"Invalid candidate flag: {name}")
        require(versions == sorted(set(versions), key=versions_order.index), f"Invalid order: {name}")
        for theme in THEMES:
            suffix = f"{name}-{theme}"
            if original:
                originals.add(IMAGES / f"{PREFIX}[{suffix}].png")
            history = [DOC / "candidates" / step / f"{suffix}.png" for step in versions]
            archive.update(history)
            if history:
                case = "Candidate" + suffix if original else suffix
                output[IMAGES / f"{PREFIX}[{case}].png"] = history[-1]
    require(len(output) == 1762 and not originals.intersection(output), "Candidate name collision")
    require(archive == set((DOC / "candidates").rglob("*.png")), "Archive index mismatch")
    manifest(originals, "f4103de4fb68467b59a082d31e353c2a8b136d3d5a66bdb895060a1e3930938c")
    revisions = {p for p in archive if p.parent.name == "review-1"}
    manifest(revisions, "efbef7b9e4ffa20852ea8d4d0eb5495dedc7befe3de6f00ff32fb410e1c61bd7")
    second = {p for p in archive if p.parent.name == "review-2"}
    manifest(second, "a48e62d79e55eca983f1acfd0ca282cbb62f3c2cb032356d9730f4a7badb2297")
    manifest(archive - revisions - second, "bded2c48af33e90f1f3696199daf3f8b9c6ade16074bd1a72ea2c2797b51103d")
    expected = originals.union(output) if args.renders else originals
    found = set(IMAGES.glob("*.png"))
    require(found == expected, f"Missing: {len(expected-found)}, extra: {len(found-expected)}")
    if args.renders:
        changed = [p.name for p, ref in output.items() if digest(p) != digest(ref)]
        print(*sorted(changed), sep="\n")
        require(not changed, f"{len(changed)} candidate PNG byte differences, inspect renderer and pixels")
        print("1762 candidate PNGs match the latest archived versions byte for byte")


if __name__ == "__main__":
    main()
