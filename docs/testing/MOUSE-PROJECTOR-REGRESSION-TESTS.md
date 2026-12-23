# CustomMusic 1.22.0 — Mouse & Projector Regression Hotfix

Based on the compiled `buildfix-02` source project. Changes are limited to the CEF input-focus lifecycle and selection of the connected computer video output.

## Fixed paths

- `BrowserScreen.setBrowserVisible(false)` no longer leaves a focused Chromium input surface behind when the native visibility has not changed; a detached embedded browser can explicitly relinquish focus.
- `VideoSessions.detach` drops keyboard/mouse focus without destroying the still-playing native video session.
- `ComputerScreen.removed` arms a limited `MouseCaptureGuard` when returning from the computer UI. It only attempts Minecraft's normal cursor capture when the world is in focus, no GUI is open, and a loss/return transition occurred; never unconditionally every tick. Max three attempts, at least two seconds apart. The guard is removed when there are no active native surfaces after a minute.
- `VideoSessions.forDisplay` no longer suppresses the built-in VIDEO application merely because it is also the active desktop presentation. It prioritizes the local video player above a shared browser **on the same client**; shared video sessions remain authoritative when explicitly configured.

## Build

Run from the directory containing `gradlew.bat`:

```powershell
.\gradlew.bat clean test build
```

Do not install the new JAR unless this succeeds. Compile success alone does not prove the graphical behavior.

## In-game manual checks

1. Open an existing world with a powered computer, media cable, projector and a valid projection surface. In the projector UI confirm the route is `connected` and optical status `ready`.
2. Open **Video** on the computer, start a supported video and verify that it is shown on the projection screen **on the same client**. Repeat with shared browser enabled. Close the computer GUI, walk away, and return.
3. Start an explicitly shared video on the projector from its video control. Verify its stream continues to take priority over local desktop preview, including with two clients connected to the same server.
4. Open computer → Browser → click the website → exit by ESC. In ordinary gameplay the mouse should control the camera. Repeat with a minimized browser, with video playing, with Alt+Tab and with fullscreen toggle. GUI screens should still show a free cursor.
5. Stay in gameplay with a hidden browser for longer than a minute and watch for unprompted cursor release. If a release repeats, attach `logs/latest.log` and the sequence that triggers it.
6. Verify that changing the desktop to Music/Files shows the intended presentation, not stale video. Reopen Video and confirm correct priority.
7. For **other players**, use a configured shared video session or authorized shared browser: a private local video window is **not** automatically broadcast to everyone.

## Known limitations

- This patch cannot conclusively identify native CEF/GLFW callbacks without an in-game reproduction or debugger; the mouse repair is deliberately bounded, not a permanent per-tick workaround.
- Projection surfaces still require a valid optical path and the projector block to be loaded on the client. If the projector status is not `ready`, check its facing, distance, obstacles, and media cable source.
- Only a Windows Minecraft 1.21.1 + NeoForge + MCEF test can confirm the runtime result. No complete Gradle build was possible in the current sandbox because the Gradle distribution cannot be downloaded.
