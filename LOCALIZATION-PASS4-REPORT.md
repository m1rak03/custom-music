# CustomMusic 1.22.0 — Localization Pass 4

Continues from **Localization Pass 3** and retains its full accumulated source project. No Java gameplay or networking code was modified.

## Updates

- Curated additional translations for core UI controls, media hardware, TV/projector settings, browser commands, wireless audio and virtual files.
- Translated a further set of frequent legacy MP3, error and radio-catalogue messages.
- Reused exact matching already translated phrases to keep duplicated labels consistent.
- Kept station names, URL schemes, placeholders, codecs and keyboard shortcuts unchanged where appropriate.

## Coverage indicator (not verified linguistic completeness)

All 21 locales contain the same 713 keys. The count below is the number of values that differ from `en_us` (some identical values are legitimate proper names or international terms).

| Locale | Earlier | Now | Values changed in this pass |
|---|---:|---:|---:|
| `ar_sa` | 240 | 408 | 168 |
| `de_de` | 214 | 379 | 165 |
| `en_us` | 0 | 0 | 0 |
| `es_es` | 235 | 400 | 165 |
| `fr_fr` | 217 | 385 | 168 |
| `hi_in` | 240 | 408 | 168 |
| `id_id` | 207 | 372 | 165 |
| `it_it` | 211 | 375 | 164 |
| `ja_jp` | 245 | 413 | 168 |
| `ko_kr` | 245 | 413 | 168 |
| `nl_nl` | 206 | 370 | 164 |
| `pl_pl` | 227 | 393 | 166 |
| `pt_br` | 232 | 398 | 166 |
| `ru_ru` | 684 | 684 | 0 |
| `sv_se` | 218 | 383 | 165 |
| `th_th` | 240 | 408 | 168 |
| `tr_tr` | 229 | 396 | 167 |
| `uk_ua` | 240 | 408 | 168 |
| `vi_vn` | 214 | 382 | 168 |
| `zh_cn` | 245 | 413 | 168 |
| `zh_tw` | 240 | 408 | 168 |

## Verification and limitations

- `python tools/check_translations.py`: checks 21 JSON files, duplicate/missing keys, type/empty values and printf formatting.
- `python tools/check_legacy_coverage.py`: checks the previously reviewed common legacy messages.
- The 20 non-English locales are still **partially translated**. Harder English strings remain.
- Translation quality has not been professionally reviewed by native speakers. Text fit and glyph rendering for Thai, Arabic, Chinese etc. require an actual Minecraft client.
- Gradle assembly and two-client gameplay tests have **not** been performed; a successful source archive is not a verified working JAR.
- A separate CSV lists identical-to-English strings for further editing.
