#!/usr/bin/env python3
"""Validate CustomMusic language resources without Minecraft or Gradle.

Run: python tools/check_translations.py
This checks structure, not translation correctness or in-game font rendering.
"""
from pathlib import Path
import json
import re
import sys

LANG = Path(__file__).resolve().parent.parent / "src/main/resources/assets/custommusic/lang"
TOKEN = re.compile(r"%(?:\d+\$)?[-+# 0,(]*\d*(?:\.\d+)?[a-zA-Z%]")

def load(path):
    def no_duplicates(pairs):
        out = {}
        for key, value in pairs:
            if key in out:
                raise ValueError(f"duplicate key {key!r} in {path.name}")
            out[key] = value
        return out
    return json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=no_duplicates)

def validate():
    english = load(LANG / "en_us.json")
    locales = list(LANG.glob("*.json"))
    if len(locales) != 21:
        raise ValueError(f"expected 21 locales; found {len(locales)}")
    for file in locales:
        entries = load(file)
        if set(entries) != set(english):
            raise ValueError(f"{file.name}: missing={set(english)-set(entries)}, extra={set(entries)-set(english)}")
        for key, value in entries.items():
            if not isinstance(value, str) or not value.strip():
                raise ValueError(f"{file.name}:{key}: empty or non-string value")
            if TOKEN.findall(value) != TOKEN.findall(english[key]):
                raise ValueError(f"{file.name}:{key}: formatter mismatch")
            if any(ord(c) < 32 and c not in '\n\t' for c in value):
                raise ValueError(f"{file.name}:{key}: control characters")
    print(f"OK: {len(locales)} locales, {len(english)} keys, no duplicate/missing keys or formatter mismatches")

if __name__ == "__main__":
    try:
        validate()
    except (ValueError, OSError) as err:
        print(f"Localization check FAILED: {err}", file=sys.stderr)
        sys.exit(1)
