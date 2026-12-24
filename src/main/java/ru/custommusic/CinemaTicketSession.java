package ru.custommusic;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.SimpleContainerData;
/** Selected entry is an immutable receipt. Only own request code or the owner's selected code is synced. */
final class CinemaTicketSession {
 final SimpleContainerData data=new SimpleContainerData(8);
 private CinemaTickets selectedBook;
 private CinemaTicketBook.Entry selected;
 private long at=Long.MIN_VALUE;private int credit=8;
 private boolean spend(long now){if(at==Long.MIN_VALUE||now<at)credit=8;else credit=(int)Math.min(8,credit+Math.min(8,now-at));at=now;if(credit<=0)return false;credit--;return true;}
 void refresh(CinemaControllerEntity c,Player p){
  if(c==null){for(int i=0;i<8;i++)data.set(i,0);return;}
  var a=c.tickets;boolean owner=a.isOwner(c,p);
  data.set(0,a.role(c,p));data.set(1,owner?1:0);data.set(2,a.restricted?1:0);
  var own=a.usable(c)?a.book.find(p.getUUID()):null;data.set(3,own==null?0:own.code());data.set(4,own==null?0:own.state());
  boolean match=owner&&a.usable(c)&&selectedBook==a&&selected!=null&&a.book.find(selected.actor())==selected;
  if(!match){selected=null;selectedBook=null;}
  data.set(5,match?selected.code():0);data.set(6,match?selected.state():0);
 }
 boolean action(CinemaControllerEntity c,ServerPlayer p,int action){
  if(!spend(p.serverLevel().getGameTime()))return false;
  var a=c.tickets;boolean owner=a.isOwner(c,p);boolean result=false;
  switch(action){
   case 50->{if(owner){c.tickets=a.restricted?new CinemaTickets():CinemaTickets.enabled(c);selected=null;selectedBook=null;c.sync();result=true;}}
   case 51->{if(a.requestOrClaim(c,p)){c.setChanged();result=true;}}
   case 52->{if(owner&&a.usable(c)){var rows=a.book.entries();if(!rows.isEmpty()){int idx=rows.indexOf(selected);selected=rows.get((idx+1)%rows.size());selectedBook=a;result=true;}else{selected=null;selectedBook=null;}}}
   case 53,54,55->{if(owner&&a.usable(c)&&selectedBook==a&&selected!=null){
    if(action==55)result=a.book.revoke(selected);
    else result=a.book.change(selected,action==53?CinemaTicketBook.GUEST:CinemaTicketBook.HOST)!=null;
    selected=null;selectedBook=null;if(result)c.setChanged();
   }}
   case 56->{if(!owner&&a.usable(c)){var entry=a.book.find(p.getUUID());if(entry!=null&&entry.state()==CinemaTicketBook.PENDING&&a.book.revoke(entry)){c.setChanged();result=true;}}}
   default->{}
  }
  data.set(7,result?1:2);refresh(c,p);return result;
 }
}
