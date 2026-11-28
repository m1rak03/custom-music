package ru.custommusic.testing;
import ru.custommusic.*;import ru.custommusic.client.*;import net.minecraft.client.Minecraft;import net.minecraft.core.BlockPos;
/** Exercises two concurrent native contexts; one source shutdown must preserve the other. */
public final class MultiSessionSmoke {
 private static VideoSessions.Session other;private static java.util.UUID id;
 public static void prepare(net.minecraft.server.level.ServerLevel l,BlockPos p,java.util.UUID owner){if(!Boolean.getBoolean("custommusic.multiSmoke"))return;l.setBlockAndUpdate(p.east(5),CustomMusic.COMPUTER.get().defaultBlockState());var c=(ComputerEntity)l.getBlockEntity(p.east(5));c.owner=owner;c.powered=true;c.sync();}
 public static void open(Minecraft mc,BlockPos p,VideoSessions.Session original){if(!Boolean.getBoolean("custommusic.multiSmoke"))return;var c=(ComputerEntity)mc.level.getBlockEntity(p.east(5));id=c.id;other=VideoSessions.open(c,()->{},480,270);if(VideoSessions.session(original.id)!=original||other==original)throw new IllegalStateException("Opening second computer replaced first session");mc.getSingleplayerServer().execute(()->{var server=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()).serverLevel();var second=(ComputerEntity)server.getBlockEntity(p.east(5));second.powered=false;second.sync();});}
 public static void verify(VideoSessions.Session original){if(!Boolean.getBoolean("custommusic.multiSmoke"))return;if(VideoSessions.session(original.id)!=original||!original.browser.hasBrowser()||VideoSessions.session(id)!=null)throw new IllegalStateException("Sessions were not independently closed");}
}
