package ru.custommusic;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;

/** Optional control-console admission only: never modifies underlying public display/PC access policies. */
final class CinemaTickets {
 static final String KEY="CinemaTickets";
 static final int LOCKED=0,VIEWER=1,HOST=2,OWNER=3,OPEN=4;
 final CinemaTicketBook book=new CinemaTicketBook();
 boolean restricted;
 private UUID controller,owner;
 private long origin;
 private String dimension;
 private Tag unknown;
 boolean isOwner(CinemaControllerEntity c,Player p){return p!=null&&p.getUUID().equals(c.owner);}
 private boolean bound(CinemaControllerEntity c){return unknown==null&&controller!=null&&controller.equals(c.id)&&owner!=null&&owner.equals(c.owner)&&origin==c.getBlockPos().asLong()&&c.getLevel()!=null&&!c.isRemoved()&&c.getLevel().hasChunkAt(c.getBlockPos())&&c.getLevel().getBlockEntity(c.getBlockPos())==c
      &&dimension.equals(c.getLevel().dimension().location().toString());}
 boolean hasValidPaper(CinemaControllerEntity c,Player p,CinemaTicketBook.Entry e){
  if(e==null||e.token()==null||!e.actor().equals(p.getUUID())||!bound(c))return false;
  for(int i=0;i<p.getInventory().getContainerSize();i++){
   var stack=p.getInventory().getItem(i);if(!stack.is(Items.PAPER))continue;
   var data=stack.get(DataComponents.CUSTOM_DATA);if(data==null)continue;var row=data.copyTag().getCompound("CinemaAdmission");
   if(row.hasUUID("Controller")&&row.hasUUID("Receipt")&&c.id.equals(row.getUUID("Controller"))&&e.token().equals(row.getUUID("Receipt")))return true;
  }return false;
 }
 int role(CinemaControllerEntity c,Player p){
  if(p==null||p.isSpectator()||p.level()!=c.getLevel())return LOCKED;if(!restricted)return OPEN;if(isOwner(c,p))return OWNER;if(!bound(c))return LOCKED;
  var e=book.find(p.getUUID());return hasValidPaper(c,p,e)?e.state()==CinemaTicketBook.HOST?HOST:VIEWER:LOCKED;
 }
 boolean allows(CinemaControllerEntity c,Player p,int action){
  int role=role(c,p);if(role>=OWNER)return true;
  if(action>=30&&action<=33)return role>=VIEWER;
  return role>=HOST&&(action>=1&&action<=6||action==36||action==38);
 }
 static CinemaTickets enabled(CinemaControllerEntity c){
  var a=new CinemaTickets();a.restricted=true;a.controller=c.id;a.owner=c.owner;a.origin=c.getBlockPos().asLong();a.dimension=c.getLevel().dimension().location().toString();return a;
 }
 boolean usable(CinemaControllerEntity c){return restricted&&bound(c);}
 boolean requestOrClaim(CinemaControllerEntity c,ServerPlayer p){
  if(!usable(c)||isOwner(c,p))return false;
  var e=book.find(p.getUUID());if(e==null)return book.request(p.getUUID())!=null;
  if(e.state()==CinemaTicketBook.PENDING)return true;
  if(hasValidPaper(c,p,e))return true;
  var item=new ItemStack(Items.PAPER);var all=new CompoundTag();var row=new CompoundTag();
  row.putUUID("Controller",c.id);row.putUUID("Receipt",e.token());all.put("CinemaAdmission",row);item.set(DataComponents.CUSTOM_DATA,CustomData.of(all));
  item.set(DataComponents.CUSTOM_NAME,Component.translatable("cinema.custommusic.ticket_item",Component.translatable("cinema.custommusic."+(e.state()==CinemaTicketBook.HOST?"ticket_host":"ticket_guest"))));
  p.getInventory().add(item);return item.isEmpty(); // never drop a token into someone else's hands
 }
 Tag save(){
  if(unknown!=null)return unknown.copy();var t=new CompoundTag();t.putInt("Schema",1);t.putBoolean("Restricted",restricted);
  if(!restricted)return t;
  t.putUUID("Controller",controller);t.putUUID("Owner",owner);t.putLong("Origin",origin);t.putString("Dimension",dimension);
  var list=new ListTag();for(var e:book.entries()){var row=new CompoundTag();row.putUUID("Actor",e.actor());row.putInt("Code",e.code());row.putInt("State",e.state());if(e.token()!=null)row.putUUID("Receipt",e.token());list.add(row);}t.put("Entries",list);return t;
 }
 private static CinemaTickets damaged(Tag raw){
  var a=new CinemaTickets();a.restricted=true;a.unknown=raw.copy();return a;
 }
 static CinemaTickets read(Tag raw,CinemaControllerEntity c){
  if(raw==null)return new CinemaTickets();
  if(!(raw instanceof CompoundTag t)||!t.contains("Schema",3)||t.getInt("Schema")!=1||!t.contains("Restricted",1))return damaged(raw);
  var a=new CinemaTickets();if(!t.getBoolean("Restricted"))return a;
  if(!t.hasUUID("Controller")||!t.hasUUID("Owner")||!t.contains("Origin",4)||!t.contains("Dimension",8)||!(t.get("Entries") instanceof ListTag list)||list.size()>CinemaTicketBook.MAX||(!list.isEmpty()&&list.getElementType()!=10))return damaged(raw);
  a.restricted=true;a.controller=t.getUUID("Controller");a.owner=t.getUUID("Owner");a.origin=t.getLong("Origin");a.dimension=t.getString("Dimension");
  if(!a.controller.equals(c.id)||!a.owner.equals(c.owner)||a.origin!=c.getBlockPos().asLong()||a.dimension.length()>256||net.minecraft.resources.ResourceLocation.tryParse(a.dimension)==null)return damaged(raw);
  for(int i=0;i<list.size();i++){
   var r=list.getCompound(i);if(!r.hasUUID("Actor")||!r.contains("State",3)||!r.contains("Code",3))return damaged(raw);
   try{if(!a.book.restore(new CinemaTicketBook.Entry(r.getUUID("Actor"),r.getInt("Code"),r.getInt("State"),r.hasUUID("Receipt")?r.getUUID("Receipt"):null)))return damaged(raw);}catch(IllegalArgumentException e){return damaged(raw);}
  }return a;
 }
}
