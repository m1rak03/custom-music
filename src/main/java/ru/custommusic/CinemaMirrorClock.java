package ru.custommusic;
/** Canonical media time comes from the leader, but each surface keeps a monotonically increasing transport revision. */
final class CinemaMirrorClock {
 static long next(long previousLeader,long leader,long surface){
  if(previousLeader<-1||leader<0||surface<0||leader<previousLeader)return -1;
  return leader==previousLeader?surface:surface==Long.MAX_VALUE?-1:surface+1;
 }
}
