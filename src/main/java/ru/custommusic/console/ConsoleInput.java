package ru.custommusic.console;
import java.util.UUID;
/** Nonce-bound monotonic packets, at most one accepted per server tick. */
public final class ConsoleInput {
 private final UUID pad,nonce;private int seq=-1,mask;private long at=Long.MIN_VALUE;
 public ConsoleInput(UUID pad,UUID nonce){this.pad=pad;this.nonce=nonce;}
 public boolean accept(UUID p,UUID token,int next,long tick,int controls){
  if(!pad.equals(p)||!nonce.equals(token)||next<0||next<=seq||tick<=at||(controls&~ConsoleGame.VALID)!=0)return false;
  seq=next;at=tick;mask=controls;return true;
 }
 public void clear(){mask=0;}
 public int mask(long tick){return at<0||tick<at||tick-at>8?0:mask;}
}
