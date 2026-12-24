package ru.custommusic;

import java.util.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.*;
import org.junit.jupiter.api.Test;
import ru.custommusic.TechnologyProgression.*;
import static org.junit.jupiter.api.Assertions.*;

class ProgressionPersistenceTest {
    @Test void worldModeDefaultAndExplicitLatchRoundTrip(){
        assertEquals(Mode.LEGACY,ProgressionConfig.ENGINEERING_PROGRESSION.getDefault());
        for(Mode mode:Mode.values()){
            var created=ProgressionWorldMode.create(mode);assertTrue(created.isDirty());
            var saved=created.save(new CompoundTag(),RegistryAccess.EMPTY);saved.putString("future_field","retained");
            var loaded=ProgressionWorldMode.load(saved,RegistryAccess.EMPTY);
            assertEquals(mode,loaded.mode());assertEquals(saved,loaded.save(new CompoundTag(),RegistryAccess.EMPTY));
            assertFalse(loaded.isDirty());
        }
    }
    @Test void unknownOrMalformedWorldModeNeverBecomesLegacyByWritingOverTheFile(){
        var unknown=new CompoundTag();unknown.putInt("schema",2);unknown.putString("mode","GATED");unknown.putString("future_field","retain");
        var loaded=ProgressionWorldMode.load(unknown,RegistryAccess.EMPTY);
        assertNull(loaded.mode());assertFalse(loaded.isDirty());assertEquals(unknown,loaded.save(new CompoundTag(),RegistryAccess.EMPTY));
        unknown.putInt("schema",1);unknown.putString("mode","OTHER");
        loaded=ProgressionWorldMode.load(unknown,RegistryAccess.EMPTY);
        assertNull(loaded.mode());assertFalse(loaded.isDirty());assertEquals(unknown,loaded.save(new CompoundTag(),RegistryAccess.EMPTY));
    }
    @Test void ledgerRoundTripRetainsBoundedHistoricalEarnedIdsAndExtensionFields(){
        var ledger=new Ledger(TechnologyProgression.SCHEMA,Set.of(new Fact(FactKind.ITEM_CRAFTED,"custommusic:coil"),new Fact(FactKind.ITEM_DISCOVERED,"example:old_item")),Set.of("example:old_stage"),Set.of("example:old_result"));
        var existing=new CompoundTag();existing.putString("future_field","retained");
        var saved=ProgressionService.encodeLedger(ledger,existing);
        assertFalse(existing.contains("schema"));assertEquals("retained",saved.getString("future_field"));
        assertEquals(ledger,ProgressionService.decodeLedger(saved));
        assertEquals(saved,ProgressionService.encodeLedger(ledger,saved));
    }
    @Test void malformedOrUnsupportedLedgerIsUnavailableNotAnEmptyResearchReset(){
        var raw=ProgressionService.encodeLedger(Ledger.empty(),null);
        var unknown=raw.copy();unknown.putInt("schema",2);unknown.putString("future_field","must stay");
        var preserved=unknown.copy();assertNull(ProgressionService.decodeLedger(unknown));assertEquals(preserved,unknown);
        var malformed=raw.copy();malformed.putString("facts","wrong type");assertNull(ProgressionService.decodeLedger(malformed));
        malformed=raw.copy();malformed.remove("completed");assertNull(ProgressionService.decodeLedger(malformed));
        var excessive=new ListTag();for(int i=0;i<=TechnologyProgression.MAX_UNLOCKED;i++)excessive.add(StringTag.valueOf("example:r"+i));
        malformed=raw.copy();malformed.put("unlocked",excessive);assertNull(ProgressionService.decodeLedger(malformed));
        var duplicate=new ListTag();duplicate.add(StringTag.valueOf("example:one"));duplicate.add(StringTag.valueOf("example:one"));
        malformed=raw.copy();malformed.put("completed",duplicate);assertNull(ProgressionService.decodeLedger(malformed));
        var row=new CompoundTag();row.putString("kind","FAKE_KIND");row.putString("subject","example:one");var facts=new ListTag();facts.add(row);
        malformed=raw.copy();malformed.put("facts",facts);assertNull(ProgressionService.decodeLedger(malformed));
    }
}
