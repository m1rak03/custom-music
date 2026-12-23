# Desktop Presentation — Phase 3 (local pixel-capture prototype)

## Scope and known limit

This phase captures actual pixels of the Minecraft computer GUI on the **same client only**. It does **not** transmit frames to another player or to Selkies, nor does it provide continuous casting after the GUI closes. The earlier public window-layout metadata and shared-browser presentation remain available.

## Manual tests in Minecraft 1.21.1 NeoForge

1. Start a local world. Connect a computer and a monitor, plus a projector if available, using the existing cable system. Turn both on.
2. Open the computer. Press the existing **Start presentation** button. Find **Local preview: ON** in the top bar (only visible at GUI widths >=490). It is an *explicit* capture opt-in, not the existing public presentation button.
3. Open a browser or music app and change its visual contents. Verify the desktop is captured at most twice per second. Check the local connected display: when rendering is possible it should show the real GUI pixels, aspect-correct, without overwriting an active shared film.
4. Close the GUI; the last captured frame is allowed locally for at most 3 s and must then disappear. The public metadata presentation should still be available; no background pixel capture occurs.
5. Re-open, enable local preview, then click **Stop presentation**. Verify the cached screenshot is immediately released. Repeat with **Shut down**.
6. Leave the world, join another world, log out, change dimension; verify no old desktop screenshot leaks into another world. Use F3 to monitor FPS and compare GPU memory over 10 minutes and 100 GUI open/close cycles.
7. Repeat on a narrow window: the preview control may be hidden under width 490, but normal controls and the browser must remain functional. Check Alt+Tab, fullscreen changes, screenshots and screen resizing.
8. Check both orientations for monitor and projector. Source resolution is 512×288 (16:9); verify colors, UV direction (no horizontal mirror, vertical inversion) and image fit on each surface.
9. Connect two actual clients. The other player must **not** receive the local capture: Phase 3 has no frame transport. The server may still share non-sensitive window layout metadata. This is a privacy invariant, not a shared-picture success test.
10. Keep the film running on a shared display while opening/closing the local preview. Film must take priority and not be replaced by a screenshot.

## Missing for true shared desktop

A standalone authenticated, opt-in media transport for JPEG/WebP/AV1 frames, viewer authorization and revocation, server-side bounded queues, producer reconnect, asynchronous encode/decode and client GPU upload. Never send frames via existing block-entity update tags or high-frequency Minecraft packets. An external Selkies worker already supports **shared browser**, not raw local desktop capture.

## Build / tests

With Java 21 and a connected environment:

```powershell
.\gradlew.bat clean test build
```

Run `DesktopFrameCodecTest` and game regression tests after dependencies load. A successful JAR compilation does not validate capture timing, renderer orientation or multiplayer behavior; all require an actual Minecraft client.
