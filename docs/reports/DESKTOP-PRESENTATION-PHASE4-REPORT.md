# CustomMusic 1.22.0 — Desktop Presentation Phase 4 (source changes)

## What was actually implemented

- **Separate TCP media transport** (`DesktopRelayServer`, port 25567 by default). The vanilla/NeoForge play channel transfers only short, one-use connection tickets and permission requests, not JPEG frames.
- **Explicit user action** to publish full GUI pixels, distinct from local preview and the low-bandwidth presentation layout. Closing GUI/turning off presentation stops broadcasting; it never starts silently.
- Capture at 512 × 288 / max 2 fps, JPEG compression on a background thread, decode on a background thread, client-owned dynamic GPU texture with expiry.
- **Server authorization** for publisher (real ComputerMenu, powered presenting computer) and watcher (live, connected TV/projector, close enough, matching computer UUID, viewing permission), checked regularly; revoke on disconnect.
- **Multiple independent viewers** and computer-specific streams. Server queues at most one unsent frame per watcher, bounds connection count and sizes, and rejects invalid/expired tickets.
- Existing movie playback retains precedence over desktop capture. No special background audio capture.
- 21 localization bundles updated with an explicit broadcasting action and connection status.

## Configuration and security

The server binds `127.0.0.1:25567` by default. This **works for same-machine smoke testing**, not remote PCs. For a private LAN/VPN-only dedicated server, the operator may opt into **unencrypted** non-loopback traffic using:

```
-Dcustommusic.desktop.bind=0.0.0.0
-Dcustommusic.desktop.allowInsecureRemote=true
-Dcustommusic.desktop.port=25567
```

Only open TCP 25567 to **trusted peers** and never publish it openly on the internet. JPEG pixels are not encrypted by this implementation. A TLS/WebRTC setup remains the recommended future step for internet deployment. Presentation metadata can persist after GUI close, but real pixel broadcast intentionally stops on GUI close. Do not show passwords or private pages while broadcasting.

## Source files (new/changed)

- `src/main/java/ru/custommusic/desktop/DesktopRelayServer.java` — bounded, authorized TCP relay
- `src/main/java/ru/custommusic/DesktopRelayNetwork.java` — in-game authorization requests and one-use ticket delivery
- `src/main/java/ru/custommusic/client/DesktopRelayClient.java` — socket lifecycle, JPEG codec, viewer texture cache
- `src/main/java/ru/custommusic/client/DesktopLocalCapture.java` — explicit broadcast opt-in, frame submission
- `src/main/java/ru/custommusic/client/DisplayRenderer.java` and `ProjectionScreenRenderer.java` — viewer texture drawing
- `src/main/java/ru/custommusic/client/ComputerScreen.java` — separate broadcast button/status
- `src/main/java/ru/custommusic/client/ClientSetup.java`, `src/main/java/ru/custommusic/CustomMusic.java` — registrations
- `src/main/java/ru/custommusic/DesktopFrameCodec.java` — clarified codec documentation
- 21 language files — new broadcast / connection-status strings
- `tools/DesktopRelaySmoke.java`, `tools/JavaSyntaxScan.java`, `src/test/java/ru/custommusic/DesktopRelayServerTest.java` — standalone and JUnit checks
- `DESKTOP-PRESENTATION-PHASE4-TESTS.md` — real client regression plan

## Checks actually executed

- JDK 21 compiled `DesktopRelayServer`, `DesktopFrameCodec`, and `DesktopRelaySmoke`.
- End-to-end local TCP smoke passed: one publisher -> **two separate viewer sockets** receive the identical JPEG; revoked watcher disconnected; unknown ticket denied.
- JDK compiler parsed **211 Java files** with zero syntax errors (parse only, not type resolution).
- 21 localization JSON files parse, all have same key set.
- `./gradlew --offline test` **FAILED before compilation**: wrapper cannot resolve `services.gradle.org` to download Gradle 9.2.1 (`UnknownHostException`). No full Minecraft/NeoForge compile or physical two-client test is claimed.

## Unverified risks and limitations

- Specific NeoForge 1.21.1 callback compatibility and MCEF GUI/GPU behavior must be tested after Gradle build.
- Dedicated server needs trusted LAN/VPN TCP configuration and firewall rules; public internet transport is not secure due to missing TLS.
- Full desktop video is deliberately only 2 FPS (not high-frame-rate film); shared YouTube/video playback should use the existing video path.
- This channel transports **pixels, not sound**. Existing independent audio remains separate.
- GUI must remain open to capture live frames. Closing GUI halts frames to protect personal content; server presentation layout may continue.
- 2-4 players, new late viewers, changing dimension, Alt+Tab, login state, browser focus, projector orientation and resource cleanup must still be exercised in running Minecraft.

No finished JAR is supplied; this is source work pending full compilation and regression testing.
