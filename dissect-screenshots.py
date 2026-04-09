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
import os
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

_DEFAULT_OLLAMA_BASE_URL = "http://10.1.60.2:11434"
# Resolved after CLI args are parsed; default may be overridden by env or --ollama-base-url.
OLLAMA_BASE_URL: str = os.environ.get("OLLAMA_BASE_URL", _DEFAULT_OLLAMA_BASE_URL)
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


_MAX_IMAGE_BYTES = 50 * 1024 * 1024  # 50 MiB


def encode_image(path: Path) -> str:
    size = path.stat().st_size
    if size > _MAX_IMAGE_BYTES:
        raise ValueError(
            f"Image {path} is {size / (1024 * 1024):.1f} MiB, exceeding the "
            f"{_MAX_IMAGE_BYTES // (1024 * 1024)} MiB limit; skipping."
        )
    return base64.b64encode(path.read_bytes()).decode("ascii")


def sidecar_path(image_path: Path) -> Path:
    return image_path.with_suffix(SIDECAR_SUFFIX)


def query_model(image_b64: str) -> tuple[str, float, str]:
    """Return (text, elapsed_seconds, field). text is the model's best available field."""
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
    try:
        with urllib.request.urlopen(req, timeout=REQUEST_TIMEOUT_SECONDS) as resp:
            data = json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        body = ""
        try:
            body = exc.read().decode("utf-8", errors="replace")
        except Exception:
            pass
        raise RuntimeError(
            f"Ollama HTTP {exc.code} {exc.reason}: {body[:500]}"
        ) from exc
    except urllib.error.URLError as exc:
        raise RuntimeError(
            f"Ollama connection/timeout error: {exc.reason}"
        ) from exc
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
    p.add_argument(
        "--ollama-base-url",
        default=None,
        metavar="URL",
        help="Ollama base URL (default: $OLLAMA_BASE_URL env var or http://localhost:11434).",
    )
    return p.parse_args()


def main() -> int:
    global OLLAMA_BASE_URL
    args = parse_args()

    if args.ollama_base_url:
        OLLAMA_BASE_URL = args.ollama_base_url
    # else: already resolved from env/default at module load time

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
        try:
            rel = img.relative_to(SCRIPT_DIR)
        except ValueError:
            rel = img  # absolute path for images outside SCRIPT_DIR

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
