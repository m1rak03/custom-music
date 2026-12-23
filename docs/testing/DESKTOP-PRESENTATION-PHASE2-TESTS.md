# CustomMusic 1.22.0 — Desktop Presentation phase 2 tests

This release transmits only the *public window layout* (application ID, normalized geometry, z-order, minimized flag); it is **not** a pixel-perfect screen cast. It contains no personal browser URLs, tabs, page pixels, text input, or local file contents. Browser playback on displays remains the existing shared guest browser, requiring the separate Selkies worker.

## Build (Java 21, Internet required for first Gradle fetch)

`./gradlew test build`

Run the NeoForge GameTests as configured in `build.gradle`. Confirm the new `DesktopLayoutTest` unit tests and `DisplayGameTests.presentationSurvivesGuiAndClearsOnDisconnect` run successfully before claiming this feature works.

## Two-client manual test (same server)

1. Place a powered computer, media cable, monitor, projector, and a compatible projection screen. Verify routes are connected and projector points to the projection screen.
2. A opens the computer, chooses **Share desktop**, then opens Music, Devices and Settings as separate windows. B stays near the monitor. B should see the public arrangement of windows when the active app is not Browser.
3. A drags, resizes, brings a window to front, minimizes and restores windows. Allow ~0.25 seconds after each move. B should observe matching geometry and taskbar state; the server should not receive images/URLs/files.
4. A closes the computer GUI without switching off the computer. B should continue to see the most recently published layout.
5. A switches to a personal Chromium tab and enters a private URL. B must **not** see the personal address bar or page contents. If Browser is the active presentation app, B may see the separate *shared guest browser* stream where configured; this is not A's personal tab.
6. Start a shared film on the monitor. Its video must take priority over the layout. Stop the film and confirm presentation can resume.
7. Break the media cable. Presentation and stale layout must clear. Reconnect and confirm the current state is restored.
8. Switch off the computer. Every connected display must clear presentation; the next power-on should not silently restart a screen share.
9. Restart server during presentation. The last published public geometry should be restored only while the saved sharing flag remains enabled. Recheck privacy and shared film priority.
10. Leave the computer's source chunk on B while B remains close to the display (if geometry allows). Display block entity metadata should still contain the last public layout; remote *browser video* needs its own viewer lease.
11. Repeat with 3–4 clients, more than one computer, and varying display aspect ratios. Inspect for visual clipping and packet spam.

## Known limitations

- This phase shows a synchronized **visual desktop layout**, not exact GUI frame pixels, local browser pages or local videos. Full fidelity requires a distinct authenticated encoded streaming transport; no continuous video frames were added to Minecraft packets.
- Unlike the layout, actual remote browser content is driven by the separate shared guest/Selkies browser service. Player-specific personal Chromium sessions remain private.
- Performance, compiler/API compatibility and visual output in Minecraft are unverified until Gradle and in-game runs complete.
