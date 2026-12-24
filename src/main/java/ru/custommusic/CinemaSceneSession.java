package ru.custommusic;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.SimpleContainerData;

/** Menu-local, short-lived preview receipt, not free-form positions supplied by the client.
 * Data sent via vanilla menu sync: slot, occupancy, display/light summary, status, availability.
 * No hidden positions, user IDs, playback identifiers or URLs are put on the wire. */
final class CinemaSceneSession {
 final SimpleContainerData data=new SimpleContainerData(16);
 private int selected=-1,credit=24;private long last=Long.MIN_VALUE,expires,version;
 private CinemaControllerEntity controller;private CinemaSceneBank bank;private CinemaSceneBank.Scene captured;
 private boolean spend(long t){if(last==Long.MIN_VALUE||t<last){credit=24;last=t;}else if(t>last){credit=(int)Math.min(24L,credit+Math.min(24L,t-last));last=t;}if(credit==0)return false;credit--;return true;}
 private void clear(){selected=-1;controller=null;bank=null;captured=null;for(int i=0;i<16;i++)data.set(i,0);}
 private boolean fail(){clear();data.set(6,2);return false;}
 boolean action(CinemaControllerMenu menu,ServerPlayer p,CinemaControllerEntity c,int a){
  var l=p.serverLevel();long now=l.getGameTime();
  if(p.containerMenu!=menu||!menu.stillValid(p)||p.isSpectator()||!p.isAlive()||c==null||c!=menu.controller()||c.isRemoved()||c.getLevel()!=l||!l.mayInteract(p,c.getBlockPos())||c.scenes==null||!spend(now))return fail();
  if(a>=30&&a<34){
   clear();selected=a-30;controller=c;bank=c.scenes;version=bank.version(selected);expires=now+600;
   var seen=CinemaScenes.connected(p,c);captured=CinemaScenes.capture(p,c,seen);
   var s=bank.get(selected);var bound=CinemaScenes.resolve(p,c,seen,s);
   data.set(0,selected+1);data.set(1,s==null?0:1);data.set(7,captured==null?0:1);data.set(8,bound==null?0:1);
   if(bound!=null){data.set(2,s.idle());data.set(3,s.show());data.set(4,s.brightness());data.set(5,s.aspect());data.set(9,bound.screen() instanceof ProjectorEntity?1:0);
    var ds=bound.screen().getBlockPos().subtract(c.getBlockPos());var cs=bound.source().getBlockPos().subtract(c.getBlockPos());
    data.set(10,ds.getX());data.set(11,ds.getY());data.set(12,ds.getZ());data.set(13,cs.getX());data.set(14,cs.getY());data.set(15,cs.getZ());}
   return true;
  }
  if(a<35||a>37||controller!=c||bank!=c.scenes||selected<0||now>expires||version!=bank.version(selected)||c.running)return fail();
  var s=bank.get(selected);
  if(a==37){if(s==null||!bank.put(selected,version,null))return fail();c.setChanged();}
  else{
   var seen=CinemaScenes.connected(p,c);
   if(a==35){var live=CinemaScenes.capture(p,c,seen);if(live==null||!live.equals(captured)||!bank.put(selected,version,live))return fail();c.setChanged();}
   else {var b=CinemaScenes.resolve(p,c,seen,s);if(b==null||data.get(8)!=1)return fail();CinemaScenes.apply(c,b,s);}
  }
  clear();data.set(6,1);return true;
 }
}
