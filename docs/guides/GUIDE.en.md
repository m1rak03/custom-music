> **Current 1.0.0 repair candidate:** use the [current English README](../../README.en.md) and [verification record](../reports/VERIFICATION-1.0-ui-display.md) for the exact JAR and known limits. The version-specific guide below is historical; retired hardware and earlier runtime assumptions do not describe the current active catalogue.

> **1.25.0 setup:** [one JAR, screen sharing, LAN and Porthole](../history/ONE-JAR-1.25.0.md). Older version-specific validation notes below are historical results, not a validation claim for this build.

[Серверная медиатека / Server media library](MEDIA-LIBRARY.md) — 1.17.0.

[Совместный URL-просмотр и книга / Shared viewing and handbook](SHARED-VIDEO.md) — 1.16.0.

See [version 1.15.0: independent systems, permissions, old TVs and configurable channels](MULTIPLAYER.md#english).

# CustomMusic Multimedia — English user guide

Minecraft 1.21.1 · NeoForge 21.1.262 or a compatible newer 21.1 build · Java 21

## Installation and building

Use the supplied `custommusic-1.21.1-1.25.0.jar`. Replace the previous CustomMusic JAR on the server and every client; do not install multiple versions together. JLayer, MCEF and the Windows x64 Chromium runtime are bundled in the JAR. The runtime is automatically extracted to the instance cache without another download. This browser payload supports Windows x64 clients; the dedicated server may use another OS. To show the selected computer application on connected screens, click Share screen: media travels over the existing Minecraft connection, without another LAN/Porthole video port. Optional HTTP library publishing remains a separate mode. Build from source with `gradlew.bat build` on Windows or `./gradlew build` on Linux/macOS, using Java 21. Output is in `build/libs`.

## Engineering and creative inventory

The P2 recipes below describe this development branch, not the earlier JAR linked above.

Technical equipment is made exclusively at the Engineering Table. Categories, search, result previews, material quantities and missing-material highlighting are available. Materials are taken from the six staging slots and player inventory. Leftovers return when closing the screen. Recipes use the `custommusic:engineering` type and support datapacks.

Use a **normal crafting table** for the three starter items. For the Engineering Table, the top row is iron ingot / empty / iron ingot, the middle is plank / crafting table / plank, and the bottom is plank / empty / plank. A blank disc is iron ingot / redstone dust / iron ingot vertically in one column. The handbook is a shapeless recipe: book + either redstone dust or red dye. For your first listening setup, make the writer and player at the Engineering Table. Both use note blocks, not diamond jukeboxes.

The current candidate uses ordinary engineering recipes without research and level locks. Select a category or search, check the required materials, and craft. The actual recipe costs are unchanged. With Create installed, optional bulk recipes make six coils from one copper block or four speaker membranes from one phantom membrane; ordinary alternatives remain available without Create. See the [historical P2 price comparison](RECIPE-BALANCE.md). In the current candidate, the standalone multimedia computer is visible again; the retired separate tower, station monitor and laptop are hidden. The ingredients, result preview and slot frames were verified in a real client. [Current verification](../reports/VERIFICATION-1.0-ui-display.md).

## MP3 discs and player

Place a blank disc in the Recording Studio. Choose a local MP3 or enter a local path/direct HTTP(S) MP3 URL, then record it. Files are transferred to server storage in chunks and cached by listeners. There is no artificial total-file-size cap; disk space and download time still apply. A file is downloaded before playback starts.

The music player accepts 20 discs. It supports sequential playback, disc selection, pause/resume, previous/next and ±10-second seek. Every audible source has its own session. Several players can play simultaneously. Stereo MP3 is averaged to mono for positional OpenAL playback. Perfectly opposite-phase channels can cancel when folded to mono.

Online music search uses Internet Archive, direct MP3 links or an explicitly configured resolver. Spotify/Yandex service pages open in the existing browser; service pages are not automatically extracted as downloadable MP3s. Account, codec and DRM restrictions of websites still apply.

## Internet radio and browser

FM Radio searches public MP3 broadcasts and presents them on a virtual FM dial. The displayed scale is not terrestrial radio reception. Volume and bass are adjustable. AAC/HLS broadcasts are not added by this version.

The real MCEF/Chromium mini browser stays inside Minecraft. Website playback starts locally; clicking Share screen explicitly sends the selected application to connected displays and their routed audio outputs. External browser navigation only happens when the player explicitly chooses the external-browser button. The mod does not change OS browser defaults.

## Wired cables

Connect Audio Cable to any of the six sides of an audio device. Adjacent cables connect automatically; branches and loops are supported. Default limits are 256 cable blocks and 64 devices per loaded component. Change them in the world's `serverconfig/custommusic-audio-network.toml`. Oversized components are disabled until split or reduced.

Connectivity is cached and updated after block/chunk changes. Unloaded server chunks interrupt paths; reloading restores them. The mod does not force-load chunks. A nearby speaker receives the source state even when the source chunk is absent on the listener's client.

Wireless transmitters and receivers are retired: old blocks remain compatible as inert objects, as audio now travels over cables only.

## Speakers, DSP and group controls

Default radii: Small Speaker 16, Home Speaker 32, Wall Speaker 48, Outdoor Speaker 96, Concert Speaker 192, Line Array Speaker 256 blocks. Subwoofer defaults to 32. Each output radius can be adjusted between 1 and 256. Distant speakers must be in loaded client/server chunks; increase viewing distance for 192–256-block tests.

All outputs use real mono positional sound and smooth linear distance gain. Source decoding is shared: connected outputs read one source's PCM buffer, not independent MP3 decoders. Per-output EQ is actual PCM processing: low shelf 180 Hz, mid peak 1 kHz and high shelf 4 kHz, ±12 dB. The subwoofer additionally applies a fourth-order low-pass filter with a 60–200 Hz cutoff. It is not a simple volume boost.

Audio Amplifier and Audio Controller do not emit sound. Connect them to a group, set power/volume/EQ and press **Apply to group**. Individual radii remain unchanged. Applied settings persist in the speakers. Audio Controller also provides network-wide previous/next and pause/resume controls.

EQ reserves headroom and uses a soft limiter. World-output gains are normalized using their summed volume/distance weights, protecting the mod's overlapping signals against overload. More overlapping speakers can therefore become quieter individually. Vanilla sounds, other mods and external device processing are outside this normalization.

## Computer desktop (stationary workstation)

Craft a separate tower and workstation monitor at the Engineering Table. The normal tower costs one chassis, two memory modules, one circuit and one coil; the monitor costs one circuit and two glass blocks. Place them face-adjacent in either orientation. Right-click the monitor and switch on power. Shift-right-click repairs the pair. The old all-in-one PC remains compatible but is hidden from creative inventory and the engineering catalog.

Connect it to an audio cable network or a receiver/transmitter bridge. It becomes a control hub, not another decoder or loudspeaker. Powering it off closes its apps and browser, while independent music devices keep playing.

Desktop shortcuts and the taskbar launch Browser, Music, Devices, Video and Settings. Drag window title bars, resize at the lower-right corner, minimize with `_`, close with `×`, or restore via the taskbar. Escape closes the active window first.

The taskbar clock opens the six most recent successfully opened apps and the full app list. Clear history at any time; this stores app IDs only, never websites or media details, and the list itself does not start apps or playback. Open ≡ (or right-click the desktop), then Appearance, to select one of five personal palettes or follow the shared theme, pin/unpin apps and reorder them. Open and minimized windows remain reachable. Reset appearance leaves shortcuts and recent apps untouched. These local settings are scoped to the player, server/save, dimension and computer.

- **Browser:** the existing BrowserScreen/MCEF surface inside a movable desktop window. This reuses the browser already shipped with the mod.
- **Music:** controls a connected existing player/radio: source selection, transport, ±10-second seek, volume and bass. Physical discs stay in the player, and imports use the original Recording Studio.
- **Devices:** paged list of connected external devices with localized names and coordinates.
- **Settings:** three shared desktop themes and an HTTP/HTTPS homepage. Save the URL with Save. Power, theme, homepage, selected source, owner and device UUID persist in world NBT. Open window layout belongs to the current GUI session.
- **Video:** a reserved workspace for a future video player. No video playback, TVs or projectors are claimed in this release. The common MultimediaEndpoint contract prepares device identity, position, power and capabilities for future outputs.

Website accounts/cookies stay in the player's client profile. Minimizing a browser window retains its session; closing the desktop or shutting down closes the browser surface. The computer does not replace the player's system browser.

## Language and testing

Select Russian or English in Minecraft's language settings. Mod items, screens, hints, statuses and errors use matching language dictionaries. Server status markers are translated on the receiving client. User-created track names/network labels and external website content remain unchanged.

Build/unit/server tests cover recipes, persistence, networks, permissions, DSP and translation coverage. The packaged client scenario checks localized desktop windows, drag/minimize, device listing, settings round-trip, a real Chromium page in the existing embedded browser, shutdown cleanup and creative-tab contents in both languages. Audio fixtures are silent; use a familiar track for perceptual speaker/EQ checks.

Release validation: 74 unit tests passed, one optional live-network probe skipped, 35 server GameTests passed. The packaged JAR passed the desktop/embedded-Chromium scenario in both ru_ru and en_us, including complete creative-tab contents.



## Browser update 1.10.0

The existing MCEF 2.1.6 Chromium engine is retained with a Chrome-style tab strip and address/search toolbar. Up to 16 tabs, bookmarks, local history, back/forward, reload/stop, zoom (25–300%) and HTML5 media volume (0–100%) are available. Shortcuts: Ctrl+L/T/W/Tab/D/B/H/R, F5, Alt+Left/Right, Ctrl+plus/minus/0 and Ctrl+wheel. Esc closes an open panel before closing the browser.

Only the selected tab has a live Chromium surface. Switching tabs or hiding the computer browser discards its renderer and stops its media/scripts; returning reloads the URL and loses unsaved forms and JavaScript state. Tab navigation is URL-based. Bookmarks, up to 1000 history entries, volume and zoom persist locally in config/custommusic/browser.json. Tabs themselves are not restored after closing the GUI. Cookies remain in the normal MCEF cache; clearing history does not clear cookies.

Volume controls HTML5 audio/video elements in CEF frames, including dynamically inserted media. Web Audio output is not guaranteed to follow this element-level setting. Browser audio remains local and independent from the existing spatial MP3/radio engine. Site availability does not imply media playback: codecs, DRM, login, subscriptions and region still apply. No DRM bypass, certificate bypass, User-Agent spoofing or security-disabling flags are added. Google Chrome is not installed or made the default browser. See BROWSER-TESTS.md for actual test observations.
