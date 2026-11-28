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
}
