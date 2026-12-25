package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
public final class ComputerMenu extends AbstractContainerMenu {
 private java.util.UUID expected;
 private final net.minecraft.world.level.Level origin;
 private final Object stationEpoch;
 private final StationBinding stationPeer;
 private final ComputerMonitorEntity openedMonitor;
 private final boolean station;
 NamedOutputGroupNetwork.Session outputGroupSession;
 AnnouncementSelectionNetwork.Session announcementSelector;
 VirtualSwitchNetwork.Session virtualSwitchSession;
 NetworkTemplateNetwork.Session templateSession;
 public final BlockPos pos;private final Player owner;
 public static ComputerMenu readOpening(int id,Inventory inv,net.minecraft.network.RegistryFriendlyByteBuf buf){
  var p=buf.readBlockPos();
  if(!buf.isReadable())return new ComputerMenu(id,inv,p); // existing standalone PC or older opening data
  var tower=buf.readUUID();var screen=new StationBinding(buf.readUUID(),buf.readBlockPos().asLong());
  return new ComputerMenu(id,inv,p,tower,screen);
 }
 public ComputerMenu(int id,Inventory inv,BlockPos pos){this(id,inv,pos,null,null);}
 private ComputerMenu(int id,Inventory inv,BlockPos pos,java.util.UUID openingTower,StationBinding openingScreen){super(CustomMusic.COMPUTER_MENU.get(),id);this.pos=pos.immutable();owner=inv.player;origin=owner.level();
 var entity=origin.hasChunkAt(pos)?origin.getBlockEntity(pos):null;
 if(origin.isClientSide&&openingTower!=null){expected=openingTower;station=true;stationPeer=openingScreen;stationEpoch=null;openedMonitor=null;}
 else if(entity instanceof ComputerEntity e){expected=e.id;station=e.isTower();stationPeer=e.stationPeer;stationEpoch=e.stationEpoch;openedMonitor=station&&!origin.isClientSide?StationLinks.monitor(e):null;}
 else{station=false;stationEpoch=null;stationPeer=null;openedMonitor=null;}}
 public ComputerEntity computer(){return owner.level()==origin&&origin.hasChunkAt(pos)&&origin.getBlockEntity(pos) instanceof ComputerEntity c&&!c.isRemoved()
    &&(expected==null?origin.isClientSide:expected.equals(c.id))&&(!station||c.stationReady()&&(origin.isClientSide?java.util.Objects.equals(stationPeer,c.stationPeer):stationEpoch==c.stationEpoch&&openedMonitor!=null&&StationLinks.monitor(c)==openedMonitor))?c:null;}
 public boolean stillValid(Player p){return p==owner&&p.level()==origin&&!p.isSpectator()&&p.isAlive()&&computer()!=null&&computer().canView(p)&&ru.custommusic.compat.MovingAudio.worldPosition(p.level(),p.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(p.level(),pos))<=64&&(!station||stationReach(p));}
 private boolean stationReach(Player p){var m=StationLinks.monitor(computer());return m!=null&&ru.custommusic.compat.MovingAudio.worldPosition(p.level(),p.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(p.level(),m.getBlockPos()))<=64&&p.level().mayInteract(p,m.getBlockPos());}
 public boolean canControl(Player p){return !p.level().isClientSide&&stillValid(p)&&computer().allowed(p);}
 public boolean canSettings(Player p){return !p.level().isClientSide&&stillValid(p)&&computer().canSettings(p);}
 public boolean clickMenuButton(Player p,int button){if(p.level().isClientSide||!stillValid(p))return false;var c=computer();if(button==AnnouncementDuckingNetwork.STOP_BUTTON&&p instanceof net.minecraft.server.level.ServerPlayer server){AnnouncementDuckingNetwork.stopScoped(server,this);return true;}if(button==23)return true;if(button>=20&&button<=22){if(!c.managesAccess(p))return false;c.access.toggle(DeviceAccess.Right.values()[button-20]);ru.custommusic.network.MediaNetworks.changed(c.getLevel(),pos);c.sync();return true;}if(button<0||button>27+DesktopPresentation.COUNT||(button==2?!canSettings(p):!canControl(p)))return false;c.command(button);return true;}
 public void broadcastChanges(){super.broadcastChanges();if(!owner.level().isClientSide&&computer()!=null&&computer().powered&&owner.level().getGameTime()%20==0)computer().refresh();}
 public ItemStack quickMoveStack(Player p,int index){return ItemStack.EMPTY;}
}
