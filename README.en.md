# CustomMusic Multimedia

[![MIT license](https://img.shields.io/badge/license-MIT-71d9ce)](LICENSE)
[![Minecraft 1.21.1](https://img.shields.io/badge/Minecraft-1.21.1-64934e)](https://www.minecraft.net/)
[![NeoForge 21.1.262](https://img.shields.io/badge/NeoForge-21.1.262-b77a4e)](https://neoforged.net/)

**Build your own multimedia workshop in Minecraft.** Record authorized audio files, tune a radio, wire your speakers, build a cinema and use a desktop inside the game.

**Minecraft 1.21.1 · NeoForge 21.1.262 · Java 21**

[Русский README](README.md) · [Quick start (Russian)](docs/guides/START-1.0.ru.md) · [Installation](#installation) · [Documentation](docs/README.md) · [Technical checks](https://github.com/m1rak03/custom-music/actions/workflows/technical-checks.yml)

> [!IMPORTANT]
> This page describes the **1.0.0 repair candidate**. It has not been published. The earlier public release with the same version number and its checksum refer to a different build. Use the separately supplied candidate JAR for testing. [Published versions](https://github.com/m1rak03/custom-music/releases).

## Feature tour

| System | What you can build |
| --- | --- |
| **Engineering workshop** | Six recipe categories, search and actual material costs. Thirty engineering components, with no levels or research gates. |
| **Radio and record players** | Record authorized MP3 files onto discs, play music, tune internet radio, use physical controls and presets, and extend the decorative antenna. |
| **Wired sound** | Speakers of several sizes, a subwoofer, amplifier and controller; equalizer, output groups and local sound zones. |
| **Multimedia computer** | One standalone computer block with a desktop, files, applications, a Windows x64 browser and connected devices. No separate tower or monitor is required to open the desktop. |
| **Cinema and web displays** | Single-lens projector, rectangular projection panels, TVs and monitors, shared playback, queues, local subtitles and a multi-panel web display. |
| **Wired media networks** | Audio Cable and Media Cable, thin leads, an interactive map of accessible loaded nodes, diagnostics, source switching and backup routes. |
| **Personal tools** | Structure locator, pocket remote, personal media collections, settings and settings backup. |
| **Decorations** | Aurora and Ember consoles with a separate gamepad, cosmetic headphones with a Music Lover advancement, a portable player with an optional Curios bonus. |

### 30 blocks in the active catalogue

| Group | Count |
| --- | ---: |
| Engineering table, recording studio, record player and radio | 4 |
| Computer and server storage | 2 |
| Audio and media cable | 2 |
| Speakers (7 types), amplifier and audio controller | 9 |
| TVs and monitors (6 variants) | 6 |
| Cinema controller, projector and projection-screen panel | 3 |
| Web-display panel and keyboard | 2 |
| Decorative consoles | 2 |
| **Total** | **30** |

Retired device registry IDs remain for save compatibility but are not part of this count.

### Copper Workshop interfaces

All **48 retained mod menus and screens** share a graphite-and-copper visual style: engineering, radio, cinema, locator, network panels, desktop and mod-owned browser chrome. Consistent controls, readable states, fitted labels, keyboard focus and 100–200% scaling adapt to small viewports. Personal desktop themes remain available. Vanilla and other mods' menus, and external website DOM/content, are unchanged.

### Connect a cinema

```text
Multimedia Computer
        │ Media Cable
        ├────── Cinema Projector ──▶ Projection Screen panels
        └────── Speaker
```

Connect a projector and speaker to the same **Media Cable** network. **Audio Cable** is for the ordinary radio/record-player audio network, not video. Power, device permissions, range and source settings still apply. [Cinema setup](docs/guides/START-1.0.ru.md#5-тонкие-кабели-карта-и-кинотеатр).

### Crafting and catalogue changes

The source tree keeps **100 recipe IDs** (97 engineering, 3 vanilla crafting). There are 87 active engineering recipes without Create or 89 with it; including vanilla crafting, **90 or 92**. No player level or research is required. Create remains optional. [Recipe details](docs/guides/ENGINEERING.md).

DJ controller, cinema light, schedule controller, computer tower and separate station monitor, laptop, wireless transmitter and wireless receiver are retired from the active catalogue. Existing registry IDs and legacy data remain for save compatibility; those devices no longer provide their former functionality. The original standalone computer returns to the creative tab and engineering table. Other TVs and monitors remain active.

- **Naygiger** suggested the two console designs. The consoles and gamepad are decorative; no games or screen pairing.
- **Autsvig** suggested the shower-head headphone skin. Headphones are decorative; first equipping in the head slot unlocks Music Lover. [Cosmetics](docs/headphone-cosmetics.md).
- **cossano** suggested the portable player. It does not play music. With optional Curios, wearing it in a functional belt slot grants +10% movement speed; without Curios there is no bonus.

Relevant item and skin tooltips show credits when Shift is held.

## Installation

1. Install Minecraft **1.21.1**, NeoForge **21.1.262** and Java **21**. Use the separately supplied checked candidate JAR when testing repairs.
2. Back up the world and configuration, then test on a copy. Remove other CustomMusic JARs from the `mods` folder and use the **same file** on the server and every client. Do not mix builds simply because the version numbers match.
3. The bundled Chromium runtime targets **Windows x64 clients** and extracts from the JAR. Dedicated servers do not load its DLLs; supported clients do not need a separate Chrome/MCEF installation.
4. Create and Curios are optional. [Bundled browser and platform details](docs/guides/OFFLINE-BROWSER.md).

### Earlier published file

For the original public 1.0.0, **not the candidate**: [official JAR](https://github.com/m1rak03/custom-music/releases/download/v1.0.0/custommusic-1.21.1-1.0.0.jar) · [SHA-256](https://github.com/m1rak03/custom-music/releases/download/v1.0.0/custommusic-1.21.1-1.0.0.jar.sha256) · [Release](https://github.com/m1rak03/custom-music/releases/tag/v1.0.0).

The original checksum is `02bb7b26c658086e9aa623d258e6761c6df8d1382711e3526c773b3de5a49ccf`. It does not describe the repair candidate.

[1.30.2](https://github.com/m1rak03/custom-music/releases/tag/v1.30.2) belongs to the earlier version line. The numerical version reset to 1.0.0 may require changing modpack dependency constraints manually.

## Browser, media and privacy

The browser provides client-local Direct / System / HTTP / HTTPS / SOCKS5 and DNS settings. This selects a Chromium route, not a Minecraft VPN. CustomMusic does not supply a proxy provider, select public proxies or reroute Minecraft gameplay/radio traffic. Manual proxy credentials are kept in memory for the chosen endpoint; failed routes do not automatically fall back to Direct. Site access, region changes, anonymity, DRM bypass and authentication bypass are not promised.

Use owned or otherwise authorized media. Private publications and collections have their own access checks; world devices use separate cooperative permissions, not universal territory protection. [Historical browser route guide](docs/guides/BROWSER-NETWORK.md) · [Private publications](docs/PRIVATE-PUBLICATION-STORAGE.ru.md).

## Build from source

Install JDK 21, Git, Git LFS and Python **3.11+** with `lzma`. Use the included Gradle Wrapper. Select tag `v1.0.0` to reproduce the original published source, or the exact candidate commit for candidate testing. The complete LFS Chromium archive is required.

```bash
git clone https://github.com/m1rak03/custom-music.git
cd custom-music
git lfs pull
git lfs fsck
./gradlew --no-daemon --console=plain -x downloadAssets -PpythonExe=python3 test build
python3 tools/check_mod_version.py
```

On Windows, use `.\gradlew.bat --no-daemon --console=plain -x downloadAssets -PpythonExe=python test build` and `python tools/check_mod_version.py`. Output is in `build/libs/`. The sole version source is `modVersion` in `gradle.properties`. Building does not publish a release.

## Verification and limits

Automated Java, resource, recipe and locale tests, dedicated-server GameTests (including optional Curios), and real-client UI checks are configured in the [technical workflow](.github/workflows/technical-checks.yml).

**Verified Copper Workshop candidate:** [CI 51926738264](https://github.com/m1rak03/custom-music/actions/runs/51926738264), commit `fb286e3f57f20412a2a1ebd3872919d65981ed9c`. 643 of 644 unit tests passed (one opt-in test skipped, zero failures or errors); 219/219 required dedicated GameTests passed without Curios and 219/219 with Curios. 92 additional Python checks passed. Verified JAR: 96,508,464 bytes; SHA-256 `14abacccbb3b0bccad7cf70b8f09e9736696226b1ba9c42f97d3ca629add9195`. The file supplied to the owner is `CustomMusic-1.21.1-1.0.0-ui-display-fix.jar`; its embedded mod version is still 1.0.0. This is a candidate, not a new public release.

A real Minecraft client on Linux/Mesa rendered all six radio ingredients and their counts, the result icon and inventory slot frames, and verified exact crafting and duplicate-click protection. Ordinary client interaction opened all six TV/monitor types and the composite web-display menu; the monitor and web menu reopened at 200% scale. Both canceled web-menu initialization paths recovered safely. The run produced 17 actual game screenshots and logs. [Full verification record](docs/reports/VERIFICATION-1.0-ui-display.md).

Historically the original published 1.0.0 passed compilation, unit tests, packaged-JAR verification and 204/204 dedicated-server GameTests in its [exact CI run](https://github.com/m1rak03/custom-music/actions/runs/51775801716). That does not validate the new file. The Linux client had no MCEF: web-menu and host state were tested, not Windows Chromium/CEF, external sites, audible sound, the user's full modpack/shaders or two real networked players. Real FPS/TPS have not been measured.

## Documentation and license

[Quick start (Russian)](docs/guides/START-1.0.ru.md) · [Engineering table](docs/guides/ENGINEERING.md) · [Thin cable](docs/thin-cables.md) · [Structure locator](docs/structure-locator.md) · [Documentation archive](docs/README.md) · [Release process](docs/guides/RELEASE-PROCESS.md).

Mod code: [MIT](LICENSE). Third-party notices and licenses: [META-INF/licenses](src/main/resources/META-INF/licenses), [third-party](third-party). The code license grants no rights to unrelated media. Report problems at [GitHub Issues](https://github.com/m1rak03/custom-music/issues) with exact versions, OS, reproduction steps and a redacted log.
