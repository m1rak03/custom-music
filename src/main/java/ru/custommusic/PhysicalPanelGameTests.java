package ru.custommusic;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.*;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import ru.custommusic.PhysicalPanelLayout.*;
import static ru.custommusic.PhysicalPanelLayout.*;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class PhysicalPanelGameTests {
 private static class Actor extends ServerPlayer {
  Actor(ServerLevel l,BlockPos at){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"PanelUser"),ClientInformation.createDefault());setPos(at.getCenter());}
  @Override public boolean hasDisconnected(){return false;}
  @Override public void displayClientMessage(net.minecraft.network.chat.Component m,boolean overlay){}
 }
 private static Vec3 vec(BlockPos at,Point p){return new Vec3(at.getX()+p.x(),at.getY()+p.y(),at.getZ()+p.z());}
 private static BlockHitResult topHit(ServerLevel l,BlockPos at,Direction facing,double u,double d){
  Facing f=Facing.valueOf(facing.name());
  return l.getBlockState(at).getShape(l,at).clip(vec(at,top(f,u,d,16)),vec(at,top(f,u,d,0)),at);
 }
 private static BlockHitResult frontHit(ServerLevel l,BlockPos at,Direction facing,double u,double y){
  Facing f=Facing.valueOf(facing.name());return l.getBlockState(at).getShape(l,at).clip(vec(at,front(f,u,y,-1)),vec(at,front(f,u,y,16)),at);
 }
 @GameTest(template="test_empty",batch="physical_panel_cinema_facing") public static void physicalCinemaKnobsActuallyReachFourOrientedModels(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,1,2));var block=CustomMusic.CINEMA.get();var p=new Actor(l,at);
  p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(Items.TORCH));
  for(var f:Direction.Plane.HORIZONTAL){l.setBlockAndUpdate(at,block.defaultBlockState().setValue(CinemaControllerBlock.FACING,f));var c=(CinemaControllerEntity)l.getBlockEntity(at);c.owner=p.getUUID();c.showLight=3;c.setIdleLevel(8);c.applyLight();
   var s=l.getBlockState(at);var show=topHit(l,at,f,SHOW.u(),SHOW.v());h.assertTrue(show!=null&&PhysicalPanelControls.cinemaHit(s,at,show,false)==Action.SHOW,"Actual selected top show knob "+f);
   block.useWithoutItem(s,l,at,p,show);h.assertTrue(c.showLight==4&&c.idleLight==8,"Real oriented click only adjusts show preset");
   s=l.getBlockState(at);var idle=topHit(l,at,f,IDLE.u(),IDLE.v());h.assertTrue(idle!=null&&PhysicalPanelControls.actualClick(p,at,idle),"Physical click within actual eye reach");block.useWithoutItem(s,l,at,p,idle);h.assertTrue(c.idleLight==9&&l.getBlockState(at).getValue(CinemaControllerBlock.POWER)==9&&!c.running,"Idle control writes actual configured redstone output");
   var bezel=topHit(l,at,f,11,11);h.assertTrue(bezel!=null&&PhysicalPanelControls.cinemaHit(l.getBlockState(at),at,bezel,false)==Action.GUI,"Any ordinary area remains GUI");
  }h.succeed();
 }
 @GameTest(template="test_empty",batch="physical_panel_cinema_roles") public static void admissionNeverBypassedByPhysicalRegulators(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,1,2));var block=CustomMusic.CINEMA.get();l.setBlockAndUpdate(at,block.defaultBlockState());var c=(CinemaControllerEntity)l.getBlockEntity(at);var owner=new Actor(l,at);var guest=new Actor(l,at);var host=new Actor(l,at);c.owner=owner.getUUID();
  var om=new CinemaControllerMenu(2,owner.getInventory(),at);owner.containerMenu=om;var gm=new CinemaControllerMenu(3,guest.getInventory(),at);guest.containerMenu=gm;var hm=new CinemaControllerMenu(4,host.getInventory(),at);host.containerMenu=hm;
  h.assertTrue(om.clickMenuButton(owner,50)&&gm.clickMenuButton(guest,51)&&om.clickMenuButton(owner,52)&&om.clickMenuButton(owner,53)&&gm.clickMenuButton(guest,51),"Real claimed guest admission");
  int level=c.showLight;h.assertTrue(!PhysicalPanelControls.cinema(guest,c,l.getBlockState(at),Action.SHOW,false)&&c.showLight==level,"Guest has no physical light authority");
  h.assertTrue(hm.clickMenuButton(host,51),"Host requests");om.clickMenuButton(owner,52); // admission had cleared its prior selection
  var pending=c.tickets.book.find(host.getUUID());h.assertTrue(pending!=null&&c.tickets.book.change(pending,CinemaTicketBook.HOST)!=null&&hm.clickMenuButton(host,51)&&c.tickets.role(c,host)==CinemaTickets.HOST,"Explicitly claimed live host paper");
  h.assertTrue(PhysicalPanelControls.cinema(host,c,l.getBlockState(at),Action.SHOW,false)&&c.showLight==level+1,"Host may turn the original light control");
  for(int i=0;i<host.getInventory().getContainerSize();i++)if(host.getInventory().getItem(i).is(Items.PAPER))host.getInventory().getItem(i).setCount(0);
  h.assertTrue(!PhysicalPanelControls.cinema(host,c,l.getBlockState(at),Action.SHOW,false)&&PhysicalPanelControls.cinema(owner,c,l.getBlockState(at),Action.SHOW,true)&&c.showLight==level,"Revoked/removed physical ticket immediately denies knobs; owner reversal still works");
  owner.setPos(at.getCenter().add(7,0,0));var hit=topHit(l,at,Direction.NORTH,SHOW.u(),SHOW.v());h.assertTrue(!PhysicalPanelControls.actualClick(owner,at,hit),"Menu range is not enough for a distant physical press");
  h.assertTrue(!c.running&&c.programPhase()==0&&c.target()==null,"No play, schedule or source mutation");h.succeed();
 }
 @GameTest(template="test_empty",batch="physical_panel_all_displays") public static void eachCabinetActualButtonHitsAndMenuFallback(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,1,2));var actor=new Actor(l,at);actor.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
  for(var type:DisplayType.values())for(var f:Direction.Plane.HORIZONTAL){
   var block=CustomMusic.DISPLAYS.get(type).get();l.setBlockAndUpdate(at,block.defaultBlockState().setValue(DisplayBlock.FACING,f));var d=(DisplayEntity)l.getBlockEntity(at);d.owner=actor.getUUID();d.enabled=true;d.brightness=80;d.aspect=0;
   d.sharedVideo.source("storage:"+UUID.randomUUID(),0);UUID session=d.sharedVideo.session();long rev=d.sharedVideo.revision();var s=l.getBlockState(at);
   var bright=frontHit(l,at,f,BRIGHTNESS.u(),BRIGHTNESS.v());h.assertTrue(bright!=null&&PhysicalPanelControls.displayHit(block,s,at,bright,false)==Action.BRIGHTNESS,"Front hit "+type+"/"+f);
   block.useWithoutItem(s,l,at,actor,bright);h.assertTrue(d.brightness==90,"Physical brightness uses real state");
   var aspect=frontHit(l,at,f,ASPECT.u(),ASPECT.v());block.useWithoutItem(s,l,at,actor,aspect);h.assertTrue(d.aspect==1,"Actual ratio stepped");
   var power=frontHit(l,at,f,POWER.u(),POWER.v());block.useWithoutItem(s,l,at,actor,power);h.assertTrue(!d.enabled&&rev==d.sharedVideo.revision()&&session.equals(d.sharedVideo.session())&&d.sharedVideo.mode()==SharedPlayback.STOPPED,"Power changes only screen, never playback source");
   var screen=frontHit(l,at,f,8,7);h.assertTrue(screen!=null&&PhysicalPanelControls.displayHit(block,s,at,screen,false)==Action.GUI,"Screen opens the original menu");
   var menu=new DisplayMenu(7,actor.getInventory(),at);actor.containerMenu=menu;h.assertTrue(menu.clickMenuButton(actor,2)&&d.brightness==100,"Existing GUI settings still work after physical interactions");
   d.sharedVideo.command(SharedPlayback.PLAYING,0,1);d.sharedVideo.pauseForDistance(2);h.assertTrue(d.sharedVideo.autoPaused()&&!PhysicalPanelControls.display(actor,d,s,Action.POWER,false)&&!d.enabled,"Physical power on must not make a distance-paused session eligible for automatic viewer resume");
   l.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());h.assertTrue(!PhysicalPanelControls.display(actor,d,s,Action.POWER,false),"A removed entity never accepts late physical command");
  }h.succeed();
 }
}
