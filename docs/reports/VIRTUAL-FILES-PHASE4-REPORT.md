# CustomMusic 1.22.0 — Virtual Files Phase 4: shared MP3

Base: `CustomMusic-1.22.0-virtual-files-phase3-sources.zip`.

## Implemented in source

- **Explicit server publication of MP3:** a player selects a file in the private in-game virtual drive and clicks **Publish** or **Publish & Play**. The existing HTTP upload service streams bytes from disk, with a 64 MiB MP3 limit, a bounded concurrent upload pool, short-lived single-use upload permission, and a server-side MPEG Layer III decode/duration validation. Invalid streams are removed rather than listed as playable audio.
- **Media separation:** MP3 records persist beside previously published videos but are omitted from the video/TV `MediaCatalog` and not eligible for video viewing grants. Video files retain their existing behavior.
- **Persistent verified duration:** a sixth optional column is added to the manifest for the MP3 duration. The reader supports existing five-column records from previous releases. Duration scans occur on the upload HTTP worker, not on the Minecraft server tick thread.
- **Play on record player:** the computer's *selected* audio-cable-connected CustomMusic record player can load an already-published MP3 onto a **blank CustomMusic disc** in slot 0, then start playback. The server revalidates player, computer menu, power, connected source, item type, publication owner and duration before altering a disc. A recorded disc belonging to another song is never silently overwritten.
- **Reuse existing audio:** selected tracks continue through existing `MusicEntity`, speaker, amplifier/bass, audio cable and paired wireless headset routing. The existing MP3 client cache and 24 KiB chunk fetching protocol are reused; this update does not create a new PCM streaming channel.
- **My Publications** now lists video and audio with different symbols. Choosing audio targets the computer's selected record player; choose another using the arrows. Friendly connection, format and disc error strings added for Russian, Spanish and English (English fallback in the other 18 locales).
- **Revoke:** author-only deletion removes the server file and stops loaded record players that are playing the removed audio, clears that publication's disc metadata, and refuses new chunk fetches. The `MusicEntity` tick also detects invalid published IDs when previously unloaded chunks return. If the media server is disabled, audio stops but discs remain intact for possible reactivation.

## Tests performed here

- **Javac parsing:** 176 main sources and 45 test sources parsed without syntax errors. This is *not* a successful NeoForge type-checked build.
- **Standalone Java + actual JLayer decoder + HTTP:** generated a one-second MP3 with ffmpeg, loaded and validated it using the original `Mp3.duration` and bundled JLayer source/resources, uploaded it to the real `MediaStreamServer`, checked the returned ID, duration, byte-identical file and persistence across restart. Unverified or malformed audio is rejected; owner-scoped listing and delete checked with two different UUIDs; MP3 is invisible to the video grant system.
- **Video regression:** original MP4 server upload, TV video catalog listing, independent viewer HTTP grant, and Range 206 retrieval still work in the standalone transport test.
- **Localizations:** 21 JSON files parse successfully and have the same set of keys.
- **Archive/patch:** patch applied to the exact Phase 3 archive and the rebuilt files compared by hash (see validation log).

## Limitations and unresolved validation

- **Gradle/NeoForge build not completed:** wrapper needs Gradle 9.2.1, and `services.gradle.org` was not reachable (`UnknownHostException`). No compiled JAR has been produced or installed.
- **No real Minecraft multiplayer validation:** it is unverified whether buttons correctly execute in a running game, speakers reproduce the new track or wireless headsets receive audio. Test with two independently launched clients before declaring this feature released.
- The connected record player must contain an **empty CustomMusic disc**. There is no disc-free virtual-audio source yet.
- A published MP3 is not automatically visible in TV/video playlists. MP3 delivery still downloads and caches via the existing game packet protocol; multiple new clients each incur one initial file download. Monitor bandwidth and avoid large MP3 collections on slow servers.
- Published files remain accessible to listening players through the currently playing music block; the owner's private virtual drive remains local. Deleting a publication cannot erase files already cached on other players' local machines.
- Video/audio checks were run in an isolated Java environment with a minimal `MediaCatalog`/`Texts` harness to avoid unavailable NeoForge dependencies. Native Minecraft/CEF/UI integration not tested.

See `VIRTUAL-FILES-PHASE4-TESTS.md` for manual scenarios.
