# CustomMusic 1.22.0 — portrait (9:16) video hotfix

## Scope

- Works with the existing video decoding architecture; does not change server packets, permissions or stored movie positions.
- Adds `9:16` as an optional display/projector aspect mode. `Auto` continues to fit the decoded video’s actual `videoWidth / videoHeight` (including portrait media).
- Adds `9:16` to the computer’s local video player aspect selector and removes stage aspect sizing that could disturb the player flex layout.
- Preserves aspect mode 4 through world saves. Existing values 0–3 are unchanged.

## Manual tests (Minecraft client + Chromium/MCEF required)

1. In Computer > Video select a **local 1080x1920 MP4 (H.264/AAC)**. Check the whole vertical frame is visible; no cropping, stretching or black video on the computer. `Auto` is the recommended setting.
2. Connect a wide TV to the computer. The entire image should appear upright, surrounded by black bars on its sides (pillarboxing). Try `Auto` and `9:16`.
3. Connect a projector and a 6x4 screen; repeat the portrait movie. The entire frame should fit the screen. Check brightness, focus, 25–200% zoom and offset clipping.
4. Restart world and verify display/projector 9:16 choices persist.
5. In shared URL playback, use a compatible public direct portrait MP4; connect two clients to the same server. Both must render 9:16 without distortion and maintain the shared playhead. The clients download/decode media separately.
6. Switch portrait -> landscape -> portrait without reopening the player. Confirm the current video aspect changes with metadata.
7. Re-test 16:9, 21:9 and 4:3 media and the original fit modes for regressions.

Unsupported codecs, site access restrictions, DRM and browser playback limitations are not fixed by an aspect-ratio change.

## Automated checks

- `VideoFitTest` checks 9:16 video across 5 aspect modes and several display shapes.
- `ProjectionLayoutTest` checks portrait projector sizing, source UV range and zoom clipping.
- `DisplayGameTests` / `PortraitVideoGameTests` check world persistence of aspect value 4.
- These JUnit/GameTest tests require the actual Gradle/NeoForge environment to run.
