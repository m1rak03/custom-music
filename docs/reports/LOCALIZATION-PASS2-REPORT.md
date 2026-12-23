# CustomMusic — Localization Pass 2

Based on Localization Pass 1 for NeoForge 1.21.1.

Changed 19 non-English language resources; added translations for 28 status/error strings and 14 item/block names per locale.
Each locale still has 713 keys. English and Russian texts are unchanged.

## Translation coverage indicator

Counts show strings differing from English; this is **not** a measure of translation accuracy or completion.

| Locale | Before | After | Change | Remaining identical to English |
|---|---:|---:|---:|---:|
| `ar_sa` | 170 | 206 | +36 | 507 |
| `de_de` | 145 | 180 | +35 | 533 |
| `es_es` | 177 | 201 | +24 | 512 |
| `fr_fr` | 149 | 184 | +35 | 529 |
| `hi_in` | 170 | 206 | +36 | 507 |
| `id_id` | 137 | 173 | +36 | 540 |
| `it_it` | 143 | 177 | +34 | 536 |
| `ja_jp` | 176 | 211 | +35 | 502 |
| `ko_kr` | 176 | 211 | +35 | 502 |
| `nl_nl` | 136 | 172 | +36 | 541 |
| `pl_pl` | 157 | 193 | +36 | 520 |
| `pt_br` | 163 | 198 | +35 | 515 |
| `sv_se` | 148 | 184 | +36 | 529 |
| `th_th` | 170 | 206 | +36 | 507 |
| `tr_tr` | 159 | 195 | +36 | 518 |
| `uk_ua` | 170 | 206 | +36 | 507 |
| `vi_vn` | 144 | 180 | +36 | 533 |
| `zh_cn` | 176 | 211 | +35 | 502 |
| `zh_tw` | 170 | 206 | +36 | 507 |

## Scope

- Server media publication statuses, permission failures, radio and TV errors, wireless pairing problems, browser network faults.
- Item and block names for the recording studio, record player, speakers, wireless devices and multimedia computer.
- Added `tools/check_translations.py` to validate locale parity, duplicate keys, placeholders and control characters.
- No game logic, source URL, audio or network code was changed.

## Known limitations

- The remaining identical-to-English values include proper names and some intentionally identical technical terms, but many legacy errors and long UI descriptions are still untranslated.
- Translations have not had native-speaker review, line-width checks, or RTL/font rendering tests in Minecraft.
- The validator checks only structure; it cannot certify linguistic quality.
- Full Gradle build and two-client Minecraft testing remain outstanding.

## Manual checks

1. Change Minecraft locale to es_es, fr_fr, de_de, pt_br, ja_jp, zh_cn, ar_sa, th_th.
2. Inspect item tooltips, GUI widths and RTL Arabic; look for cut-off glyphs.
3. Trigger a failed wireless pairing, failed internet stream, failed media publication and unavailable screen.
4. Connect two clients with different languages and verify localized messages are client-specific.
5. Review translations with native speakers before publishing a 21-language release.
