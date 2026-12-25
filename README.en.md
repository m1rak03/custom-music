# CustomMusic Multimedia

[![CustomMusic technical checks](https://github.com/m1rak03/custom-music/actions/workflows/technical-checks.yml/badge.svg?branch=dot%2Ftechnical-network-stabilization)](https://github.com/m1rak03/custom-music/actions/workflows/technical-checks.yml)

![Current radio panel schematic and source textures for a circuit, gamepad and locator. Not gameplay.](docs/images/preview-1.0/hero.png)

[Русский README](README.md) · [Detailed 1.0 tour (Russian)](docs/guides/START-1.0.ru.md) · [Documentation](docs/README.md) · [Published releases](https://github.com/m1rak03/custom-music/releases)

Build your own multimedia workshop in Minecraft: start with a record player, craft a radio, wire your speakers, put together a computer and design a cinema or arcade room.

**Minecraft 1.21.1 · NeoForge 21.1.262 · Java 21**

**The original version 1.0.0 remains published.** This page describes the current development candidate without research and level requirements. The candidate has not been published; the official release file and checksum refer only to the earlier 1.0.0 build. [Download the JAR](https://github.com/m1rak03/custom-music/releases/download/v1.0.0/custommusic-1.21.1-1.0.0.jar) · [SHA-256](https://github.com/m1rak03/custom-music/releases/download/v1.0.0/custommusic-1.21.1-1.0.0.jar.sha256) · [Release notes](https://github.com/m1rak03/custom-music/releases/tag/v1.0.0). [1.30.2](https://github.com/m1rak03/custom-music/releases/tag/v1.30.2) is an earlier release line and does not include every feature below.

## Feature tour

- **Radio and sound:** click physical controls, use four device presets, adjust volume or toggle the decorative antenna; connect speakers, headphones and local listening zones. The dial is an internet-station selector, not actual terrestrial FM/AM reception.
- **Engineering:** all ordinary recipes are available immediately, with six categories, search and material previews. No levels or prior research are required. The source tree retains 100 recipe IDs: 97 engineering and three vanilla crafting recipes. Two historical all-in-one PC recipes are hidden for compatibility. The active catalog has 93 engineering recipes without Create or 95 with it. Actual material costs remain, and Create is optional.
- **Computers:** place one accessible tower next to a monitor in either orientation, use the monitor to assemble/open the desktop and switch on its power. Sneak-use repairs a broken link. Old standalone PCs still work in existing worlds but no longer appear in the creative inventory or the engineering-table recipes. A separately crafted portable laptop has its own local applications; not all stationary network functions are available on a laptop.
- **Arcade:** independent Aurora and Ember consoles, a separately crafted gamepad and compatible screen. Play Signal Rally (racing), Relay Runner (platforming) or Relay Workshop (two-robot puzzle with a single-player fallback and server-implemented two-player input).
- **Structure locator:** choose dimension and a vanilla/mod structure, scan already loaded terrain and follow coordinates/directional guidance. It does not generate chunks or predict unexplored terrain from the world seed.
- **Shared announcements:** an authorized organizer can open a bounded server-scoped mix of already allowed sounds; listeners explicitly opt in via the configurable J key. This is not a new audio broadcast or microphone stream.
- **Accessibility:** all 15 registered mod menus have native, own, or delegated scale handling (100–200%, fitted to small viewports), including mod inventories, desktop and its own browser controls. Keyboard focus and activation do not change the external site DOM, other mods or vanilla UI.
- **Media networks and cinema:** thinner wired cables (keybinding G for a bounded, confirmed straight run), a read-only wired network map, diagnostics, output groups, source switching/backup, screen sharing, projectors, viewing access, local subtitles and library management.

![Isometric schematic of exact source model geometry for both consoles and the cosmetic headset. Not gameplay.](docs/images/preview-1.0/models.png)

![Current radio source geometry and texture schematic. Not gameplay.](docs/images/preview-1.0/radio-panel.png)

Console idea credited to **Naygiger**; shower-head cosmetic headset idea credited to **Autsvig**. These designs use original assets, not branded games or copyrighted soundtracks. Credits appear via Shift on relevant items; the cosmetic skin does not change headset functionality.

[Console controls](docs/game-consoles.ru.md) · [Relay Runner](docs/games/relay-runner.ru.md) · [Relay Workshop and guest controls](docs/relay-workshop.ru.md) · [Headphone cosmetic instructions](docs/headphone-cosmetics.md) · [Thin cables](docs/thin-cables.md) · [Structure locator](docs/structure-locator.md)

![Thirty engineering component sprites from the actual source tree, enlarged for inspection. Not an inventory screenshot.](docs/images/preview-1.0/components.png)

## Install the published release

For testing candidate fixes, use the separately supplied checked JAR rather than the older published download below. Do not mix builds even if they use the same version number.

1. Install Minecraft **1.21.1**, NeoForge **21.1.262**, and Java **21**.
2. Download the [official 1.0.0 JAR](https://github.com/m1rak03/custom-music/releases/download/v1.0.0/custommusic-1.21.1-1.0.0.jar) for Minecraft 1.21.1 and check its [SHA-256](https://github.com/m1rak03/custom-music/releases/download/v1.0.0/custommusic-1.21.1-1.0.0.jar.sha256): `02bb7b26c658086e9aa623d258e6761c6df8d1382711e3526c773b3de5a49ccf`. Put the matching JAR in the server and every client's `mods` directory. Remove other CustomMusic versions.
3. On a supported Windows x64 client, the bundled native Chromium runtime extracts from the JAR automatically on first startup; no separate MCEF or Chrome download. Dedicated servers do not load or extract the client browser.
4. For migration from an earlier version, back up the world and configurations before testing on a copy; update all players and the server together. The numeric version reset from 1.30.x to 1.0.0 may require updating modpack version constraints manually. [1.30.2](https://github.com/m1rak03/custom-music/releases/tag/v1.30.2) is archived, not the current 1.0.0 installation target.

The bundled browser targets **Windows x64 clients only**. Linux/macOS dedicated servers are independent of this client payload; other client platforms are not a supported browser target. Site authorization, codec, DRM and network restrictions still apply. Use only owned or otherwise authorized media; do not distribute someone else's content without permission. Shared world devices are collaborative; private library and publication access controls are separate.

## Build and verification

Install JDK 21, Git, Git LFS and Python 3.11+ with `lzma`. To build the exact published 1.0.0 source, check out tag `v1.0.0`:

```bash
git clone https://github.com/m1rak03/custom-music.git
cd custom-music
git checkout v1.0.0 # source of the published release
git lfs pull
git lfs fsck
./gradlew --no-daemon --console=plain -x downloadAssets -PpythonExe=python3 test build
python3 tools/check_mod_version.py
```

Windows: run `.\gradlew.bat --no-daemon --console=plain -x downloadAssets -PpythonExe=python test build`, then `python tools/check_mod_version.py`. Output is in `build/libs/`. The sole source of the mod version is `modVersion` in `gradle.properties`.

The following historical results apply only to the original published 1.0.0. The new candidate has separate verification. The published 1.0.0 build passed compilation, unit tests, JAR verification and 204/204 dedicated-server GameTests in its [exact CI run](https://github.com/m1rak03/custom-music/actions/runs/51775801716). Verify the [release checksum](https://github.com/m1rak03/custom-music/releases/download/v1.0.0/custommusic-1.21.1-1.0.0.jar.sha256). Static asset previews and server tests are not manual GPU/client, Windows Chromium, physical two-client or measured FPS/TPS validation; those limits remain separate.

[Release procedure](docs/guides/RELEASE-PROCESS.md) · [Offline browser details](docs/guides/OFFLINE-BROWSER.md) · [English guide (earlier feature documentation)](docs/guides/GUIDE.en.md)

## License

Mod code: [MIT](LICENSE). Third-party notices and bundled browser/library licenses: [META-INF/licenses](src/main/resources/META-INF/licenses), [third-party](third-party). The license does not grant rights to unrelated media. Report bugs at [GitHub Issues](https://github.com/m1rak03/custom-music/issues) with your exact version, OS, steps and a redacted log.
