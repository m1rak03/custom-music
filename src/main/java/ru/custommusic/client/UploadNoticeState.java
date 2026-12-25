package ru.custommusic.client;

import java.util.UUID;

/** Client-thread accumulator of terminal events; contains no titles, paths, identifiers or URLs in its output. */
final class UploadNoticeState {
 enum Outcome {CONFIRMED,UNCONFIRMED,STOPPED}
 record Batch(int confirmed,int unconfirmed,int stopped){}
 private Object connection,world,player;
 private int confirmed,unconfirmed,stopped;private long last;private boolean emitted;
 boolean session(Object c,Object w,Object p){
  if(c==connection&&w==world&&p==player)return false;
  connection=c;world=w;player=p;confirmed=unconfirmed=stopped=0;emitted=false;return true;
 }
 void add(Outcome o){
  if(connection==null||world==null||player==null)return;
  switch(o){case CONFIRMED->confirmed=inc(confirmed);case UNCONFIRMED->unconfirmed=inc(unconfirmed);case STOPPED->stopped=inc(stopped);}
 }
 private static int inc(int n){return n==Integer.MAX_VALUE?n:n+1;}
 Batch take(long now){
  if((confirmed|unconfirmed|stopped)==0||emitted&&now-last<5_000_000_000L)return null;
  var b=new Batch(confirmed,unconfirmed,stopped);confirmed=unconfirmed=stopped=0;last=now;emitted=true;return b;
 }
 static boolean committed(UUID expected,UUID acknowledged,long expectedSize,long written,long receipt){
  return expected!=null&&expected.equals(acknowledged)&&expectedSize>0&&expectedSize==receipt&&written==expectedSize;
 }
}
