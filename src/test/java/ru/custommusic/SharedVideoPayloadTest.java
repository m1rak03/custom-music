package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.util.UUID;
class SharedVideoPayloadTest {
 @Test void boundedControlAndStateRoundTripWithoutMediaBytes(){var id=UUID.randomUUID();var session=UUID.randomUUID();String url="https://example.org/movie.mp4?name="+"x".repeat(1900);var request=new SharedVideoNetwork.Request(new BlockPos(10,64,-20),id,session,42,5,url,7_200_000,12345);var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);try{SharedVideoNetwork.Request.CODEC.encode(b,request);assertTrue(b.readableBytes()<8192);assertEquals(request,SharedVideoNetwork.Request.CODEC.decode(b));assertEquals(0,b.readableBytes());var state=new SharedVideoNetwork.State("minecraft:overworld",request.pos(),id,session,42,url,url,1,0,7_200_001,12345,true,false,"");SharedVideoNetwork.State.CODEC.encode(b,state);assertTrue(b.readableBytes()<8192);var decoded=SharedVideoNetwork.State.CODEC.decode(b);assertEquals(state,decoded);assertTrue(decoded.loop());assertFalse(decoded.muted());}finally{b.release();}}
 @Test void oversizedUrlIsRejectedByCodec(){var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);try{var request=new SharedVideoNetwork.Request(BlockPos.ZERO,UUID.randomUUID(),UUID.randomUUID(),0,1,"x".repeat(2049),0,0);assertThrows(RuntimeException.class,()->SharedVideoNetwork.Request.CODEC.encode(b,request));}finally{b.release();}}
 @Test void catalogNonceAndCombinedBoundRoundTripWithoutMediaBytes(){
  var id=UUID.randomUUID();var entry=new MediaCatalogPayload.Entry(UUID.randomUUID(),"Synthetic title");
  var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
  try{
   var page=new MediaCatalogPayload(id,2047,2048,java.util.List.of(entry),"",Long.MIN_VALUE+7);
   MediaCatalogPayload.CODEC.encode(b,page);assertTrue(b.readableBytes()<2048);
   assertEquals(page,MediaCatalogPayload.CODEC.decode(b));assertEquals(0,b.readableBytes());
   var failure=new MediaCatalogPayload(id,0,0,java.util.List.of(),"command",Long.MAX_VALUE);
   MediaCatalogPayload.CODEC.encode(b,failure);assertEquals(failure,MediaCatalogPayload.CODEC.decode(b));
  }finally{b.release();}
 }
 @Test void oversizedOrImpossibleCatalogPageIsRejected(){
  var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
  try{
   var id=UUID.randomUUID();
   for(int[] bounds:new int[][]{{0,2049,0},{-1,0,0},{2,1,0},{0,8,9},{1,1,1}}){
    b.clear();b.writeUUID(id);b.writeVarInt(bounds[0]);b.writeVarInt(bounds[1]);b.writeVarInt(bounds[2]);
    assertThrows(IllegalArgumentException.class,()->MediaCatalogPayload.CODEC.decode(b));
   }
  }finally{b.release();}
 }
}
