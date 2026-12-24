package ru.custommusic;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CinemaSceneBankTest {
 private static CinemaSceneBank.Scene sample(int idle){return new CinemaSceneBank.Scene("minecraft:overworld",1,UUID.randomUUID(),2,UUID.randomUUID(),idle,4,72,2);}
 @Test void fourIndependentSlotsAndEmptyAbaCannotReuseOldPreview(){var b=new CinemaSceneBank();var initial=b.version(0);var s=sample(13);assertTrue(b.put(0,initial,s));assertSame(s,b.get(0));assertNull(b.get(1));assertFalse(b.put(0,initial,null));assertTrue(b.put(0,b.version(0),null));assertFalse(b.put(0,initial,s));assertNull(b.get(0));}
 @Test void otherSlotChangesCannotInvalidateAnUnchangedSlot(){var b=new CinemaSceneBank();var v=b.version(1);assertTrue(b.put(0,b.version(0),sample(10)));assertTrue(b.put(1,v,sample(11)));assertThrows(IndexOutOfBoundsException.class,()->b.get(4));}
 @Test void rejectsInvalidLightAndMissingSource(){assertThrows(IllegalArgumentException.class,()->sample(16));assertThrows(NullPointerException.class,()->new CinemaSceneBank.Scene("minecraft:overworld",1,UUID.randomUUID(),2,null,5,5,50,1));}
}
