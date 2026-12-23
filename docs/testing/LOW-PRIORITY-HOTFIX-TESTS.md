# CustomMusic 1.22.0 — Low-priority multiplayer UX regression tests

These steps are **manual test cases**, not reports of completed Minecraft testing. Both clients and the dedicated server must run matching builds of the modified source, and the server must have network access for Radio Browser.

## Shared loop and global mute

1. Connect two separate Minecraft clients (A and B) to the same server.
2. Connect a computer and a television/projector, set a supported short MP4 URL, press Play.
3. Have A open shared video controls and select **Loop: ON**. Verify B sees the same state, and the video restarts at 0 on completion without advancing the queue.
4. Have B select **Audio: MUTED**. Verify both A and B hear no TV audio, including routed speaker audio; both still see the picture. Toggle audio back ON and verify recovery.
5. Restart the server and load the same world. Verify Loop and Muted state persist.
6. Disable loop and verify the queued second video starts after the first video reaches its known duration. Verify independent screens are unaffected.
7. Confirm an unauthorized/distant player cannot invoke shared control requests and that private library files remain protected.
8. Test auto-pause on distance without disrupting the new loop/mute settings.

## Wireless pairing via discovery

1. Place transmitter and receiver within 12 blocks horizontally and 5 blocks vertically in loaded chunks.
2. Open receiver GUI. Use **nearby** selection to cycle visible transmitters, click **Link**; confirm connected status and audible reception from a connected transmitter.
3. Add a second transmitter, verify selection and no accidental cross-pairing; rename source and reopen receiver.
4. Unlink and confirm silent receiver. Verify the manual UUID paste workflow still works if transmitter is farther away than discovery radius or not loaded.
5. Check the GUI at small UI scale and at 854×480. The screen should not lose buttons.

## International Internet radio paging

1. Open FM radio and choose several countries; verify pages can be advanced or returned, and the query resets to page 1 when country/search changes.
2. Verify the same station remains valid when changing pages and that selecting a new station stops the previous source without leaking decoders.
3. Search by name and with `#genre`, and inspect favorites (must not page through favorite-only results).
4. Test offline/network-failure behavior: descriptive error, no crash or infinite loading.
5. Verify the dial remains a **virtual Internet radio scale**. FM/AM/CB over-the-air reception is NOT implemented by this change. Some catalogue entries may be temporarily inaccessible or unsupported codecs.

## Verification unavailable in this environment

- Complete Gradle/NeoForge `test` and `build` (the Gradle 9.2.1 distribution is unavailable; wrapper download failed).
- Real playback in Minecraft, multiple clients, CEF/native processes, and actual internet streams.
