# CustomMusic Desktop Presentation — Phase 4

## New data path

DesktopLocalCapture samples 512×288 at up to two frames/sec, **only after the player explicitly clicks “Broadcast live screen”** while the presentation is enabled. `DesktopRelayClient` JPEG-encodes off-thread, then sends framed JPEG over a separate TCP port to `DesktopRelayServer`. The server forwards to individual authenticated viewers, keeping **one queued frame per viewer**. NeoForge play packets carry only permission requests and short-lived, one-use connection tokens, **never JPEG bytes**. Each viewer decodes off-thread and uploads a temporary client GPU texture for connected TVs/projectors. Normal shared video takes priority over desktop preview.

## Privacy and deployment

- Local Preview is not the same as Broadcast. Local Preview never sends pixels.
- Broadcast is a separate explicit opt-in. It **shares everything visible in the computer GUI**, potentially including private browser tabs, forms and passwords; avoid broadcasting sensitive content. Closing the GUI or switching off presentation stops capture. The last frame expires after 6 seconds.
- TCP listener defaults to `127.0.0.1:25567`: only players on the same machine can receive these TCP images. This is deliberate, not a promise of cross-computer play by default.
- For *trusted LAN/VPN only*, dedicated server launch requires **both** `-Dcustommusic.desktop.bind=0.0.0.0` and `-Dcustommusic.desktop.allowInsecureRemote=true` (plus optional `-Dcustommusic.desktop.port=25567`). Open that TCP port only to trusted LAN/VPN peers. The transport is **not encrypted**; **never expose this port publicly**. A future version needs TLS or a WebRTC relay for safe internet use.
- Joining players automatically observe connected, active displays; only authorized nearby viewers get a token. Server validates actual player/menu, computer state, display linkage, viewer proximity, and revokes socket when a player loses permission. Tokens last at most 12 seconds and are one-use.
- No audio is transmitted with live desktop pixels; existing music/video playback paths remain separate. If the computer GUI is closed, broadcasting stops even though the lower-bandwidth desktop layout/presentation metadata can remain visible.

## Automated checks that do not require Minecraft

```sh
mkdir -p /tmp/cm-desktop
javac -d /tmp/cm-desktop src/main/java/ru/custommusic/DesktopFrameCodec.java src/main/java/ru/custommusic/desktop/DesktopRelayServer.java tools/DesktopRelaySmoke.java
java -cp /tmp/cm-desktop DesktopRelaySmoke
javac -d /tmp/cm-desktop tools/JavaSyntaxScan.java
java -cp /tmp/cm-desktop JavaSyntaxScan
```

## Mandatory real Minecraft manual tests

1. Run `./gradlew clean test build` with Java 21 and dependencies available. The current sandbox cannot download Gradle 9.2.1.
2. Start a dedicated server with trusted-LAN configuration if using **two physical PCs**; add firewall rule scoped to VPN/LAN for TCP 25567. Use the identical CustomMusic build on both clients.
3. Player A: computer + media cable + connected television and projector. Start presentation, open a browser (test nonsensitive website), click **Broadcast live screen**. Confirm red/visible LIVE status and two frames/sec on B's TV and C's projector. Check all browsers closed without a black screen from another stream.
4. Player B moves out of range or logs out: B must lose stream within a second on server, client texture evicted within 6 seconds. A and C must continue watching.
5. Player C joins after A started: C should receive the current live image on the next frame after handshake. No local computer GUI should be necessary for C.
6. Two independent computers broadcasting different pages should not cross-contaminate displays or textures. Shared MP4/HLS video should still take priority over desktop broadcast.
7. Player A closes GUI, stops presentation, or switches the computer off: image must stop and GPU textures expire. Reopen and begin a *new* opt-in broadcast; it must not restart automatically.
8. Test unauthorized viewer, false computer UUID, forged display UUID, a disconnected media cable, expired token, and 25+ subscribers: reject/limit and never leak picture to unauthorized viewer.
9. Monitor memory (RAM and native), VRAM, and network use for at least 30 min with two viewers; test repeated Alt+Tab, changing fullscreen, dimension change, and client disconnect/reconnect. Verify that audio and mouse capture still work.

## Known limitations

The snapshot is constrained to 512×288 at 2 fps; it is for shared GUI demonstrations rather than smooth full-motion video. Transport is separate unencrypted TCP, default loopback; remote sharing requires trusted-network configuration. Complete Gradle compile, MCEF compatibility, GPU readback, dedicated-server/2-PC testing, audio and TLS/WebRTC integration **remain unverified**. No promise of production-ready secure streaming is made.
