# Local listening profiles and device panel scale

## Try a listening profile

1. On a powered multimedia computer, open the wired network map, device groups, then **Listening zones**. Select a group with visible speakers and explicitly focus it. Focus does not switch the source or start playback.
2. Set the fade duration and other-zone volume. In **Acoustic profiles**, choose a preset or adjust three custom bands. Open **Saved listening profiles**.
3. Enter a unique name and choose **Save** to snapshot the current client settings. Select a saved name to inspect its actual values. **Rename** only changes its label. **Delete** requires a separate confirmation; Escape cancels.
4. **Preview in focused zone** temporarily uses those values for existing local voices. Stop preview, change selection, refresh, leave the panel or change worlds to discard it. It is unavailable without an explicitly focused, currently visible group. **Apply** writes the chosen local preferences; **Reset** restores the original listening settings without deleting saved profiles.
5. The fixed client file `config/custommusic-zone-profiles.json` holds at most 16 names (32 Unicode code points each), fade (100–2000 ms), other-zone gain (0–100%), preset and three custom offsets (−6…+6 dB). No network requests are required to read/write the book. There are no device identifiers, source URLs, routes, world coordinates, player IDs or media in its schema. A damaged or externally modified book is not silently replaced.

## Device panels

The existing local UI scale now also applies to the wired network map and its diagnostic wizard, speaker including cable probe, display, projector, cinema controller, both wireless controls and the server storage panel. Minimum layouts fit small viewports. Slot inventories, browser surfaces, GPU projection and the operating-system desktop are not transformed. Storage row selection with Up/Down (Ctrl+Up/Down while a button has focus) does not issue playback commands. Tab and Enter operate focused buttons; selecting a row alone never starts a file.

## Verification scope

Pure Java tests exercise storage safety, stale changes, confirmation, cancellation, real numeric gain ramps, row hit gaps and fit geometry. Native client input, narrator, tooltips, real framebuffer rendering and audio device output still require a game client. No recording, stream or live station is required for these checks.
