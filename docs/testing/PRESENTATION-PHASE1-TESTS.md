# CustomMusic desktop presentation — phase 1

## What this patch provides

- Server-owned, opt-in presentation mode, saved in the computer block entity.
- The public application selection (browser, music, connected devices, video, settings) follows the frontmost desktop window.
- Connected monitors and projectors show existing **shared browser** content for the Browser app (requires configured shared-browser worker).
- Music and Devices show **server-side metadata**, not a pixel capture. Settings never exports its private text fields.
- Shared films on displays take precedence over the computer presentation.
- Powering off stops presentation. Closing the GUI does not stop it.
- No transfer of personal Chromium tabs, local MP3 contents, passwords, or desktop frames.

## Multiplayer manual tests — required

1. On a dedicated server with two clients, connect computer + display + projector with media cables.
2. In computer GUI press Share desktop, then select Music. Confirm both clients see same application title/track and play/pause indicators on monitor and projector.
3. Select Devices and confirm counts update when cables/devices change; close GUI and confirm presentation remains visible.
4. Select Browser: on a server configured with its shared browser worker, open Shared Browser and navigate. Confirm the two clients see the **guest** browser; personal browser tabs must NOT be mirrored.
5. Start a shared film on the display. Confirm it supersedes the presentation and returns correctly after stopping shared video.
6. Switch computer off, unload/reload chunks, rejoin, restart server. Confirm state is consistent and no stale private data is exposed.
7. Test two computers with independent presentation choices.
8. Inspect Java heap/native CEF use after 100 toggles and 100 app switches; confirm no accumulating video sessions.

## Not implemented yet

- Accurate pixel-by-pixel cast of the personal desktop, including arbitrary local Chromium tabs or apps.
- Transport for video frames across machines. Any future implementation must use an authenticated streaming service, not large ordinary Minecraft packets.
- Arbitrary Minecraft game capture or OS screen capture (not requested).

Keep this phase as an opt-in, low-bandwidth presentation mode rather than advertising it as complete desktop capture.
