package ru.custommusic;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

/** Public waiting card, not media. Only an opaque, server-local holder can replace/release its lease. */
public final class CinemaNotice {
 private UUID holder;
 private long until,due;
 private int phase;
 public int phase(DisplayEntity d){var l=d.getLevel();return l!=null&&(l.isClientSide||holder!=null)&&l.getGameTime()<until?phase:0;}
 public long due(){return due;}
 private void changed(DisplayEntity d){var l=d.getLevel();if(l!=null&&!l.isClientSide)l.sendBlockUpdated(d.getBlockPos(),d.getBlockState(),d.getBlockState(),2);}
 boolean offer(DisplayEntity d,UUID token,int next,long deadline){
  var l=d.getLevel();if(l==null||l.isClientSide||token==null||(next!=1&&next!=2))return false;
  if(phase(d)!=0&&!token.equals(holder))return false;
  holder=token;phase=next;due=deadline;until=l.getGameTime()+110;changed(d);return true;
 }
 void release(DisplayEntity d,UUID token){if(token.equals(holder)){holder=null;phase=0;until=due=0;changed(d);}}
 void writeTracking(DisplayEntity d,CompoundTag t){int n=phase(d);if(n>0){t.putInt("CinemaNotice",n);t.putLong("CinemaNoticeDue",due);t.putLong("CinemaNoticeUntil",until);}}
 void loadPublic(CompoundTag t){holder=null;int n=t.getInt("CinemaNotice");phase=n==1||n==2?n:0;due=t.getLong("CinemaNoticeDue");until=t.getLong("CinemaNoticeUntil");}
}
