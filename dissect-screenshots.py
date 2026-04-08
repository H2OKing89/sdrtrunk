#!/usr/bin/env python3
"""Dev script: send each screenshot through qwen3.5:9b vision and write a
.dissect.md sidecar next to each image.

Usage:
    python3 dissect-screenshots.py              # process all, skip existing
    python3 dissect-screenshots.py --force      # overwrite all sidecars
    python3 dissect-screenshots.py --image assets/screenshots/gui/player/player_envents.png
"""

from __future__ import annotations

import argparse
import base64
import datetime
import json
import sys
import time
import urllib.request
from pathlib import Path

OLLAMA_BASE_URL = "http://10.1.60.2:11434"
MODEL = "qwen3.5:9b"
SCRIPT_DIR = Path(__file__).resolve().parent
SCREENSHOTS_ROOT = SCRIPT_DIR / "assets" / "screenshots"
SIDECAR_SUFFIX = ".dissect.md"
REQUEST_TIMEOUT_SECONDS = 600

PROMPT = (
    "Describe the image in detail. Only describe what is visible. "
    "Mention the application and window title, menus, tabs, spectral plots, "
    "tables, column names, visible numeric values, frequencies, aliases, "
    "and any misspellings or unusual UI details."
)


def encode_image(path: Path) -> str:
    return base64.b64encode(path.read_bytes()).decode("ascii")


def sidecar_path(image_path: Path) -> Path:
    return image_path.with_suffix(SIDECAR_SUFFIX)


def query_model(image_b64: str) -> tuple[str, float]:
    """Return (text, elapsed_seconds). text is the model's best available field."""
    payload = json.dumps({
        "model": MODEL,
        "prompt": PROMPT,
        "images": [image_b64],
        "stream": False,
        "options": {"temperature": 0},
    }).encode("utf-8")

    req = urllib.request.Request(
        f"{OLLAMA_BASE_URL}/api/generate",
        data=payload,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    start = time.monotonic()
    with urllib.request.urlopen(req, timeout=REQUEST_TIMEOUT_SECONDS) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    elapsed = time.monotonic() - start

    response_text = data.get("response") or ""
    thinking_text = data.get("thinking") or ""
    # qwen3.5 thinking models put analysis in "thinking"; "response" is empty
    text = response_text if response_text.strip() else thinking_text
    field = "response" if response_text.strip() else "thinking"
    return text, elapsed, field


def write_sidecar(image_path: Path, text: str, elapsed: float, field: str, error: str | None) -> None:
    rel = image_path.relative_to(SCRIPT_DIR)
    now = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    out = sidecar_path(image_path)

    lines = [
        f"# {image_path.name} — vision dissection",
        "",
        f"- **Model:** {MODEL}",
        f"- **Image:** {rel}",
        f"- **Run date:** {now}",
    ]
    if error:
        lines += [
            f"- **Status:** ERROR",
            f"- **Error:** {error}",
            "",
            "---",
            "",
            "_No model output — see error above._",
        ]
    else:
        lines += [
            f"- **Duration:** {elapsed:.1f}s",
            f"- **Field:** {field}",
            "",
            "---",
            "",
            text.strip(),
        ]

    out.write_text("\n".join(lines) + "\n", encoding="utf-8")


def collect_images(root: Path) -> list[Path]:
    return sorted(root.rglob("*.png"))


def parse_args() -> argparse.Namespace:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--force", action="store_true", help="Overwrite existing sidecars.")
    p.add_argument("--image", type=Path, metavar="PATH", help="Process a single image file.")
    return p.parse_args()


def main() -> int:
    args = parse_args()

    if args.image:
        images = [args.image.resolve()]
        if not images[0].exists():
            print(f"ERROR: {args.image} not found", file=sys.stderr)
            return 1
    else:
        images = collect_images(SCREENSHOTS_ROOT)

    if not images:
        print("No images found.", file=sys.stderr)
        return 1

    total = len(images)
    skipped = 0
    processed = 0

    print(f"Model : {MODEL}")
    print(f"Images: {total}")
    print()

    for i, img in enumerate(images):
        sc = sidecar_path(img)
        rel = img.relative_to(SCRIPT_DIR)

        if not args.force and sc.exists():
            print(f"[{i + 1}/{total}]  SKIP  {rel}  (sidecar exists)")
            skipped += 1
            continue

        print(f"[{i + 1}/{total}]  {rel}  ...", flush=True)

        try:
            image_b64 = encode_image(img)
            text, elapsed, field = query_model(image_b64)
            write_sidecar(img, text, elapsed, field, error=None)
            print(f"         done  {elapsed:.1f}s  ({len(text)} chars, field={field})  → {sc.name}")
        except Exception as exc:
            err_str = str(exc)
            print(f"         ERROR: {err_str}", file=sys.stderr)
            write_sidecar(img, "", 0.0, "", error=err_str)

        processed += 1

        # Pause between images so the server isn't hit back-to-back.
        if i < total - 1:
            time.sleep(3)

    print()
    print(f"Done. processed={processed}  skipped={skipped}  total={total}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
