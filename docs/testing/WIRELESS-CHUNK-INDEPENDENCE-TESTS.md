# CustomMusic 1.22.0 — Wireless headset chunk-independent playback

## Implementation

- New **server-authoritative** headset route refresh every 20 server ticks (1 second). Only actually loaded transmitters and music sources are considered. The client receives a bounded 49-byte route envelope plus source/track URL and playhead; decoded frames are **never** sent through Minecraft game packets.
- On the client, paired, worn headphones play from a remote snapshot; they do **not** query `clientLevel.getBlockEntity(sourcePos)` or `clientLevel.getBlockEntity(transmitterPos)`.
- Existing server authorization is enforced for MP3 chunk requests, including pairing, equipped headset, transmitter range, loaded source and source playing. Cached MP3 files and personal local files are handled by existing, separate systems.
- Transmitter handoffs are sticky; unchanged track/source/revision retains the streaming audio channel even when transmitter selection changes. New source/track/revision recreates the channel from the updated server position.
- On disconnect, logout, removing headset, expiration of heartbeat (>3.5s), leaving radio range or changing dimension: client disposes remote voice and releases decoder. Local MP3 has priority while playing. There is a 5-second retry after stream errors.
- No force-loaded chunks or network audio PCM; if the **server** unloads the source or transmitter, the headset legitimately stops. Sources must remain server-loaded to broadcast.

## Manual tests (requires real Minecraft 1.21.1 / NeoForge, new built JAR on server and all clients)

1. **Out of the client's view distance:** Host player B beside a wired music player + wireless transmitter. Set range to 128 blocks; pair headset from client A; stand A 80–100 blocks away with a client render distance low enough that B's blocks disappear, while B keeps server chunks loaded. A must still hear the same track. Check that neither transmitter nor source is loaded in A's client chunks.
2. **MP3 authorization:** With an uncached MP3 on the music block, A should receive it through existing chunked download and hear it. Unequip or unpair A's headphones and repeat with an uncached track: remote audio/download must be unavailable. Player C with unpaired headphones must not receive the private headset route.
3. **Independent listeners:** Pair A and C to the same transmitter, give them different volume settings. Both hear one source, each independently adjusts gain. No headset sound is emitted to nearby players without paired headphones.
4. **Switch and handoff:** Connect two transmitters to the same music source. Move between their overlapping zones: no restart of the audio decoder is expected when the selected source/track is unchanged. Change track, pause, resume, stop; positions and track must update with no stale replay.
5. **Source/server chunk unload:** If B leaves and the source is no longer server-loaded, audio should stop; it must not silently force-load the chunk. Restoring the loaded source and route should resume from the current server state.
6. **Audio/radio:** Test both a loaded MP3 disc and a supported live MP3 internet-radio stream in the wired source. For radio, clients stream directly using their own Internet connection (not audio bytes from server).
7. **Local priority:** Play an MP3 using H in the headphone GUI while the transmitter is on. Only the local MP3 plays; after Stop on local playback, the remote route can resume from current server position.
8. **Lifecycle:** Unequip headset, remove pairing, leave range, change dimension, disconnect and reconnect. No remote voice after invalidation. Repeat ~100 times; inspect Java heap, native memory, OpenAL voice and audio decoder counts.
9. **Source switching under lag:** Simulate temporary packet loss or server lag; after 3.5 seconds without a valid metadata refresh the client must close the remote stream, then reconnect on the next update.

## Available automated checks

- `WirelessSignalCodecTest` round-trips 10,000 route envelopes and rejects invalid sizes/versions.
- `src/main/java` and `src/test/java` parse checks (not NeoForge typechecks).
- Full Gradle `test` + `build` require Gradle 9.2.1 and dependency resolution and are **not** validated here.
