package ru.custommusic;
import java.util.Objects;
import java.util.UUID;

/** Four shared, controller-local presets. Source is a device placement, never a URL, path or playlist. */
public final class CinemaSceneBank {
 public static final int SLOTS=4;
 public record Scene(String dimension,long screen,UUID screenId,long source,UUID sourceId,int idle,int show,int brightness,int aspect) {
  public Scene {
   Objects.requireNonNull(dimension);Objects.requireNonNull(screenId);Objects.requireNonNull(sourceId);
   if(dimension.isEmpty()||dimension.length()>256||screen==source||idle<0||idle>15||show<0||show>15||brightness<0||brightness>100||aspect<0||aspect>4)throw new IllegalArgumentException("Invalid cinema preset");
  }
 }
 private final Scene[] slots=new Scene[SLOTS];
 private final long[] revisions=new long[SLOTS];
 public Scene get(int slot){return slots[Objects.checkIndex(slot,SLOTS)];}
 public long version(int slot){return revisions[Objects.checkIndex(slot,SLOTS)];}
 public boolean put(int slot,long expected,Scene value){
  if(version(slot)!=expected)return false;
  slots[slot]=value;revisions[slot]++;return true;
 }
}
