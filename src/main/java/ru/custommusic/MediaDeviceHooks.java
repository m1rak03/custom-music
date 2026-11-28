package ru.custommusic;
import java.util.function.Consumer;
import net.minecraft.world.level.block.entity.BlockEntity;
/** Common callbacks keep all client indexing types off the dedicated server. */
public final class MediaDeviceHooks {
 public static Consumer<BlockEntity> loaded=e->{},removed=e->{};
 private MediaDeviceHooks(){}
}
