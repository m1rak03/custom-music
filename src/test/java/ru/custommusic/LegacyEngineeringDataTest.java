package ru.custommusic;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class LegacyEngineeringDataTest {
    @Test void opaqueOldValueIsCopiedWithoutInterpretingOrRewritingIt(){
        var source=new CompoundTag();var unknown=new CompoundTag();unknown.putInt("schema",999);unknown.putString("future","preserve");
        source.put(LegacyEngineeringData.KEY,unknown);
        var target=new CompoundTag();
        LegacyEngineeringData.copyExisting(source,target);
        assertEquals(unknown,target.get(LegacyEngineeringData.KEY));
        var copy=target.getCompound(LegacyEngineeringData.KEY);copy.putInt("schema",2);
        assertEquals(999,source.getCompound(LegacyEngineeringData.KEY).getInt("schema"));
    }
    @Test void existingUnknownTargetAndFreshPlayerAreNotModified(){
        var fresh=new CompoundTag();var absent=new CompoundTag();
        LegacyEngineeringData.copyExisting(fresh,absent);assertTrue(absent.isEmpty());
        var from=new CompoundTag();from.putString(LegacyEngineeringData.KEY,"prior");
        var target=new CompoundTag();target.putInt(LegacyEngineeringData.KEY,42);
        LegacyEngineeringData.copyExisting(from,target);assertEquals(42,target.getInt(LegacyEngineeringData.KEY));
    }
}
