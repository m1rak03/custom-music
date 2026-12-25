package ru.custommusic.console;
import java.util.UUID;
/** Runtime-only exact console placement, never serialized into a world save. */
public final class ConsoleDisplayLease {
 private UUID id;private long position;
 public UUID id(){return id;}public long position(){return position;}
 public boolean matches(UUID candidate,long pos){return id!=null&&id.equals(candidate)&&position==pos;}
 public boolean claim(UUID candidate,long pos,boolean livePrevious){
  if(candidate==null||livePrevious&&!matches(candidate,pos))return false;
  id=candidate;position=pos;return true;
 }
 public boolean release(UUID candidate,long pos){if(!matches(candidate,pos))return false;clear();return true;}
 public void clear(){id=null;position=0;}
}
