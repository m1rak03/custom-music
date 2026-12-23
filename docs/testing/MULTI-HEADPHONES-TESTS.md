# CustomMusic 1.22.0 — multi-headset follow-up

## Scope

One loaded, cabled wireless transmitter can now pair up to eight headset IDs. Existing
worlds with only `HeadphonesId` are read and migrated to the ordered `HeadphonesIds`
list without resetting the primary pairing. New saves also keep the legacy first ID.
No additional file sharing or private browser access is granted.

## Manual testing (2–4 separate Minecraft clients on same server)

1. Build and install the same JAR on the server and every client. Back up the world.
2. Place a music player, cable and wireless transmitter with enough loaded chunks;
   load a track. Give Alice, Bob and Charlie distinct headphone items and equip
   them in **head slots**. Note their IDs in the H screens.
3. In the transmitter screen, paste Alice's UUID and Pair. Paste Bob's and Pair,
   then Charlie's. Verify the counter, Next headset and Unpair controls.
4. Start the player. All three should hear the same source, privately. A spectator
   with no paired headphones must not receive wireless personal audio.
5. Alice sets headset volume to 20%, Bob to 80%. Add a nearby loudspeaker and
   verify it does not change their *relative headset volume*.
6. Remove Alice's headset: only Alice's playback must stop; the others continue.
   Put it back on and confirm recovery. Unpair Bob at the transmitter: Bob stops
   and Alice/Charlie continue.
7. Move clients within the transmitter's set range; check for unexpected starts,
   restarts, silent gaps. Test overlap of two transmitters broadcasting the same
   source. Test range edges and chunk unload/reload separately.
8. Save/quit/restart world. Verify all remaining UUIDs and the cabled source route.
   Also load an **old world** with one paired headset (legacy `HeadphonesId`).
9. Pair eight distinct IDs, verify the ninth is refused without disconnecting the
   previous eight. Unpair one and verify an empty slot becomes available.
10. Test MP3, discs and radio separately, plus unrelated computer/TV audio.

## Known limits / acceptance

- Automatic listening still requires transmitter and source block entities **loaded
  on each listening client**, and an in-range valid server route. This patch does
  not stream a distant/unloaded source's metadata or audio to the client.
- Normal Minecraft master/records audio settings still apply to headset sounds.
- A headset's local MP3 file mode is separate from the transmitter's audio.
- This has not been verified in a running Minecraft instance or in multiplayer.
