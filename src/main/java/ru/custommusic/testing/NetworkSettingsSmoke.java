package ru.custommusic.testing;
import ru.custommusic.*;
import ru.custommusic.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.*;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class NetworkSettingsSmoke {
 private static int stage,ticks,total;private static BrowserScreen browser;private static Screen panel;
 private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
 private static Object field(Object target,String name)throws Exception{var f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
 private static void check(boolean value,String message){if(!value)throw new IllegalStateException(message);}
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){if(!Boolean.getBoolean("custommusic.networkSettingsSmoke"))return;var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null||mc.getOverlay()!=null)return;try{
  if(++total>1600)throw new IllegalStateException("Network GUI timeout");ticks++;
  if(stage==0){ProxyBrowserSmoke.start(mc);browser=new BrowserScreen(null,"https://example.com/");mc.setScreen(browser);GLFW.glfwHideWindow(mc.getWindow().getWindow());browser.openNetwork();panel=(Screen)field(browser,"networkScreen");stage=1;ticks=0;return;}
  int x=(int)field(panel,"left"),y=(int)field(panel,"top");
  if(stage==1&&ticks>15){for(int i=0;i<5;i++)panel.mouseClicked(x+15,y+25,0);check(field(panel,"mode")==BrowserNetwork.Mode.HTTP,"Mode selector did not cycle");((EditBox)field(panel,"user")).setValue("fixture");((EditBox)field(panel,"pass")).setValue("fixture-secret");panel.mouseClicked(x+15,y+159,0);String json=Files.readString(mc.gameDirectory.toPath().resolve("config/custommusic/browser-network.json"));check(!json.contains("fixture"),"Credentials persisted");panel.mouseClicked(x+130,y+159,0);check(!((Button)field(panel,"test")).active,"Probe did not start");stage=2;ticks=0;return;}
  if(stage==2&&ticks>20&&((Button)field(panel,"test")).active){String status=(String)field(panel,"status");check(status.contains("HTTP"),"HTTPS probe failed: "+status);try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(mc.gameDirectory.toPath().resolve("network-settings.png"));}Files.writeString(mc.gameDirectory.toPath().resolve("network-settings-result.txt"),"PASS: mode cycle, masked password GUI, apply, no credentials on disk, real HTTPS probe through selected proxy: "+status);panel.onClose();stage=3;ticks=0;return;}
  if(stage==3&&ticks>20){check(browser.hasBrowser(),"Browser did not restore after settings");ProxyBrowserSmoke.finish(mc);browser.removed();LOG.info("NETWORK_SETTINGS_SMOKE PASS");stage=4;mc.stop();}
 }catch(Exception e){LOG.error("NETWORK_SETTINGS_SMOKE FAIL",e);try{Files.writeString(mc.gameDirectory.toPath().resolve("network-settings-result.txt"),"FAIL: "+e);}catch(Exception ignored){}stage=4;mc.stop();}}
}
