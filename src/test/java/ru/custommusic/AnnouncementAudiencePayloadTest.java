package ru.custommusic;
import java.util.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class AnnouncementAudiencePayloadTest {
 @Test void invitationAndNumericalMixRoundTripWithoutAnyMediaOrTopologyPayload(){
  var token=UUID.randomUUID();var lease=UUID.randomUUID();var source=UUID.randomUUID();
  var req=AnnouncementAudienceNetwork.Request.join(5,token);
  var reply=new AnnouncementAudienceNetwork.Reply(5,AnnouncementAudienceNetwork.LIST,List.of(new AnnouncementAudienceNetwork.Invitation(token,"Host_",2,300)));
  var mix=new AnnouncementAudienceNetwork.Mix(5,"minecraft:overworld",lease,source,List.of(new AnnouncementDuckingNetwork.Output(new BlockPos(1,2,3),UUID.randomUUID()),new AnnouncementDuckingNetwork.Output(new BlockPos(2,2,3),UUID.randomUUID())),300);
  var stop=new AnnouncementAudienceNetwork.Mix(0,"minecraft:overworld",lease,null,List.of(),0);
  var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
  try{
   AnnouncementAudienceNetwork.Request.CODEC.encode(buf,req);assertEquals(req,AnnouncementAudienceNetwork.Request.CODEC.decode(buf));
   AnnouncementAudienceNetwork.Reply.CODEC.encode(buf,reply);assertTrue(buf.readableBytes()<128);assertEquals(reply,AnnouncementAudienceNetwork.Reply.CODEC.decode(buf));
   AnnouncementAudienceNetwork.Mix.CODEC.encode(buf,mix);assertTrue(buf.readableBytes()<256);assertEquals(mix,AnnouncementAudienceNetwork.Mix.CODEC.decode(buf));
   AnnouncementAudienceNetwork.Mix.CODEC.encode(buf,stop);assertEquals(stop,AnnouncementAudienceNetwork.Mix.CODEC.decode(buf));assertEquals(0,buf.readableBytes());
  }finally{buf.release();}
 }
 @Test void boundsAndMalformedConsentAreRejected(){
  var id=UUID.randomUUID();var out=new AnnouncementDuckingNetwork.Output(BlockPos.ZERO,id);
  assertThrows(IllegalArgumentException.class,()->new AnnouncementAudienceNetwork.Request(1,AnnouncementAudienceNetwork.JOIN,new UUID(0,0)));
  assertThrows(IllegalArgumentException.class,()->new AnnouncementAudienceNetwork.Request(1,AnnouncementAudienceNetwork.QUERY,id));
  assertThrows(IllegalArgumentException.class,()->new AnnouncementAudienceNetwork.Mix(1,"minecraft:overworld",id,id,List.of(out),601));
  assertThrows(IllegalArgumentException.class,()->new AnnouncementAudienceNetwork.Mix(1,"minecraft:overworld",id,id,List.of(out,out),20));
  assertThrows(IllegalArgumentException.class,()->new AnnouncementAudienceNetwork.Mix(0,"minecraft:overworld",id,id,List.of(out),20));
  assertThrows(IllegalArgumentException.class,()->new AnnouncementAudienceNetwork.Invitation(id,"\nplayer",1,20));
  var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
  try{buf.writeLong(1);buf.writeByte(AnnouncementAudienceNetwork.LIST);buf.writeVarInt(AnnouncementAudienceNetwork.MAX_EVENTS+1);
   assertThrows(IllegalArgumentException.class,()->AnnouncementAudienceNetwork.Reply.CODEC.decode(buf));}
  finally{buf.release();}
 }
}
