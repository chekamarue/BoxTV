#!/usr/bin/env python3
"""Require every translatable app string to exist in every packaged locale.

The app's own ``res/values*/strings.xml`` holds two kinds of entry:

* **Brand overrides** — strings core supplies, re-declared here because they name BoxTV rather
  than OwnTV (``app_name``, ``brand_own``, ...). Marked ``translatable="false"``, so a locale
  omitting them is correct: the app falls back to the brand name everywhere.
* **BoxTV-only copy** — strings core has never heard of (``settings_quick_hide_adult``,
  ``update_ready``, ...). These are hand-translated into every packaged locale, and a locale
  missing one silently renders English while the rest of that language is translated.

Only the second kind is checked. The rule is deliberately per-locale, not "is it translated":
a locale that translates its neighbours must carry *every* key, translated or not, so a new
string cannot land in one language folder and be forgotten in the other twenty-five.
"""
from __future__ import annotations

import argparse
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES_ROOT = ROOT / "app" / "src" / "main" / "res"
BASE = RES_ROOT / "values" / "strings.xml"

STRING_RE = re.compile(r'<string\s+name="([^"]+)"([^>]*)>')
TRANSLATABLE_FALSE = re.compile(r'translatable="false"')


def _keys(path: Path) -> tuple[set[str], set[str]]:
    """Return (all keys, translatable keys) declared in one strings.xml."""
    if not path.is_file():
        return set(), set()
    text = path.read_text(encoding="utf-8")
    all_keys: set[str] = set()
    translatable: set[str] = set()
    for match in STRING_RE.finditer(text):
        name, attrs = match.group(1), match.group(2)
        all_keys.add(name)
        if not TRANSLATABLE_FALSE.search(attrs):
            translatable.add(name)
    return all_keys, translatable


def check() -> tuple[list[str], int]:
    if not BASE.is_file():
        return [f"{BASE.relative_to(ROOT).as_posix()}: base strings.xml is missing"], 0

    _, base_translatable = _keys(BASE)
    errors: list[str] = []
    locales = 0

    for directory in sorted(RES_ROOT.glob("values-*")):
        # values-night and friends carry no strings at all; nothing to compare.
        path = directory / "strings.xml"
        if not path.is_file():
            continue
        locale_keys, _ = _keys(path)
        # A locale with no app strings at all is not a translation target yet — it is not
        # "missing 40 strings", it simply has not started. Only partially-populated folders
        # count, because those are the ones that silently render English.
        if not locale_keys:
            continue
        locales += 1
        relative = directory.relative_to(ROOT).as_posix()
        for key in sorted(base_translatable - locale_keys):
            errors.append(f"{relative}/strings.xml: missing translatable string {key!r}")

    return errors, locales


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.parse_args(argv)
    errors, locales = check()
    if errors:
        print("Locale coverage check failed:")
        for error in errors:
            print(f"  {error}")
        print(
            "\nA new app string must be added to every packaged locale (English text is an\n"
            "acceptable placeholder a translator refines later). Strings marked\n"
            'translatable="false" are exempt — they are brand names, not copy.'
        )
        return 1
    print(f"Locale coverage check OK ({locales} locale folders)")
    return 0


if __name__ == "__main__":
    sys.exit(main())