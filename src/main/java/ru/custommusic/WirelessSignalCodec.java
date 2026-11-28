package ru.custommusic;

import java.nio.ByteBuffer;
import java.util.UUID;

/** Small, versioned metadata envelope; never contains MP3 or decoded audio samples. */
public final class WirelessSignalCodec {
    public static final int SIZE = 1 + Long.BYTES * 5 + Integer.BYTES * 2;
    private static final byte VERSION = 1;
    private WirelessSignalCodec() {}

    public record Route(long transmitterPosition, UUID transmitterId, UUID headsetId, int volume, int bass) {}

    public static byte[] encode(long transmitterPosition, UUID transmitterId, UUID headsetId, int volume, int bass) {
        if (transmitterId == null || headsetId == null) throw new IllegalArgumentException("Missing transmitter ID");
        return ByteBuffer.allocate(SIZE).put(VERSION).putLong(transmitterPosition)
                .putLong(transmitterId.getMostSignificantBits()).putLong(transmitterId.getLeastSignificantBits())
                .putLong(headsetId.getMostSignificantBits()).putLong(headsetId.getLeastSignificantBits())
                .putInt(Math.clamp(volume, 0, 100)).putInt(Math.clamp(bass, -12, 12)).array();
    }

    public static Route decode(byte[] data) {
        if (data == null || data.length != SIZE) throw new IllegalArgumentException("Invalid wireless route size");
        ByteBuffer buffer = ByteBuffer.wrap(data);
        if (buffer.get() != VERSION) throw new IllegalArgumentException("Unsupported wireless route version");
        long pos = buffer.getLong();
        UUID id = new UUID(buffer.getLong(), buffer.getLong());
        UUID headset = new UUID(buffer.getLong(), buffer.getLong());
        int volume = buffer.getInt(), bass = buffer.getInt();
        if (volume < 0 || volume > 100 || bass < -12 || bass > 12)
            throw new IllegalArgumentException("Invalid wireless mixer settings");
        return new Route(pos, id, headset, volume, bass);
    }
}
