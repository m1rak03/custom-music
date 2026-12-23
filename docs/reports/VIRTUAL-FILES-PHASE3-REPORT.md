# CustomMusic 1.22.0 — Virtual Files Phase 3

Base: `CustomMusic-1.22.0-virtual-files-phase2-sources.zip`.

## Implemented

- **My publications** view in the in-game computer Files window, with a six-entry paginated list obtained from the server. The server includes only assets owned by the current authenticated player. Nothing exposes a server disk path or another player's private drive.
- **Play on screen**: choose one of the loaded, connected displays, then play a previously published server video. The server validates the open computer menu, its power state, the player's ownership of the published file, the selected display's connection through the **media cable network**, control permission, computer identity, route state, and the configured video-session limit. It reuses `SharedPlayback`, media authorization, and normal display synchronization.
- **Publish & play**: one click uploads the explicitly selected MP4/WebM file over the existing bounded HTTP(S) publication service, then requests playback on the selected linked display. Playback is only requested while the computer GUI is still open. On failure, the client reports an error.
- **Unpublish**: explicit double-click confirmation, author-only server mutation, persistent media-index update, unlink from server disk (best effort), revocation of old HTTP viewing grants and cleanup of currently tracked loaded shared-video screens. Previously published files owned by other players remain untouched.
- A loaded-only **client index of displays** avoids scanning large areas every GUI frame; selection uses the media-cable connection state. The index clears on chunk unload/world unload.
- Twelve new UI translation keys in 21 locale JSON files; Russian, English and Spanish translated, with fallback English strings in the remaining locale files.
- New JUnit regression test covering owner listing, denial of another player's delete, deletion persistence and repeat-delete behavior. A standalone HTTP integration test also verifies old grant revocation and cross-player viewing before deletion.

## Verified here

- Java 21 compiler **parse** pass for all Java sources (not semantic type checking).
- Standalone `PublishedMediaStore` + `MediaStreamServer` compiled and tested: only owner can delete, deleted content remains absent after reopening, existing grant returns 403, new grant is denied.
- Translation JSON files are valid and have identical sets of keys.
- Verified patch can reproduce the updated source tree from the previous ZIP (see validation logs).

## Not verified

- A complete Gradle/NeoForge build: the Gradle wrapper attempts to download Gradle 9.2.1 and cannot reach `services.gradle.org` in this environment.
- Real GUI clicks, Minecraft client-side index behavior, media-cable connection, two-client viewing and native playback.
- Real-world HTTPS proxy configuration.

## Not yet implemented

**Publishing MP3 as server-backed audio for shared speakers** remains a separate task. The current server media library grants short-lived viewer-scoped HTTP access specifically to video assets. Adding MP3 files to that video index would not make speakers decode and reproduce them; it would require a new authenticated audio-source routing and client refresh/lifecycle flow. Local MP3 playback in private headphones is preserved.

See `VIRTUAL-FILES-PHASE3-TESTS.md` for exact two-client scenarios.
