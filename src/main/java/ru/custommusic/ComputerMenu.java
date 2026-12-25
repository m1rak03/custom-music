package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
public final class ComputerMenu extends AbstractContainerMenu {
 private final java.util.UUID expected;
 private final net.minecraft.world.level.Level origin;
 NamedOutputGroupNetwork.Session outputGroupSession;
 AnnouncementSelectionNetwork.Session announcementSelector;
 VirtualSwitchNetwork.Session virtualSwitchSession;
 NetworkTemplateNetwork.Session templateSession;
 public final BlockPos pos;private final Player owner;
 public static ComputerMenu readOpening(int id,Inventory inv,net.minecraft.network.RegistryFriendlyByteBuf buf){
  var p=buf.readBlockPos();
  return new ComputerMenu(id,inv,p,buf.isReadable()?buf.readUUID():null);
 }
 public ComputerMenu(int id,Inventory inv,BlockPos pos){this(id,inv,pos,null);}
 private ComputerMenu(int id,Inventory inv,BlockPos pos,java.util.UUID opening){super(CustomMusic.COMPUTER_MENU.get(),id);this.pos=pos.immutable();owner=inv.player;origin=owner.level();
 var entity=origin.hasChunkAt(pos)?origin.getBlockEntity(pos):null;
 expected=opening!=null?opening:entity instanceof ComputerEntity e&&!e.isTower()?e.id:null;
 }
 public ComputerEntity computer(){return owner.level()==origin&&origin.hasChunkAt(pos)&&origin.getBlockEntity(pos) instanceof ComputerEntity c&&!c.isRemoved()&&!c.isTower()
    &&(expected==null?origin.isClientSide:expected.equals(c.id))?c:null;}
 public boolean stillValid(Player p){if(p instanceof net.minecraft.server.level.ServerPlayer server&&!server.isFakePlayer()&&server.hasDisconnected())return false;return p==owner&&p.level()==origin&&!p.isSpectator()&&p.isAlive()&&computer()!=null&&computer().canView(p)&&ru.custommusic.compat.MovingAudio.worldPosition(p.level(),p.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(p.level(),pos))<=64;}
 public boolean canControl(Player p){return !p.level().isClientSide&&stillValid(p)&&computer().allowed(p);}
 public boolean canSettings(Player p){return !p.level().isClientSide&&stillValid(p)&&computer().canSettings(p);}
 public boolean clickMenuButton(Player p,int button){if(p.level().isClientSide||!stillValid(p))return false;var c=computer();if(button==AnnouncementDuckingNetwork.STOP_BUTTON&&p instanceof net.minecraft.server.level.ServerPlayer server){AnnouncementDuckingNetwork.stopScoped(server,this);return true;}if(button==23)return true;if(button>=20&&button<=22){if(!c.managesAccess(p))return false;c.access.toggle(DeviceAccess.Right.values()[button-20]);ru.custommusic.network.MediaNetworks.changed(c.getLevel(),pos);c.sync();return true;}if(button<0||button>=4&&button<=9||button>27+DesktopPresentation.COUNT||(button==2?!canSettings(p):!canControl(p)))return false;c.command(button);return true;}
 public void broadcastChanges(){super.broadcastChanges();if(!owner.level().isClientSide&&computer()!=null&&computer().powered&&owner.level().getGameTime()%20==0)computer().refresh();}
 public ItemStack quickMoveStack(Player p,int index){return ItemStack.EMPTY;}
}
