# CustomMusic 1.22.0 — Virtual Files Phase 3 manual tests

This version is **source-only** until built with NeoForge 1.21.1 / Java 21 and tested in Minecraft.

## Preparation
1. Enable the existing media service in `custommusic-media/media-server.json`. On a dedicated server, configure its documented HTTPS endpoint.
2. Launch two **separate** Minecraft clients connected to one server. Each client must use a build containing Phase 3.
3. Build one powered computer and attach two TV/projector blocks using **media cables** (not audio cables). Confirm each display says `connected`.
4. Open the computer's Files app as player A. Import a small licensed/own MP4 or WebM clip and select it.

## Publish and play
1. Choose **Publish & play** with a connected display present. Check that the selected file uploads exactly once and playback begins on the chosen display.
2. Have player B watch from a different client. Verify audio, picture, seek/loop/stop and that reopening the computer does not reset the film.
3. In Files → My publications, select the published video. Cycle through displays and press **Play on screen**. Verify only the selected display changes and other displays keep their existing sessions.
4. Unplug the **media cable** and attempt to play on the disconnected screen. Expect `display` error, with no new session.
5. Try a disconnected/disabled display, a second computer, or an unloaded destination. The server must reject those targets.
6. Start enough films to hit configured `VIDEO_SESSIONS`. New playback should be refused, without disturbing playing sessions.

## Server-side unpublish
1. In **My publications**, select a file and click **Unpublish** twice. The second press confirms destructive deletion.
2. The server list must lose the entry. The server HTTP endpoint must stop serving the file with **existing grants**, not only new grants. New grant requests should be denied.
3. Player B should lose the deleted film (or receive the absent-library error). Other films must remain accessible.
4. Player B must not be able to unpublish player A's file by issuing an altered packet. A player cannot list another user's files via this UI.
5. Restart the server. The removed video must not reappear in the media catalog; other published films must remain.
6. Disconnect while an upload is in progress. Confirm no incomplete published entry and no unbounded temporary-file growth.

## Regression
- Local private MP3 and headphones must still play; **server MP3 publication for speakers is not implemented in Phase 3**.
- Existing TV media library, queue, channels, projectors, shared browser, wireless audio, cursor capture, video aspect ratio, and local files must remain functional.
- Profile sustained playback across at least 15 minutes with 2–4 clients. Check JVM heap, direct/native memory, HTTP worker threads and CEF processes.
- With no media service, UI must show `disabled` instead of falsely announcing success.

## Environment caveat
Only Java parser and standalone HTTP/store tests ran here. The Gradle wrapper cannot fetch Gradle 9.2.1 in this environment, so a real JAR and game verification remain pending.
