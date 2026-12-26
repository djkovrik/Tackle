"""Read-only regression checks for the approved DESIGN.3 snapshot and its pre-promotion sources."""
import argparse
import csv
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


def manifest(paths, expected, *, historical=False):
    lines = []
    for path in sorted(paths, key=lambda p: p.as_posix()):
        canonical = IMAGES / path.name if historical else path
        lines.append(f"{digest(path)}  {canonical.relative_to(ROOT).as_posix()}\n")
    actual = hashlib.sha256("".join(lines).encode()).hexdigest()
    require(actual == expected, f"Archive changed: {actual}")
    print(len(lines), actual)


def load_updates():
    path = DOC / "golden-updates.tsv"
    require(hashlib.sha256(path.read_bytes()).hexdigest() == "19d013de8a19a097eb6ddd169b207fcf576ac964ab5908811b1c3e19ef03ea73",
            "Post-approval manifest changed")
    with path.open(encoding="utf-8") as stream:
        rows = csv.DictReader(stream, delimiter="\t")
        updates = {(r["scene"], r["theme"]): (r["preview"], r["sha256"]) for r in rows}
    require(len(updates) == 44 and all(t in THEMES for _, t in updates), "Invalid delta")
    return updates


def check_approved(scenes, updates):
    rows = ["scene\ttheme\tsource\tsha256\ttarget\n"]
    targets = set()
    for name, _, _, versions in sorted(scenes):
        for theme in THEMES:
            suffix = f"{name}-{theme}"
            target = IMAGES / f"{PREFIX}[{suffix}].png"
            source = (DOC / "candidates" / versions[-1] / f"{suffix}.png" if versions
                      else DOC / "originals" / target.name)
            oid = digest(source)
            if (name, theme) not in updates:
                require(digest(target) == oid, f"Golden differs from {source}: {target}")
            targets.add(target)
            rows.append(f"{name}\t{theme}\t{source.relative_to(ROOT).as_posix()}\t{oid}\t"
                        f"{target.relative_to(ROOT).as_posix()}\n")
    for (name, theme), (_, expected) in updates.items():
        target = IMAGES / f"{PREFIX}[{name}-{theme}].png"
        require(digest(target) == expected, f"Follow-up golden changed: {target}")
        targets.add(target)
    require(set(IMAGES.rglob("*.png")) == targets, "Canonical PNG inventory mismatch")
    data = "".join(rows).encode()
    require(data == (DOC / "approved-goldens.tsv").read_bytes(), "Approval manifest mismatch")
    require(hashlib.sha256(data).hexdigest() == "ecb833609be5ae1c3b06a70abec1fd6d6099b88664b8af78d33fca874e9ff667",
            "Approved mapping changed")
    print(f"{len(targets)} canonical goldens match the approved manifest + {len(updates)} follow-up PNGs")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pre-promotion", action="store_true", help="run in a ce719f4f tree with its old registry")
    parser.add_argument("--renders", action="store_true", help="also compare candidate record output")
    parser.add_argument("--promoted", action="store_true", help="audit the b3830c41 tree before follow-ups")
    args = parser.parse_args()
    require(not (args.promoted and args.pre_promotion), "Choose one historical snapshot")
    updates = {} if args.promoted or args.pre_promotion else load_updates()
    require(not args.renders or args.pre_promotion, "--renders requires --pre-promotion")
    data = (DOC / "review-data.js").read_text(encoding="utf-8").splitlines()
    ids = re.findall(r'^\| \[(M[\w.]+)\]', (DOC / "implementation-progress.md").read_text(encoding="utf-8"), re.M)
    require(len(ids) == 82 and ids == [line.split('"')[1] for line in data if line.startswith('"M')], "Iteration mismatch")
    versions_order = ids + ["review-1", "review-2"]
    scenes = [json.loads(line.rstrip(",")) for line in data if line.startswith("[")]
    test = (SRC / "androidUnitTest" / PACKAGE / "ScreenTest.kt").read_text(encoding="utf-8")
    if args.pre_promotion:
        migrated, added = test.split("val migrated = setOf(")[1].split("val candidates = migrated + setOf(")
        registered = set(re.findall(r'"(\w+)"', migrated))
        new = set(re.findall(r'"(\w+)"', added.split("private fun checkGoldens")[0]))
    else:
        require("val migrated =" not in test and "val candidates =" not in test, "Staging registry still active")
        require("maxPercentDifference = 0.0," in test, "Paparazzi tolerance changed")
        registered = {n for n, _, original, v in scenes if original and v}
        new = {n for n, _, original, v in scenes if not original and v}
    require(len(registered) == 217 and len(new) == 664 and not registered & new, "Registry changed")
    preview = SRC / "commonMain" / PACKAGE / "preview"
    sources = [(name, p.name) for p in preview.glob("*.kt")
               for name in re.findall(r'fun Preview(\w+)\(\)', p.read_text(encoding="utf-8"))]
    expected = {(n, f) for n, f, _, _ in scenes}
    expected.update((n, f) for (n, _), (f, _) in updates.items())
    require(sorted(sources) == sorted(expected), "Preview index changed")
    require(len({n.casefold() for n, _ in sources}) == (886 if updates else 883), "Scene collision")
    require(len({row[0].casefold() for row in scenes}) == len(scenes) == 883, "Unexpected scene count")
    original_dir = IMAGES if args.pre_promotion else DOC / "originals"
    originals, archive, output = set(), set(), {}
    for name, _, original, versions in scenes:
        require(original == (name not in new), f"Invalid historical flag: {name}")
        require(bool(versions) == (name in registered | new), f"Invalid candidate flag: {name}")
        require(versions == sorted(set(versions), key=versions_order.index), f"Invalid order: {name}")
        for theme in THEMES:
            suffix = f"{name}-{theme}"
            if original:
                originals.add(original_dir / f"{PREFIX}[{suffix}].png")
            history = [DOC / "candidates" / step / f"{suffix}.png" for step in versions]
            archive.update(history)
            if history:
                case = "Candidate" + suffix if original else suffix
                output[IMAGES / f"{PREFIX}[{case}].png"] = history[-1]
    require(len(output) == 1762 and not {p.name for p in originals}.intersection(p.name for p in output), "Candidate name collision")
    require(archive == set((DOC / "candidates").rglob("*.png")), "Archive index mismatch")
    if not args.pre_promotion:
        require(set(original_dir.rglob("*.png")) == originals, "Original archive mismatch")
    manifest(originals, "f4103de4fb68467b59a082d31e353c2a8b136d3d5a66bdb895060a1e3930938c", historical=True)
    revisions = {p for p in archive if p.parent.name == "review-1"}
    manifest(revisions, "efbef7b9e4ffa20852ea8d4d0eb5495dedc7befe3de6f00ff32fb410e1c61bd7")
    second = {p for p in archive if p.parent.name == "review-2"}
    manifest(second, "a48e62d79e55eca983f1acfd0ca282cbb62f3c2cb032356d9730f4a7badb2297")
    manifest(archive - revisions - second, "bded2c48af33e90f1f3696199daf3f8b9c6ade16074bd1a72ea2c2797b51103d")
    if not args.pre_promotion:
        check_approved(scenes, updates)
        return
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
