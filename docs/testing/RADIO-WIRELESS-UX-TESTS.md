# CustomMusic — Radio & Wireless UX follow-up (1.22.0)

## Radio

1. Open internet radio. The country selector starts on **World** for new radio GUI instances.
2. Click country; scroll pages, type country name, select **Spain**. The button must change to España/Spain (depending on language), results should reload.
3. Click genre; select **Jazz**. Search for a station name and verify the catalogue request combines country, genre and name filters.
4. Type `#rock` in search while Jazz is selected. The explicit tag must take precedence, not send two conflicting tag parameters.
5. Change page forward/backward and verify results are not mixed, especially when quickly switching country and genre.
6. Turn off internet, search and confirm an understandable offline message; try **Retry station** after reconnecting. Test an unreachable stream and a stream that uses unsupported encoding.
7. Check favorite stations and manually entered URLs still work. The scale is a **virtual tuner**, not physical FM/AM/CB reception.
8. Change language, check new labels. Only English and Russian are explicitly translated in this patch; other language files use English for these new labels.

## Wireless / headphones

1. Put transmitter and receiver in loaded chunks within 12 blocks X/Z and 5 blocks vertically. Set transmission range at least their actual distance.
2. Open receiver, click Refresh; check name and distance, Prev/Next navigation, then Link. Confirmation must appear **only after** the server updates the receiver bound UUID.
3. Put two transmitters in the area, change their names, rescan, choose each in turn. Old manual UUID paste must still work.
4. Set transmitter range lower than distance: it should not appear in the automatic list. Increase range, rescan, then choose it.
5. Walk outside loaded chunks, unload transmitter, rescan. Do not force-load any chunks; manual UUID remains a fallback for long-distance pairing.
6. Wear headphones, press H, copy headset UUID. Open transmitter UI, paste UUID into the headset field and pair. Remove headphones: private audio must stop.
7. With two clients on a dedicated server, check visible list, permissions, pairing persistence, audio routing and disconnect/reconnect. A paired UUID alone does **not** guarantee sound: the transmitter still needs a wired music source and sufficient signal.

## Regression and build

Run Java 21: `gradlew.bat clean test build` then test both clients with the same freshly built JAR. Check Chromium focus, tabs, shared videos, audio pause/loop, projection, and memory. Do **not** interpret this source-only patch or syntax parsing as successful Minecraft validation.
