# CustomMusic 1.22.0 — Localization Pass 3

Base: Localization Pass 2 source ZIP; no gameplay, multiplayer, file-transfer, or media-engine changes.

## Changes

- Translated 32 frequently seen `legacy.custommusic` interface strings across the 20 non-English dictionaries (including Russian, already translated in the baseline).
- The newly edited legacy strings include Chromium startup, browser access/error messages, MP3 selection and decoding failures, internet radio search and stream errors, and six longer help messages.
- Fixed the projector aspect label to use the existing translated key `display.custommusic.auto` instead of the literal English `Auto`.
- Added a JUnit regression test for key legacy messages and a standalone `tools/check_legacy_coverage.py` verifier.
- No change to translation keys, network payloads, or Minecraft resources other than the language JSON values.

## Measured coverage indicators

21 language files; 713 keys each. All files share an identical key set. Values distinct from English are **not a verified measure of linguistic completeness** (some terms remain identical in multiple languages).

| Locale | Distinct from en_us before | After | Changed values in pass 3 |
|---|---:|---:|---:|
| ar_sa | 206 | 240 | 34 |
| de_de | 180 | 214 | 34 |
| es_es | 201 | 235 | 34 |
| fr_fr | 184 | 217 | 33 |
| hi_in | 206 | 240 | 34 |
| id_id | 173 | 207 | 34 |
| it_it | 177 | 211 | 34 |
| ja_jp | 211 | 245 | 34 |
| ko_kr | 211 | 245 | 34 |
| nl_nl | 172 | 206 | 34 |
| pl_pl | 193 | 227 | 34 |
| pt_br | 198 | 232 | 34 |
| ru_ru | 684 | 684 | 0 |
| sv_se | 184 | 218 | 34 |
| th_th | 206 | 240 | 34 |
| tr_tr | 195 | 229 | 34 |
| uk_ua | 206 | 240 | 34 |
| vi_vn | 180 | 214 | 34 |
| zh_cn | 211 | 245 | 34 |
| zh_tw | 206 | 240 | 34 |


English-identical entries remaining across non-English locales: **9231**. Review them in the separate CSV; many are intentionally shared technical names.

## Checks

- `python tools/check_translations.py` — passes (21 locales, 713 identical keys, placeholders, duplicate detection).
- `python tools/check_legacy_coverage.py` — passes (20 non-English locales, 32 reviewed legacy texts, localized projector Auto).
- `java -cp /tmp JavaSyntaxScan` after compiling `tools/JavaSyntaxScan.java` — parsed 222 Java files without parse errors.
- `./gradlew --offline clean test build` — **not completed**: Gradle 9.2.1 was not cached, DNS for services.gradle.org unavailable (`UnknownHostException`). This means the new JUnit test has not actually been run via Gradle.

## In-game checks outstanding

1. Confirm all languages display correctly in Minecraft, especially Arabic RTL, Indic scripts and Thai glyphs.
2. Compare long help messages against button widths and small screen resolutions.
3. Switch languages while the computer and Chromium GUI are open; check for stale cached text.
4. Use different client languages on the same multiplayer server; check translated error messages.
5. Arrange native-speaker review before claiming a complete 21-language release.

This is still an **incomplete translation**, not a fully tested mod or a compiled replacement JAR.
