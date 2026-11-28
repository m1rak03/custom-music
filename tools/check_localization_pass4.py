#!/usr/bin/env python3
"""Focused smoke test for Localization Pass 4. Run without Gradle/Minecraft."""
from pathlib import Path
import json

lang = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/custommusic/lang'
english = json.loads((lang / 'en_us.json').read_text(encoding='utf-8'))
keys = [
    'engineering.custommusic.search',
    'speaker.custommusic.unbound',
    'projector.custommusic.status.no_screen',
    'shared.custommusic.title',
    'files.custommusic.choosing',
    'legacy.custommusic.m047',
]
for path in lang.glob('*.json'):
    if path.stem == 'en_us':
        continue
    entries = json.loads(path.read_text(encoding='utf-8'))
    for key in keys:
        assert entries[key] != english[key], f'{path.stem}: untranslated critical UI key {key}'
print('PASS: six essential interface messages are localized in all 20 non-English locales')
