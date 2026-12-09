"""Build a standalone HTML gallery from the golden images changed by a pull request."""

import argparse
import base64
import html
from pathlib import Path
import re
import subprocess


GOLDENS = "shared/compose/src/test/snapshots/images"
PNG_HEADER = b"\x89PNG\r\n\x1a\n"


def git(*args, data=None):
    return subprocess.run(["git", *args], input=data, stdout=subprocess.PIPE, check=True).stdout


def figure(revision, path, title, side):
    blob = git("show", f"{revision}:{path}")
    if blob.startswith(b"version https://git-lfs.github.com/spec/v1"):
        blob = git("lfs", "smudge", "--", path, data=blob)
    if not blob.startswith(PNG_HEADER):
        raise ValueError(f"Expected a PNG at {revision}:{path}. Check that its Git LFS object is available.")
    source = base64.b64encode(blob).decode("ascii")
    return (
        f'<figure><figcaption>{side}</figcaption><button type="button" class="thumbnail">'
        f'<img loading="lazy" src="data:image/png;base64,{source}" alt="{title} · {side}">'
        '</button></figure>'
    )


def report(base, head):
    ancestor = git("merge-base", base, head).decode().strip()
    diff = git("diff", "--name-status", "-z", "--no-renames", ancestor, head, "--", f"{GOLDENS}/*.png")
    entries = diff.decode().split("\0")
    cards = []
    for change, path in zip(entries[0::2], entries[1::2]):
        name = Path(path).stem
        scene, theme = screenshot_label(name)
        title = html.escape(f"{scene} · {theme.capitalize()}")
        label = {"A": "New", "M": "Updated", "D": "Removed"}[change]
        images = []
        if change != "A":
            images.append(figure(ancestor, path, title, "Before"))
        if change != "D":
            images.append(figure(head, path, title, "After"))
        cards.append(
            f'<article data-theme="{theme}"><h2>{title}</h2><p>{label}</p>'
            f'<div class="images">{"".join(images)}</div></article>'
        )
    template = Path(__file__).with_suffix(".html").read_text(encoding="utf-8")
    return template.replace("<!-- cards -->", "\n".join(cards))


def screenshot_label(name):
    case = name.rsplit("[", 1)[-1].removesuffix("]")
    match = re.fullmatch(r"(.+)-(light|dark)", case, re.IGNORECASE)
    if not match:
        raise ValueError(f"Expected a light or dark theme suffix in {name}.png")
    scene = match[1].replace("-", " ")
    scene = re.sub(r"(?<=[a-z])(?=[A-Z])", " ", scene)
    return scene, match[2].lower()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base", help="Pull request base revision")
    parser.add_argument("head", help="Pull request head revision")
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    args.output.write_text(report(args.base, args.head), encoding="utf-8")
