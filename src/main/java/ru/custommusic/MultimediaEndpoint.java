package ru.custommusic;
import net.minecraft.core.BlockPos;
import java.util.UUID;
/** Common-side contract for future multimedia hubs and renderable outputs. No client classes. */
public interface MultimediaEndpoint {
 enum Capability { AUDIO_SOURCE,AUDIO_OUTPUT,CONTROL,VIDEO_OUTPUT,VIDEO_SOURCE }
 UUID deviceId(); BlockPos devicePosition(); boolean isPowered();
 java.util.Set<Capability> capabilities();
}
