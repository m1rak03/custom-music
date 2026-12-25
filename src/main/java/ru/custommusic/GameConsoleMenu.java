package ru.custommusic;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import ru.custommusic.console.ConsoleMenuScope;
public final class GameConsoleMenu extends AbstractContainerMenu {
 private final Player player;
 public final BlockPos position;
 private final UUID console,pad,nonce;
 private final InteractionHand hand;
 private final boolean guest;
 private final ItemStack initial;
 private final ConsoleMenuScope scope;
 private long lastButton=Long.MIN_VALUE;
 public GameConsoleMenu(int id,Inventory inv,BlockPos pos,UUID console,UUID pad,UUID nonce,InteractionHand hand,boolean guest){
  super(CustomMusic.GAME_CONSOLE_MENU.get(),id);player=inv.player;position=pos.immutable();this.console=console;this.pad=pad;this.nonce=nonce;this.hand=hand;this.guest=guest;initial=player.getItemInHand(hand);
  var level=player.level();var opened=lookup(level);scope=new ConsoleMenuScope(level,opened,opened==null?null:opened.menuEpoch(),level.isClientSide);
 }
 public boolean guest(){return guest;}
 public UUID pad(){return pad;}public UUID nonce(){return nonce;}
 public ServerPlayer actor(){return (ServerPlayer)player;}
 private GameConsoleEntity lookup(Level level){
  return level.hasChunkAt(position)&&level.getBlockEntity(position) instanceof GameConsoleEntity c&&console.equals(c.id())&&!c.isRemoved()&&c.getLevel()==level?c:null;
 }
 public GameConsoleEntity console(){
  var world=player.level();if(world!=scope.origin())return null;
  var current=lookup(world);return scope.accepts(world,current,current==null?null:current.menuEpoch())?current:null;
 }
 @Override public boolean stillValid(Player p){
  if(p!=player||!p.isAlive()||p.isSpectator()||p.distanceToSqr(position.getCenter())>64||console()==null)return false;
  var held=p.getItemInHand(hand);var link=GamePadItem.read(held);
  if(link==null||!pad.equals(link.pad())||!console.equals(link.console())||!p.getUUID().equals(link.owner())||!position.equals(link.position())
      ||!p.level().dimension().location().toString().equals(link.dimension()))return false;
  return p.level().isClientSide||p instanceof ServerPlayer server&&held==initial&&(guest?console().guestCanJoin(server,pad):console().pairReady(server));
 }
 @Override public boolean clickMenuButton(Player p,int action){
  if(!(p instanceof ServerPlayer server)||p.containerMenu!=this||!stillValid(p))return false;
  long now=p.level().getGameTime();if(lastButton!=Long.MIN_VALUE&&now-lastButton<4)return false;lastButton=now;
  var c=console();if(c==null)return false;
  if(guest)return switch(action){case 0->c.join(this,server);case 31->{c.leaveGuest(this);yield true;}default->false;};
  return switch(action){
   case 0->c.start(this,server);
   case 1->c.launcher(this);
   case 10,11,12->c.select(this,action-10);
   case 20,21,22->c.restart(this,action-20);
   case 30->c.resetRecords(this);
   case 31->{c.release(this);yield true;}
   case 32->{yield c.revokeGuest(server);}
   default->false;
  };
 }
 public boolean input(ServerPlayer p,UUID token,int seq,int controls){
  return p==player&&p.containerMenu==this&&stillValid(p)&&nonce.equals(token)&&console().input(this,pad,token,seq,controls,p.level().getGameTime());
 }
 @Override public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
 @Override public void removed(Player p){if(p instanceof ServerPlayer){var c=console();if(c!=null){if(guest)c.leaveGuest(this);else c.release(this);}}super.removed(p);}
}
