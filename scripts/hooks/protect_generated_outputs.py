#!/usr/bin/env python3

import json
import os
import re
import sys
from pathlib import Path
from typing import Any, Dict, List, Mapping, Optional, Union

RELEVANT_TOOLS = {"apply_patch", "create_file", "create_directory"}
PROTECTED_PREFIXES = (
    "build/",
    "bin/default/",
    "web/dist/",
    "web/src/api/generated/",
)
PROTECTED_FILES = {
    "web/specs/openapi.json",
}


def normalize_path(path_value: Optional[Union[str, os.PathLike]], cwd: Union[str, Path]) -> Optional[str]:
    if not path_value:
        return None

    raw_path = str(path_value).strip()
    if not raw_path:
        return None

    candidate = Path(raw_path)

    try:
        cwd_resolved = Path(cwd).resolve(strict=False)
        if candidate.is_absolute():
            resolved = candidate.resolve(strict=False)
        else:
            resolved = (cwd_resolved / candidate).resolve(strict=False)
    except OSError:
        return raw_path.replace("\\", "/")

    try:
        relative = resolved.relative_to(cwd_resolved)
        return relative.as_posix()
    except ValueError:
        return resolved.as_posix()


def parse_apply_patch_paths(patch_text: str, cwd: Union[str, Path]) -> List[str]:
    paths: List[str] = []
    for line in patch_text.splitlines():
        match: Optional[re.Match] = re.match(r"^\*\*\* (?:Update|Add|Delete) File: (.+?)(?: -> .+)?$", line.strip())
        if not match:
            continue

        normalized = normalize_path(match.group(1), cwd)
        if normalized:
            paths.append(normalized)

    return paths


def extract_paths(payload: Dict[str, Any]) -> List[str]:
    tool_name: Optional[str] = payload.get("tool_name")
    tool_input: Dict[str, Any] = payload.get("tool_input") or {}
    cwd: str = payload.get("cwd") or os.getcwd()

    if tool_name == "create_file":
        normalized = normalize_path(tool_input.get("filePath"), cwd)
        return [normalized] if normalized else []

    if tool_name == "create_directory":
        normalized = normalize_path(tool_input.get("dirPath"), cwd)
        return [normalized] if normalized else []

    if tool_name == "apply_patch":
        return parse_apply_patch_paths(tool_input.get("input", ""), cwd)

    return []


def is_protected(path_value: Optional[str]) -> bool:
    if not path_value:
        return False

    normalized = path_value.removeprefix("./")

    if normalized in PROTECTED_FILES:
        return True

    # Invariant: each entry in PROTECTED_PREFIXES is normalised to have NO trailing
    # slash here so we can test both exact-directory matches (normalized == prefix)
    # and prefix matches (normalized.startswith(prefix + "/")) unambiguously,
    # regardless of whether PROTECTED_PREFIXES entries were written with or without a
    # trailing slash.
    for raw_prefix in PROTECTED_PREFIXES:
        prefix = raw_prefix.rstrip("/")
        if normalized == prefix or normalized.startswith(prefix + "/"):
            return True

    return False


def emit(payload: Mapping[str, Any]) -> None:
    sys.stdout.write(json.dumps(payload) + "\n")


def main() -> None:
    try:
        payload: Any = json.load(sys.stdin)
    except json.JSONDecodeError:
        print("WARNING: protect_generated_outputs: could not parse hook payload as JSON; allowing tool use",
              file=sys.stderr)
        emit({
            "hookSpecificOutput": {
                "hookEventName": "PreToolUse",
                "permissionDecision": "allow",
            }
        })
        return

    if not isinstance(payload, dict):
        print("WARNING: protect_generated_outputs: hook payload was not a JSON object; allowing tool use",
              file=sys.stderr)
        emit({
            "hookSpecificOutput": {
                "hookEventName": "PreToolUse",
                "permissionDecision": "allow",
            }
        })
        return

    tool_name = payload.get("tool_name")
    if tool_name not in RELEVANT_TOOLS:
        emit({
            "hookSpecificOutput": {
                "hookEventName": "PreToolUse",
                "permissionDecision": "allow",
            }
        })
        return

    protected_paths = []
    seen_protected = set()
    for candidate in extract_paths(payload):
        if is_protected(candidate) and candidate not in seen_protected:
            seen_protected.add(candidate)
            protected_paths.append(candidate)

    if not protected_paths:
        emit({
            "hookSpecificOutput": {
                "hookEventName": "PreToolUse",
                "permissionDecision": "allow",
            }
        })
        return

    sample = ", ".join(protected_paths[:4])
    if len(protected_paths) > 4:
        sample += f" (+{len(protected_paths) - 4} more)"

    emit({
        "hookSpecificOutput": {
            "hookEventName": "PreToolUse",
            "permissionDecision": "ask",
            "permissionDecisionReason": (
                "This tool touches generated or build-output paths: "
                f"{sample}. Prefer source files and regeneration commands. "
                "Approve only when the task explicitly targets artifacts or generated outputs."
            ),
            "additionalContext": (
                "Source of truth in this repo is src/main/java/io/github/dsheirer/web and web/src. "
                "Avoid hand-editing build/, bin/default/, web/dist/, web/specs/openapi.json, or "
                "web/src/api/generated/ unless the task is explicitly about those artifacts."
            ),
        }
    })


if __name__ == "__main__":
    main()