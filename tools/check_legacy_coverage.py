#!/usr/bin/env python3
"""Regression smoke test for the legacy messages translated in Pass 3.

Checks translation presence, not correctness. Run with check_translations.py.
"""
from pathlib import Path
import json

langs = Path(__file__).resolve().parent.parent / 'src/main/resources/assets/custommusic/lang'
english = json.loads((langs / 'en_us.json').read_text(encoding='utf-8'))
identifiers = '003 005 011 018 019 020 021 023 029 030 035 037 039 056 064 065 066 076 100 102 111 115 116 164 168 172 026 028 032 033 036 070'.split()
keys = ['legacy.custommusic.m' + v for v in identifiers]
assert len(keys) == 32
for file in sorted(langs.glob('*.json')):
    if file.stem == 'en_us':
        continue
    locale = json.loads(file.read_text(encoding='utf-8'))
    same = [key for key in keys if locale[key] == english[key]]
    # Legitimate translation: French uses "Stations" for English "Stations".
    if file.stem == 'fr_fr':
        same = [key for key in same if key != 'legacy.custommusic.m023']
    if same:
        raise SystemExit(f'{file.stem}: legacy entries not translated: {same}')
projector = Path(__file__).resolve().parent.parent / 'src/main/java/ru/custommusic/client/ProjectorScreen.java'
source = projector.read_text(encoding='utf-8')
assert 'Component.translatable("display.custommusic.auto").getString()' in source, 'Projector Auto label is no longer localized'
print(f'PASS: {len(list(langs.glob("*.json")))-1} non-English locales have 32 reviewed legacy messages; projector Auto uses a translation key')
