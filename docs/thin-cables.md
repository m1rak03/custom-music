# Thin audio and media cable

Place an audio or media cable normally for a single segment. To lay a straight run, hold a stack of that cable in your main hand. Aim at a block face and press **Lay cable** (default **G**). The adjacent empty cell is the start. Aim at another face on the same axis and press again: the action bar shows the count and the two coordinates. Press the same key on the same face once more to place the run. Aim into empty space and press to cancel; a selection also expires after 30 seconds.

At most 16 cells are considered, and all must also be loaded, clear, within ordinary interaction reach and available to that player. Survival uses the stack in the main hand; creative does not consume items. There is no diagonal placement, overwriting other blocks, or remote chunk loading. If a placement callback rejects a later segment, earlier successful segments stay and only those count. There is no new cable recipe or migration.

Both existing cable types have 2/16-wide arms and a 3/16-wide junction. The collision/selection shapes match the model in each direction. The dark sheath has a single fine tracer: muted copper for audio, muted teal for media. Existing cable IDs, connection properties, original PNGs, drops and graph rules are unchanged. The two new material atlases are reproducible with `python3 art/generate-cable-sheaths.py`.
