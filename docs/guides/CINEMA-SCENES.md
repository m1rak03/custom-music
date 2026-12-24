# Cinema controller: reusable scenes

Open the controller and choose **Scenes**. Four numbered slots are shared on this block; clicking a slot previews it. The displayed screen and source computer coordinates are offsets from this controller. **Save** records its bound screen/projector, the computer currently routed into it, screen brightness/aspect and the idle/show redstone levels. To overwrite or delete an occupied slot, confirm first. Save captures the setup you previewed: if another player changes the slot or the setup, select the slot again.

**Stage** reapplies the saved screen, authorised source computer and visual/light settings. It does not turn a screen on, change its media or playlist, seek, or press Play. Use the ordinary **Start** button separately. A scene does not store a URL or movie. Source selection takes effect with the normal wired network update.

A scene is available only on a powered, loaded source computer and a currently connected, accessible display within normal settings reach. A screen with active playback cannot be restaged. A broken, replaced, out-of-scope or unloaded device, stale menu, expired preview or changed slot is rejected without partially applying a scene. Placement identity and dimension are checked against a bounded visible wired view. The bank persists with the controller in its world; it is not exported in a portable block or sent in tracking updates. A future/damaged bank is preserved without edits.

## Optional gradual lighting

The main controller screen has a **Gradual lighting** toggle. It is off by default: existing installations keep their immediate light levels. Enable it while idle. Start then moves the controller's own redstone output toward the show setting by at most two strength levels every ten game ticks. Redstone-powered cinema lamps react to the actual signal. Stop, a stopped video or a disconnected device starts the return to the pre-show signal. Choosing a different idle level explicitly changes that return target.

If another system overrides the controller output during the transition, the controller leaves the new signal alone instead of restoring a stale value. The option cannot be toggled during a show or return. Scene capture and staging are unavailable until the transition finishes. The transition stays with the placed controller on world save, but a moved or replaced controller cannot resume another placement's transition.

## One-shot show schedule and the waiting screen

Bind a connected display or projector and its powered computer first. Open **Show schedule**, select **06:00, 12:00, 18:00, or 00:00** and confirm. These are the next occurrences in Minecraft world time, not hours on your real clock. Sleep or a day-time jump can bring a cue due; a frozen world clock pauses its countdown. Only the controller owner can manage a schedule on an owned block. On an unowned block the player who arms it manages it.

The controller remembers exactly one event across world saves. While it is waiting, the linked physical display or projection shows the time left on the world clock. At the scheduled time it changes to **ready** once. This is a cue for a real operator, never an automatic play/seek, browser launch, or file/URL read. Acknowledge it, then use the normal Start control separately if you want playback. **Cancel** and the normal Stop control discard the cue without stopping someone else's media.

The public waiting card contains no source, player ID or controller coordinates. Its short lease is renewed only while the owner/operator is nearby, still authorized and connected to the original screen/source placements. If the operator leaves or a route disappears the screen clears, but the controller retains its schedule until acknowledged or cancelled. One screen shows at most one controller's waiting card. A moved/replaced device cannot inherit it.

## Optional tickets and delegated hosts

The Cinema controller is collaborative by default. Its owner can open **Tickets** and explicitly enable **Restrict console**. A nearby player can request a personal, fictional in-game ticket in the same menu; the request shows a short code. Tell the owner that code in the game. The owner can browse requests and grant Guest or Host, or reject/revoke an entry. The applicant collects the approved paper ticket into their ordinary inventory. No sale, currency, cost or external service is involved.

A Guest can inspect controller scene previews but cannot command the devices. A Host with a current ticket can start or stop a show through the usual validation, change cinema light settings and stage an existing scene. A Host cannot bind a different screen, edit/delete scene presets, manage tickets, or change the owner's schedule. The owner retains those functions. Other players may open the request screen but cannot operate the restricted controller.

A ticket is tied to the original player's world-side admission record and controller placement. Moving, copying or giving someone the paper is not a way to transfer access. The owner can revoke any entry; a revoked ticket immediately loses its authority even in an already-open menu. Turning restrictions off discards the admission book, restores legacy collaboration and invalidates all earlier tickets for any future restricted mode. The admission book supports up to 16 current requests/grants. Inventory space is required for collection; a lost valid paper can be collected again.

This is an optional *controller console* restriction, not a viewing/room-entry security system. A separately accessible PC, direct display interface or world public projection remains governed by its own existing collaborative policy. Public screens are not hidden and no unrelated Minecraft device permission is changed.

## Multiple synchronized screens

The owner can bind a main display/projector and choose **Mirrors** on the cinema controller. Configure an already permitted registered **local library** item on the main device first; no arbitrary URL or unverified storage reference is mirrored. The wired computer and screens must belong to this owner, be powered/loading normally and be close enough to operate. Link picks up to three idle, eligible screens on the same computer; confirm before making the link.

The mirror screens follow the main screen's existing server-side session ID, playhead and mode. Only the main device supplies audio; secondary video surfaces are always muted. This is synchronized server timeline metadata; independently rendering surfaces may buffer or decode at different times. If you use wired speakers, point them to the main display. Nothing is automatically played by enabling mirrors.

Each viewer still needs the local library's ordinary access permission. Links do not copy the source file, queue or credentials into another device. They are temporary and tied to the exact session, loaded controller/PC/display identities and cable path. A new source/session, lost wire, replaced endpoint, changed ownership, screen power or revoked permission ends the affected mirrors. Unlink explicitly, or after a restart/placement change enable again. A file must be intentionally selected and authorized in the existing local media library.

## Personal local subtitles

Open the existing shared-video controls for the display or projector and select **Subtitles**. With a currently authorized video session, choose a local UTF-8 `.srt` or `.vtt` file yourself. Captions are personal to this client, not sent to the server, other players, a browser service or another screen. Nothing looks up or downloads subtitles. An imported track is associated with the selected loaded display placement and authorized session, not the filename. The current server-derived playhead decides which text is visible; Pause and Seek work on that same clock. You can switch captions on/off, choose 80/100/125% size, choose top or bottom position, or remove the track. The actual fitted video image is overlaid with literal Minecraft text.

A changed session/source, lost watch, changed world/connection, removed/reloaded display or changed placement clears the local track. Selecting files cannot start or change video. One local subtitle track is held in memory at a time, up to 1 MiB and 2048 cues (up to four text lines per cue); common SRT and WebVTT timestamp syntax is supported. Overlapping cues use the most recently started active cue. VTT styling/regions and HTML tags/unsafe control characters are not rendered as markup. The client does not transfer subtitle text or store its path in world data. Very long text is wrapped to the available display width; at most six visual lines are drawn at once.
