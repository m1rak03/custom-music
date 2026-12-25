package ru.custommusic;
/** Pure client consent gate: a server grant must echo the actual one-time recent local Join action. */
public final class AnnouncementJoinGate{
 private long nonce,issued;
 public void arm(long value,long now){clear();if(value>0&&now>=0&&now<Long.MAX_VALUE-100){nonce=value;issued=now;}}
 public void clear(){nonce=issued=0;}
 public void expire(long now){if(nonce!=0&&(now<issued||now-issued>=100))clear();}
 public boolean accept(long value,long now){expire(now);if(nonce==0||value!=nonce)return false;clear();return true;}
}
