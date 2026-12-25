package ru.custommusic.testing;
import ru.custommusic.*;
import ru.custommusic.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.*;
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class ComputerUiSmoke {
 private static int stage,ticks,total;private static BlockPos base,stationMonitor;private static Path folder;private static ComputerScreen desktop;private static BrowserScreen browser;private static boolean bootRequested;
 private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
 private static void check(boolean yes,String message){if(!yes)throw new IllegalStateException(message);}
 private static Object field(Object target,String name)throws Exception{var f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
 private static int number(Object target,String name)throws Exception{return ((Number)field(target,name)).intValue();}
 private static java.util.List<?> windows()throws Exception{return (java.util.List<?>)field(desktop,"windows");}
 private static String page(){return "data:text/html;charset=utf-8,"+java.net.URLEncoder.encode("<html><body style='background:#18382f;color:#f6e6c7;font:24px Arial;padding:24px'><h1>Multimedia Computer</h1><p>Existing Chromium browser inside a desktop window.</p><button onclick=\"this.textContent='JavaScript OK'\">JavaScript ready</button></body></html>",java.nio.charset.StandardCharsets.UTF_8).replace("+","%20");}
 private static void capture(Minecraft mc,String name)throws Exception{try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(folder.resolve(name+".png"));}}
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){if(!Boolean.getBoolean("custommusic.computerSmoke"))return;var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null||mc.getOverlay()!=null||mc.getSingleplayerServer()==null)return;
  try{if(++total>1600)throw new IllegalStateException("Computer smoke timeout stage "+stage);if(stage==0){ClientModelChecks.verify(mc);folder=mc.gameDirectory.toPath().resolve("computer-captures-"+mc.options.languageCode);Files.createDirectories(folder);base=mc.player.blockPosition().offset(1,0,1);stationMonitor=base.west();mc.getSingleplayerServer().execute(()->{var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());var l=p.serverLevel();var tower=CustomMusic.COMPUTER_TOWER.get();var towerState=tower.defaultBlockState().setValue(ComputerBlock.FACING,net.minecraft.core.Direction.EAST);
     var monitor=CustomMusic.COMPUTER_MONITOR.get();var monitorState=monitor.defaultBlockState();
     p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,net.minecraft.world.item.ItemStack.EMPTY);
     l.setBlockAndUpdate(base,towerState);tower.setPlacedBy(l,base,towerState,p,net.minecraft.world.item.ItemStack.EMPTY);
     l.setBlockAndUpdate(stationMonitor,monitorState);monitor.setPlacedBy(l,stationMonitor,monitorState,p,net.minecraft.world.item.ItemStack.EMPTY);l.setBlockAndUpdate(base.east(),CustomMusic.AUDIO_CABLE.get().defaultBlockState());l.setBlockAndUpdate(base.east(2),CustomMusic.PLAYER.get().defaultBlockState());var player=(MusicEntity)l.getBlockEntity(base.east(2));var disc=new net.minecraft.world.item.ItemStack(CustomMusic.DISC.get());DiscData.write(disc,java.util.UUID.randomUUID().toString(),"Desktop demo",60000);player.setItem(0,disc);var c=(ComputerEntity)l.getBlockEntity(base);c.owner=p.getUUID();c.theme=0;c.home="https://www.radio-browser.info/";c.sync();});stage=90;ticks=0;return;}
   if(stage==90){
    if(!(mc.level.getBlockEntity(base) instanceof ComputerEntity tower)||!tower.isTower()||
       !(mc.level.getBlockEntity(stationMonitor) instanceof ComputerMonitorEntity monitor)||!mc.player.getMainHandItem().isEmpty())return;
    check(!tower.powered&&monitor.station()==null,"Fresh client sees unassembled powerless workstation");
    // Client action -> normal server use -> actual extended open-menu message.
    mc.gameMode.useItemOn(mc.player,net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.phys.BlockHitResult(stationMonitor.getCenter(),net.minecraft.core.Direction.NORTH,stationMonitor,false));
    stage=1;ticks=0;return;
   }
   if(!(mc.screen instanceof ComputerScreen screen))return;desktop=screen;if(++ticks<25)return;
   if(stage==1){
    var tower=desktop.getMenu().computer();
    if(tower==null)return; // Permit ordinary network delay, not a permanently stale pair.
    check(tower.isTower()&&mc.level.getBlockEntity(stationMonitor) instanceof ComputerMonitorEntity monitor&&monitor.station()==tower,"Actual client menu belongs to exact paired workstation");
    if(!tower.powered){if(!bootRequested){bootRequested=true;mc.gameMode.handleInventoryButtonClick(desktop.getMenu().containerId,0);}return;}
    check(mc.level.getBlockState(stationMonitor).getValue(ComputerMonitorBlock.ON),"Physical monitor powers on after actual desktop control");check(CustomMusic.TAB.get().row()==net.minecraft.world.item.CreativeModeTab.Row.TOP,"Creative tab row");net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(),true,mc.level.registryAccess());check(CustomMusic.TAB.get().getDisplayItems().size()==CustomMusic.ITEMS.getEntries().size()-3&&CustomMusic.TAB.get().getDisplayItems().stream().noneMatch(i->i.is(CustomMusic.COMPUTER_ITEM.get())||i.is(CustomMusic.TRANSMITTER_ITEM.get())||i.is(CustomMusic.WIRELESS_RECEIVER_ITEM.get()))&&CustomMusic.TAB.get().getDisplayItems().stream().anyMatch(i->i.is(CustomMusic.RECEIVER.get())),"Creative tab omits only retired devices, not the ordinary receiver");check(!net.minecraft.network.chat.Component.translatable("computer.custommusic.app.music").getString().contains("computer.custommusic"),"Missing desktop translation");capture(mc,"01-desktop");desktop.launch(ComputerScreen.App.MUSIC);stage=2;ticks=0;return;}
   if(stage==2){check(windows().size()==1,"Music window missing");capture(mc,"02-music");desktop.launch(ComputerScreen.App.DEVICES);stage=3;ticks=0;return;}
   if(stage==3){check(windows().size()==2&&desktop.getMenu().computer().devices.size()>0,"Device list missing");Object w=windows().getLast();int x=number(w,"x"),y=number(w,"y"),width=number(w,"w");desktop.mouseClicked(x+20,y+8,0);desktop.mouseDragged(x+8,y+8,0,-12,0);desktop.mouseReleased(x+8,y+8,0);check(number(w,"x")!=x,"Window did not drag");x=number(w,"x");y=number(w,"y");desktop.mouseClicked(x+width-30,y+8,0);check((boolean)field(w,"minimized"),"Window did not minimize");desktop.launch(ComputerScreen.App.DEVICES);check(!(boolean)field(w,"minimized"),"Taskbar did not restore window");capture(mc,"03-devices");desktop.launch(ComputerScreen.App.SETTINGS);stage=4;ticks=0;return;}
   if(stage==4){Object w=windows().getLast();int x=number(w,"x"),y=number(w,"y");((net.minecraft.client.gui.components.EditBox)field(desktop,"home")).setValue("https://example.org/");desktop.mouseClicked(x+20,y+28+42+8,0);desktop.mouseClicked(x+20,y+28+68+8,0);stage=5;ticks=0;return;}
   if(stage==5){check(desktop.getMenu().computer().home.equals("https://example.org/")&&desktop.getMenu().computer().theme==1,"Settings did not reach server");capture(mc,"04-settings");desktop.launchBrowser(page());stage=6;ticks=0;return;}
   if(stage==6){browser=desktop.embeddedBrowser();if(browser==null||!browser.hasBrowser()||browser.browserTextureId()<=0||browser.isBrowserLoading())return;capture(mc,"05-browser-window");browser.onClose();check(mc.screen==desktop&&desktop.embeddedBrowser()==null,"Embedded browser closed the desktop");desktop.launchBrowser(page());stage=7;ticks=0;return;}
   if(stage==7){
    browser=desktop.embeddedBrowser();if(browser==null||!browser.hasBrowser())return;
    var id=mc.player.getUUID();
    mc.getSingleplayerServer().execute(()->{
     var player=mc.getSingleplayerServer().getPlayerList().getPlayer(id);
     player.closeContainer();
     if(player.serverLevel().getBlockEntity(base) instanceof ComputerEntity c)player.openMenu(c,base);
    });
    stage=8;ticks=0;return;
   }
   if(stage==8){
    desktop.launch(ComputerScreen.App.BROWSER);
    check(desktop.embeddedBrowser()==browser,"Closing and reopening GUI destroyed browser instance");
    check(browser.hasBrowser()&&browser.tabCount()==1,"Browser surface or tab lost after reopening GUI");
    capture(mc,"06-browser-restored");
    desktop.mouseClicked(20,desktop.height-12,0);stage=9;ticks=0;return;
   }
   if(stage==9){check(!desktop.getMenu().computer().powered&&desktop.embeddedBrowser()==null&&windows().isEmpty(),"Power off did not close applications/browser");capture(mc,"07-powered-off");Files.writeString(folder.resolve("result.txt"),"PASS: desktop UI, music/devices, Chromium surface, explicit close, preserve browser object and tabs across container GUI close/reopen, shutdown release. Two live network clients remain manual.");LOG.info("COMPUTER_UI_SMOKE PASS locale={}",mc.options.languageCode);stage=10;mc.stop();}
  }catch(Exception e){LOG.error("COMPUTER_UI_SMOKE FAIL",e);try{Files.writeString(mc.gameDirectory.toPath().resolve("computer-failure.txt"),e.toString());}catch(Exception ignored){}stage=9;mc.stop();}
 }
}
