#!/usr/bin/env python3
"""Validate that all Java source paths referenced in DESKTOP_GUI_DISSECTION.md exist.

Exits with code 0 when every referenced path resolves to an existing file, or
non-zero and prints a summary of stale/missing paths when any are absent.

Usage:
    python3 scripts/validate_doc_paths.py
    python3 scripts/validate_doc_paths.py path/to/DESKTOP_GUI_DISSECTION.md
"""

import re
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent

# Markdown link targets that reference a .java path, e.g. [label](src/main/java/...java)
_LINK_PATTERN = re.compile(r"\[(?:[^\]]*)\]\(([^)]+\.java)\)")
# Bare inline references, e.g. `src/main/java/...java` or `src/test/java/...java` in backticks
_BACKTICK_PATTERN = re.compile(r"`(src/(?:main|test)/java/[^`]+\.java)`")


def collect_doc_paths(doc_path: Path) -> list[str]:
    """Return all .java paths referenced in *doc_path* (deduplicated, in order)."""
    seen: set[str] = set()
    paths: list[str] = []

    try:
        contents = doc_path.read_text(encoding="utf-8")
    except (PermissionError, OSError) as e:
        raise RuntimeError(f"Cannot read {doc_path}: {e}") from e

    for line in contents.splitlines():
        for pattern in (_LINK_PATTERN, _BACKTICK_PATTERN):
            for match in pattern.finditer(line):
                candidate = match.group(1).strip()
                # Skip external URLs (e.g. https://github.com/.../Foo.java)
                if "://" in candidate:
                    continue
                if candidate not in seen:
                    seen.add(candidate)
                    paths.append(candidate)

    return paths


def main() -> None:
    if len(sys.argv) > 1:
        given = Path(sys.argv[1])
        doc_file = given if given.is_absolute() else (REPO_ROOT / given).resolve()
    else:
        doc_file = REPO_ROOT / "DESKTOP_GUI_DISSECTION.md"

    if not doc_file.exists():
        print(f"ERROR: documentation file not found: {doc_file}", file=sys.stderr)
        sys.exit(1)

    referenced = collect_doc_paths(doc_file)
    missing: list[str] = []

    for rel_path in referenced:
        full_path = REPO_ROOT / rel_path
        if not full_path.exists():
            missing.append(rel_path)

    if missing:
        print(
            f"{doc_file} references {len(missing)} path(s) that no longer exist:\n",
            file=sys.stderr,
        )
        for p in missing:
            print(f"  MISSING: {p}", file=sys.stderr)
        print(
            "\nUpdate the document to reflect the current source layout or restore the missing files.",
            file=sys.stderr,
        )
        sys.exit(1)

    print(f"OK: all {len(referenced)} referenced Java paths exist.")


if __name__ == "__main__":
    main()
