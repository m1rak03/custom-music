package ru.custommusic.testing;

import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import io.netty.buffer.Unpooled;
import ru.custommusic.*;
import ru.custommusic.PublicationSpaceNetwork.*;
import ru.custommusic.media.PublicationInspection.Match;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class PublicationSpaceGameTests {
 private static final class Actor extends ServerPlayer {
  boolean spectator;
  Actor(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"Publisher"),ClientInformation.createDefault());}
  @Override public boolean isSpectator(){return spectator;}
 }
 @GameTest(template="test_empty",batch="publication_space")
 public static void inspectRequiresCurrentControllerAndPoweredAnchor(GameTestHelper h){
  var l=h.getLevel();var pos=h.absolutePos(new BlockPos(2,1,2));l.setBlockAndUpdate(pos,CustomMusic.COMPUTER.get().defaultBlockState());
  var pc=(ComputerEntity)l.getBlockEntity(pos);pc.powered=true;
  var a=new Actor(l);a.setPos(pos.getCenter());a.containerMenu=new ComputerMenu(8,a.getInventory(),pos);
  var q=new Query(pos,pc.id,8,17L,true);
  h.assertTrue(PublicationSpaceNetwork.authorizedComputer(a,q)==pc,"Controller at the powered computer can inspect their own publications");
  h.assertTrue(PublicationSpaceNetwork.authorizedComputer(a,new Query(pos,UUID.randomUUID(),8,17,true))==null,"A stale replacement computer UUID is denied");
  h.assertTrue(PublicationSpaceNetwork.authorizedComputer(a,new Query(pos,pc.id,7,17,true))==null,"A stale menu is denied");
  h.assertTrue(PublicationSpaceNetwork.authorizedComputer(a,new Query(pos.east(),pc.id,8,17,true))==null,"A different position is denied");
  a.spectator=true;h.assertTrue(PublicationSpaceNetwork.authorizedComputer(a,q)==null,"Spectator is denied");a.spectator=false;
  pc.powered=false;h.assertTrue(PublicationSpaceNetwork.authorizedComputer(a,q)==null,"Unpowered devices refuse inspection");pc.powered=true;
  a.setPos(pos.offset(100,0,0).getCenter());h.assertTrue(PublicationSpaceNetwork.authorizedComputer(a,q)==null,"Moving out of range revokes inspection");h.succeed();
 }
 @GameTest(template="test_empty",batch="publication_space")
 public static void boundedReadOnlyReplyRoundTrip(GameTestHelper h){
  var pos=BlockPos.ZERO;var id=UUID.randomUUID();
  var r=new Result(pos,id,8,17,Status.SCANNED,24,4,21,3,3,1,1,List.of(new Match(1,"A.webm",7),new Match(1,"B.webm",7)));
  var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),h.getLevel().registryAccess());
  try{Result.CODEC.encode(buf,r);h.assertTrue(Result.CODEC.decode(buf).equals(r)&&buf.readableBytes()==0,"Private grouped names, sizes and bounded quota counters round trip");
   Result.CODEC.encode(buf,new Result(pos,id,8,17,Status.SCANNED,24,4,21,3,1,1,0,r.matches()));
   boolean rejected=false;try{Result.CODEC.decode(buf);}catch(IllegalArgumentException expected){rejected=true;}
   h.assertTrue(rejected,"Reject rows beyond authenticated owner counts");}
  finally{buf.release();}h.succeed();
 }
}
