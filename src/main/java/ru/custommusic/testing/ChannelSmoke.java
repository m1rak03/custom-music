package ru.custommusic.testing;
import ru.custommusic.*;import ru.custommusic.client.*;
import net.minecraft.client.Minecraft;import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;import net.neoforged.bus.api.SubscribeEvent;import net.neoforged.fml.common.EventBusSubscriber;import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.*;
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class ChannelSmoke {
 private static int stage,ticks,total;private static BlockPos pos;private static VideoSessions.Session session;
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){if(!Boolean.getBoolean("custommusic.channelSmoke"))return;var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null||mc.getOverlay()!=null)return;try{ticks++;if(++total>1800)throw new IllegalStateException("Channel timeout stage="+stage);
  if(stage==0){org.lwjgl.glfw.GLFW.glfwHideWindow(mc.getWindow().getWindow());pos=mc.player.blockPosition().east();mc.getSingleplayerServer().execute(()->{var player=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());var l=player.serverLevel();l.setBlockAndUpdate(pos,CustomMusic.DISPLAYS.get(DisplayType.CHANNELS).get().defaultBlockState());var d=(DisplayEntity)l.getBlockEntity(pos);d.owner=player.getUUID();d.setChannels("MDN MP4|https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4");d.sync();});stage=1;ticks=0;return;}
  if(stage==1&&ticks>30&&mc.level.getBlockEntity(pos) instanceof DisplayEntity d&&!d.channels.isEmpty()){session=VideoSessions.openChannels(d,()->mc.setScreen(null),mc.getWindow().getGuiScaledWidth(),mc.getWindow().getGuiScaledHeight());mc.setScreen(session.browser);stage=2;ticks=0;return;}
  if(stage==2&&ticks>60&&session.browser.hasBrowser()&&!session.browser.isBrowserLoading()){session.browser.runLocalVideoScript("document.querySelector('#tune').click();document.querySelector('#v').loop=true;");stage=3;ticks=0;return;}
  if(stage==3&&ticks>100&&session.frame!=null&&session.frame.valid()){try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(mc.gameDirectory.toPath().resolve("channel-player.png"));}mc.setScreen(null);stage=4;ticks=0;return;}
  if(stage==4&&ticks>30){if(!session.browser.hasBrowser()||VideoSessions.session(session.id)!=session)throw new IllegalStateException("Closing channel GUI stopped session");Files.writeString(mc.gameDirectory.toPath().resolve("channel-result.txt"),"PASS: configured HTTPS MP4 channel decoded in independent RF TV session; HLS.js included; GUI close retains session. No Russian broadcast or HLS provider was supplied/tested.");mc.stop();stage=5;}
 }catch(Exception e){try{Files.writeString(mc.gameDirectory.toPath().resolve("channel-result.txt"),"FAIL: "+e);}catch(Exception ignored){}mc.stop();stage=5;}}
}
