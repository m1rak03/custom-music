# CustomMusic 1.22.0 — Virtual Files 4: manual QA

This update builds on Virtual Files 3; it does **not** replace previous fixes. Use NeoForge 1.21.1, two separate clients on the same dedicated server, and Java 21.

## Prerequisites

- Enable the existing server media library in `world/custommusic-media/media-server.json` and restart the Minecraft server. LAN-only default bind is `127.0.0.1`; for remote clients configure an HTTPS endpoint/reverse proxy according to `MEDIA-LIBRARY.md`.
- Place a CustomMusic computer, a record player, one empty CustomMusic disc in slot 0 of the record player, speakers, and audio cables that actually connect the computer/player/speakers. Turn the computer on.
- For the wireless check, attach an existing wireless transmitter/receiver or paired headphones to the same audio network.
- Ensure the MP3 is a genuine supported MPEG Layer III stream, at most 64 MiB. Use a short, freely licensed sample first.

## End-to-end cases

1. **Import:** On client A open Computer → Files; import an MP3. It should remain only on A's client disk and not appear for client B.
2. **Publish:** Select the MP3 and click Publish. Wait for success. In My Publications a musical-note MP3 entry should be shown. Closing and reopening the computer retains the publication.
3. **Publish and play:** With an empty disc in the selected, audio-cable-connected record player, click Publish & Play for a second MP3. The record player should start with the MP3 title and duration; both A and B should hear it at nearby speakers. Compare song position and bass/volume controls. **This test is not confirmed in an actual Minecraft client yet.**
4. **Play existing:** Select an already-published MP3 from My Publications; choose the connected record player via the left/right arrows, click Play on speakers. Use a blank disc (or one already associated with that exact publication); an unrelated recorded disc must not be silently overwritten.
5. **Wrong network / missing disc:** Disconnect the audio cable and retry; then insert a recorded disc not associated with that publication. Both cases must fail with a visible error and leave the other disc intact.
6. **No video confusion:** Verify that MP3 titles do not appear in the TV video catalog. Existing MP4/WebM playback should still work.
7. **Headphones:** Wear paired headphones and verify the currently playing track is heard privately, with independent volume. Remove headphones and confirm the sound stops. Test outside the *client's* source chunk while the server source chunk stays loaded.
8. **Unpublish while playing:** Author A unpublishes the MP3. The linked player stops, the publication disappears, and fresh MP3 download requests are no longer served. Check clients B and C (including one that joins late). Previously cached copies may persist on clients: removing published content does not delete a user's private local audio cache.
9. **Unloaded player:** Unpublish the MP3 while a record player chunk is unloaded by the server, reload the chunk and try Play. The published disc should not restart the removed track.
10. **Restart & simultaneous upload:** Restart the dedicated server and verify surviving MP3 metadata and previous videos. Two players publishing simultaneously must not mix titles, files, or permissions. Try uploading malformed MP3 and a >64 MiB file.
11. **Regression:** Alt+Tab and GUI close, browser tabs, projector, television, radio, other players' discs, save/reload world, dedicated server shutdown, and memory usage.

## Observability

- Memory: compare the Java heap and direct memory before/after 10 repeated MP3 uploads, playback starts/stops, and deletion.
- Network: MP3 downloading still uses the existing bounded CustomMusic track chunk protocol (24 KiB packets) with a local client cache. It is **not** a new continuous PCM stream. Check throughput with multiple fresh clients; this is a performance limitation, not a guarantee of zero traffic.
- If a test fails, capture `latest.log` from server and both clients, the selected record player's block coordinates, and the UI action.

## Verification boundary

Standalone HTTP tests verify publishing/metadata/ACL on the Java side. Minecraft registration, server audio-cable routing, speaker synchronization and GUI action types are not confirmed until the NeoForge Gradle build and two real clients run.
