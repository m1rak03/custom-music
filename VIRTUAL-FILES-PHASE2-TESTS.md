# CustomMusic 1.22.0 — Virtual Files Phase 2: publication tests

## What this phase actually does

The client-only Files app can **explicitly publish MP4, M4V or WebM files** to the server's enabled media library. The upload is streamed over an independent HTTP(S) connection, not through Minecraft packets. Once published, the file is listed under **TV / projector → Media Library** and can be selected for shared playback using the existing video session.

It **does not** publish your entire virtual drive, turn MP3 into a server-shared music-disc source, or automatically choose a TV when you press Publish. Published files are server-side copies, not temporary stream buffers. There is no player-facing unpublish button yet.

## Server prerequisites

The existing media server starts disabled for safety. On the world/server, inspect `custommusic-media/media-server.json` under the world folder. Set `enabled` to `true`, then restart Minecraft/the server. For singleplayer/integrated-server testing, the default `127.0.0.1:8123` is usable if the port is free.

For a dedicated server accessed by friends on other computers, `127.0.0.1` advertises the *friend's own PC*, not the server. Use a **publicly reachable HTTPS origin** backed by valid TLS or a loopback-bound HTTPS reverse proxy, as supported by the existing media library. Do not expose a plain HTTP media upload endpoint to the public internet. The new feature will report `disabled` or connection errors until this is set correctly.

## Required hands-on scenarios (two separate clients)

1. Launch client A and B on the same server with the mod and MCEF installed. Power a computer and connect it to a TV or projector.
2. On A: Computer → Files → Import an ordinary MP4 that is smaller than 512 MiB. Leave unrelated personal documents in the same private drive.
3. Select the MP4 and press **Publish to server**. The client should indicate completion, copy `library:<uuid>` to the clipboard, and leave the local file in place.
4. On B: open the connected display's **Media Library**, locate the published title, and choose it. Start playback; verify that **both** players see the same video, can hear its audio, and late joiners receive the current position.
5. Reconnect B, unload/reload display chunks, close the computer GUI, and verify shared playback behavior continues to respect the existing session-pause/resume policy.
6. Stop/start the server and revisit the library. The published video should persist; other *unpublished* files from A must never appear.
7. In A, attempt to publish a `.exe`, an empty file, and a file larger than 512 MiB. None should be accepted. Verify one-time upload URLs cannot be reused, and upload cancellation/logout does not leave `.part` files.
8. Publish from B too. Each owner is limited to **64 videos / 2 GiB**; the global library holds up to **1024 published files**. Ensure failures preserve the previously published collection.
9. Test the same flow through a real HTTPS proxy from separate computers; verify the correct `Content-Type`, byte-range delivery, and response to a disconnected client.
10. Run a long-play video and inspect Java heap, direct/native memory, CPU and server I/O. This needs real Minecraft clients and cannot be proven by the standalone tests.

## Remaining work

- Add a **select-display / publish-and-play** button and a player-facing **unpublish** action with proper ownership checks.
- Add a controlled audio publish/streaming flow for MP3 to connected music devices (separate from video).
- Test with actual MP4 and WebM codecs, MCEF, audio, chunk unloading and four players.
- Run `gradlew.bat clean test build` with Java 21 and reachable Gradle/NeoForge dependencies. Compilation alone cannot verify gameplay.
