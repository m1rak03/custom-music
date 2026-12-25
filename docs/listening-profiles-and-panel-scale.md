# Local listening profiles and device panel scale

## Try a listening profile

1. On a powered multimedia computer, open the wired network map, device groups, then **Listening zones**. Select a group with visible speakers and explicitly focus it. Focus does not switch the source or start playback.
2. Set the fade duration and other-zone volume. In **Acoustic profiles**, choose a preset or adjust three custom bands. Open **Saved listening profiles**.
3. Enter a unique name and choose **Save** to snapshot the current client settings. Select a saved name to inspect its actual values. **Rename** only changes its label. **Delete** requires a separate confirmation; Escape cancels.
4. **Preview in focused zone** temporarily uses those values for existing local voices. Stop preview, change selection, refresh, leave the panel or change worlds to discard it. It is unavailable without an explicitly focused, currently visible group. **Apply** writes the chosen local preferences; **Reset** restores the original listening settings without deleting saved profiles.
5. The fixed client file `config/custommusic-zone-profiles.json` holds at most 16 names (32 Unicode code points each), fade (100–2000 ms), other-zone gain (0–100%), preset and three custom offsets (−6…+6 dB). No network requests are required to read/write the book. There are no device identifiers, source URLs, routes, world coordinates, player IDs or media in its schema. A damaged or externally modified book is not silently replaced.

## Device panels

The 1.0.0 candidate covers all 15 registered mod menus through shared, own or delegated scaling. Set the local requested scale (100–200%) in computer **Settings → UI scale** (or Ctrl+F10); Apply saves it, Cancel discards the preview. Logical viewports fit smaller windows. Coverage includes the wired map, diagnostic wizard, engineering and music inventories, computer desktop, laptop, pocket remote, scheduler, locator, console, existing audio/video/wireless equipment and server storage. Mod-owned browser controls (including personal, expanded, laptop, guest and web-control windows) scale with normalized input; external webpages, DOM and browser/media automation are not changed. Vanilla slots, other mods, global Minecraft GUI settings and GPU/world projection are not transformed.

Tab/Shift+Tab and Enter focus/activate a unique visible control; selecting a storage row alone never starts a file. F6/Tab can return to mod-owned controls as documented; on a console, Tab moves focus to the menu and F6 or clicking the game surface restores game controls. Geometric/inverse-input and native server checks do not replace manual dragging, GPU rendering, screen reader or physical multi-client testing.

## Verification scope

Pure Java tests exercise storage safety, stale changes, confirmation, cancellation, real numeric gain ramps, row hit gaps and fit geometry. Native client input, narrator, tooltips, real framebuffer rendering and audio device output still require a game client. No recording, stream or live station is required for these checks.
