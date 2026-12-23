# CustomMusic — Localization Pass 1 (2026-11-01)

## Scope

- Based on Virtual Files Phase 4 (NeoForge 1.21.1). No media, network, or gameplay behaviors were changed.
- Added native-language labels for the most frequently used navigation actions, media and wireless controls, radio genres, country names (CLDR), browser actions and status messages.
- Replaced the hardcoded Desktop presentation header with a translated component.
- Corrected obsolete messages implying only the device owner may configure a shared block.
- Added `InternationalLocalizationTest` for locale key parity, format arguments, and critical UI labels.
- Exported a separate `CustomMusic-1.22.0-localization-review.csv` worksheet to help finish untranslated complex messages.

## Exact status

21 language JSON files, 713 keys each. Non-English changed-value counts below indicate values *different from en_us*, not a certified human translation percentage. Proper nouns and shared terminology can legitimately match English.

| Locale | Different before / 712 | Different after / 713 | Increase |
|---|---:|---:|---:|
| `ar_sa` | 54 | 170 | +116 |
| `de_de` | 60 | 145 | +85 |
| `es_es` | 91 | 177 | +86 |
| `fr_fr` | 63 | 149 | +86 |
| `hi_in` | 54 | 170 | +116 |
| `id_id` | 45 | 137 | +92 |
| `it_it` | 57 | 143 | +86 |
| `ja_jp` | 64 | 176 | +112 |
| `ko_kr` | 64 | 176 | +112 |
| `nl_nl` | 45 | 136 | +91 |
| `pl_pl` | 53 | 157 | +104 |
| `pt_br` | 62 | 163 | +101 |
| `ru_ru` | 683 | 684 | +1 |
| `sv_se` | 48 | 148 | +100 |
| `th_th` | 54 | 170 | +116 |
| `tr_tr` | 50 | 159 | +109 |
| `uk_ua` | 54 | 170 | +116 |
| `vi_vn` | 46 | 144 | +98 |
| `zh_cn` | 64 | 176 | +112 |
| `zh_tw` | 54 | 170 | +116 |

## Validation completed

- Parsed all 21 JSON files as UTF-8.
- Verified all language key sets equal `en_us.json`.
- Verified printf-format placeholders (including `%s` and `%%`) are retained in the same order.
- Verified no blank localized values.
- Verified direct edits restricted to 21 language dictionaries and one display-label Java line (plus new test and documentation).

## Still required

**This is not a full translation.** Many longer tooltips, legacy error messages, and descriptions remain English in all languages except Russian. The separate CSV is a review backlog, not an automatic translation source.
- Have native speakers or experienced reviewers validate terminology, line length, RTL Arabic, complex scripts and glyph rendering in Minecraft.
- Confirm whether `Texts.tr` resolves all string-only UI labels after live language changes.
- Run Gradle tests and launch Minecraft in multiple languages; the full Gradle distribution is unavailable in this environment.
- Do not claim a tested JAR or complete localization yet.

## Recommended manual regression

1. Set Minecraft to Spanish, French, Japanese, Arabic, and Russian in separate runs.
2. Open computer, browser, shared video, TV catalog, file manager, radio, wireless receiver and headphone UI.
3. Inspect fonts, clipping, RTL direction, text button width and percent placeholders.
4. Check a shared server with two players using different language settings.
5. Verify no old owner-only warning is shown for shared devices.
