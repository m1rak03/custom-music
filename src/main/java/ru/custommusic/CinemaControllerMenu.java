package ru.custommusic;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
public final class CinemaControllerMenu extends AbstractContainerMenu {
 private final Player player;public final BlockPos pos;private UUID expected; private final CinemaSceneSession scenes=new CinemaSceneSession();
 public int sceneData(int index){return scenes.data.get(index);}
 public CinemaControllerMenu(int id,Inventory inv,BlockPos p){super(CustomMusic.CINEMA_MENU.get(),id);player=inv.player;pos=p.immutable();addDataSlots(scenes.data);if(player.level().getBlockEntity(pos) instanceof CinemaControllerEntity c)expected=c.id;}
 public CinemaControllerEntity controller(){return player.level().hasChunkAt(pos)&&player.level().getBlockEntity(pos) instanceof CinemaControllerEntity c&&(expected==null||expected.equals(c.id))?c:null;}
 public boolean stillValid(Player p){var c=controller();return p==player&&c!=null&&c.allowed(p)&&p.isAlive()&&p.distanceToSqr(pos.getCenter())<=64;}
 public boolean clickMenuButton(Player p,int action){if(p.level().isClientSide||!stillValid(p)||!(p instanceof net.minecraft.server.level.ServerPlayer sp))return false;var c=controller();if(action>=30&&action<=37)return expected!=null&&scenes.action(this,sp,c,action);switch(action){case 0->c.bindNext(p);case 1->{return c.start(sp);}case 2->c.stop(sp);case 3->c.showLight=Math.max(0,c.showLight-1);case 4->c.showLight=Math.min(15,c.showLight+1);case 5->c.setIdleLevel(c.idleLight-1);case 6->c.setIdleLevel(c.idleLight+1);case 38->{if(p.containerMenu!=this||expected==null||p.isSpectator()||!p.level().mayInteract(p,pos)||!c.toggleGradual())return false;}default->{return false;}}c.applyLight();c.sync();return true;}
 public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
}
