package ru.custommusic;

import java.net.URI;
import java.util.UUID;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.nbt.CompoundTag;

/** Server-authoritative timeline. No media data, browser types or remote I/O. */
public final class SharedPlayback {
 public static final int STOPPED=0,PLAYING=1,PAUSED=2;
 public static final long MAX_POSITION=31_536_000_000L;
 private UUID session=UUID.randomUUID();
 private String url="";private final List<String> queue=new ArrayList<>();
 public List<String> queue(){return List.copyOf(queue);}public boolean enqueue(String value){if(queue.size()>=32||!validSource(value))return false;queue.add(value);revision++;return true;}public boolean removeQueued(int index){if(index<0||index>=queue.size())return false;queue.remove(index);revision++;return true;}public void clearQueue(){queue.clear();revision++;}public boolean next(long now){if(queue.isEmpty()){return command(STOPPED,0,now);}String value=queue.removeFirst();source(value,now);command(PLAYING,0,now);return true;}
 private int mode=STOPPED,audioTrack,trackCount;private boolean scheduled,autoPaused,loop,muted;
 public boolean loop(){return loop;}public boolean muted(){return muted;}
 /** Shared device settings: only server commands change these. */
 public boolean setLoop(boolean value){if(loop==value)return false;loop=value;revision++;return true;}
 public boolean setMuted(boolean value){if(muted==value)return false;muted=value;revision++;return true;}
 public int track(){return audioTrack;}public int trackCount(){return trackCount;}
 public void trackCount(int count){trackCount=Math.clamp(count,0,32);if(trackCount>0&&audioTrack>=trackCount)audioTrack=0;}
 public boolean track(int value){if(value<0||value>=trackCount)return false;audioTrack=value;revision++;return true;}
 private long position,anchor,revision,duration;
 public long duration(){return duration;}
 public boolean duration(long value){if(value<=0||value>MAX_POSITION||duration==value)return false;duration=value;return true;}
 public static long now(){return System.nanoTime()/1_000_000;}
 public UUID session(){return session;}public String url(){return url;}public int mode(){return mode;}public long revision(){return revision;}public boolean autoPaused(){return autoPaused;}
 /** Suspend without discarding the URL, queue, session ID or playhead. */
 public boolean pauseForDistance(long now){if(mode!=PLAYING||!configured())return false;if(scheduled)return command(STOPPED,position(now),now);position=position(now);anchor=now;mode=PAUSED;autoPaused=true;revision++;return true;}
 /** Never resume a pause explicitly requested by a player. */
 public boolean resumeForViewer(long now){if(!autoPaused||mode!=PAUSED||!configured())return false;anchor=now;mode=PLAYING;autoPaused=false;revision++;return true;}
 /** A mirror has no local source/queue; only its transport generation advances. */
 void advanceMirrorRevision(long value){if(value>=revision)revision=value;}
 public boolean configured(){return !url.isEmpty();}
 public long position(long now){return position+Math.min(MAX_POSITION-position,mode==PLAYING?Math.max(0,now-anchor):0);}
 public static boolean validUrl(String value){
  if(value==null||value.isBlank()||value.length()>2048||!value.equals(value.strip()))return false;
  try{var u=URI.create(value);return u.getHost()!=null&&u.getUserInfo()==null&&u.getFragment()==null&&("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))&&(u.getPort()==-1||u.getPort()>0&&u.getPort()<=65535);}
  catch(IllegalArgumentException ex){return false;}
 }
 public static boolean validSource(String value){return ServerStorageNetwork.asset(value)!=null||ru.custommusic.media.MediaCatalog.asset(value)!=null||validUrl(value);}
 public boolean source(String value,long now){if(!validSource(value))return false;url=value;scheduled=false;duration=0;autoPaused=false;audioTrack=trackCount=0;session=UUID.randomUUID();mode=STOPPED;position=0;anchor=now;revision++;return true;}
 /** Called after a confirmed media duration was reached; repeat the current URL or advance the queue. */
 public boolean finish(long now){
  if(mode!=PLAYING||duration<=0||position(now)<duration)return false;
  if(scheduled)return command(STOPPED,0,now);
  if(loop)return command(PLAYING,0,now);
  return next(now);
 }
 public void clear(long now){queue.clear();url="";scheduled=false;duration=0;autoPaused=false;audioTrack=trackCount=0;session=UUID.randomUUID();position=0;mode=STOPPED;anchor=now;revision++;}
 /** Seeking is not a new PLAY approval: keep a scheduled one-shot restricted. */
 public boolean seek(long position,long now){boolean oneShot=scheduled;if(!command(mode,position,now))return false;scheduled=oneShot;return true;}
 public boolean command(int next,long seek,long now){
  if(!configured()||next<STOPPED||next>PAUSED||seek<0||seek>MAX_POSITION)return false;
  scheduled=false;position=seek;mode=next;autoPaused=false;anchor=now;revision++;return true;
 }
 /** Caller must have consumed and validated a live owner receipt. Never elevates a URL to a local source. */
 boolean scheduledPlay(long now){if(mode!=STOPPED||autoPaused||loop||!queue.isEmpty()||ru.custommusic.media.MediaCatalog.asset(url)==null)return false;if(!command(PLAYING,position(now),now))return false;scheduled=true;return true;}
 public CompoundTag save(long now){var t=new CompoundTag();if(scheduled)t.putBoolean("ScheduledOneShot",true);t.putUUID("Session",session);t.putString("Url",url);t.putInt("Mode",mode);t.putBoolean("AutoPaused",autoPaused);t.putBoolean("Loop",loop);t.putBoolean("Muted",muted);t.putInt("AudioTrack",audioTrack);t.putInt("TrackCount",trackCount);t.putLong("Position",position(now));t.putLong("Revision",revision);t.putLong("Duration",duration);var list=new ListTag();queue.forEach(v->list.add(StringTag.valueOf(v)));t.put("Queue",list);return t;}
 public void load(CompoundTag t,long now){queue.clear();for(var row:t.getList("Queue",8)){String value=row.getAsString();if(queue.size()<32&&validSource(value))queue.add(value);}session=t.hasUUID("Session")?t.getUUID("Session"):UUID.randomUUID();url=validSource(t.getString("Url"))?t.getString("Url"):"";mode=Math.clamp(t.getInt("Mode"),STOPPED,PAUSED);autoPaused=mode==PAUSED&&t.getBoolean("AutoPaused");loop=t.getBoolean("Loop");muted=t.getBoolean("Muted");audioTrack=Math.clamp(t.getInt("AudioTrack"),0,31);trackCount(t.getInt("TrackCount"));position=Math.clamp(t.getLong("Position"),0,MAX_POSITION);revision=Math.max(0,t.getLong("Revision"));duration=Math.clamp(t.getLong("Duration"),0,MAX_POSITION);anchor=now;scheduled=false;if(t.getBoolean("ScheduledOneShot")){mode=STOPPED;autoPaused=false;if(revision<Long.MAX_VALUE)revision++;}if(!configured()){mode=STOPPED;position=0;autoPaused=false;}}
}
