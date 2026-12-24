package ru.custommusic;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PocketRemoteLinkTest {
    @Test void roundTripOnlyStableTargetCoordinatesAndOwner() {
        var link = new PocketRemoteLink(UUID.randomUUID(), ResourceLocation.parse("minecraft:the_nether"),
            new BlockPos(12,64,-20), UUID.randomUUID(), PocketRemoteLink.Kind.RADIO);
        var tag = link.save();
        assertEquals(link, PocketRemoteLink.read(tag));
        assertEquals(java.util.Set.of("Holder","Dimension","Pos","Device","Kind"), tag.getAllKeys());
    }
    @Test void rejectsIncompleteInvalidOrOversizedData() {
        var link = new PocketRemoteLink(UUID.randomUUID(), ResourceLocation.parse("minecraft:overworld"),
            new BlockPos(0,70,0), UUID.randomUUID(), PocketRemoteLink.Kind.SPEAKER);
        for (String field : link.save().getAllKeys()) {
            CompoundTag broken=link.save();broken.remove(field);assertNull(PocketRemoteLink.read(broken));
        }
        CompoundTag tag=link.save();tag.putString("Dimension","not a dimension");assertNull(PocketRemoteLink.read(tag));
        tag=link.save();tag.putString("Dimension","a:"+"x".repeat(257));assertNull(PocketRemoteLink.read(tag));
        tag=link.save();tag.putString("Kind","WEB");assertNull(PocketRemoteLink.read(tag));
        tag=link.save();tag.putString("Pos","0");assertNull(PocketRemoteLink.read(tag));
    }
}
