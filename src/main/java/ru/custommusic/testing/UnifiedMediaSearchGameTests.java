package ru.custommusic.testing;
import java.util.*;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.*;
import ru.custommusic.*;
import ru.custommusic.UnifiedMediaSearch.*;
import ru.custommusic.UnifiedMediaSearchNetwork.*;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class UnifiedMediaSearchGameTests{
    private static final class Actor extends ServerPlayer{
        boolean spectator;
        Actor(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"MediaFinder"),ClientInformation.createDefault());}
        @Override public boolean isSpectator(){return spectator;}
    }
    @GameTest(template="test_empty",batch="unified_media_search")
    public static void scopedComputerAndBoundedTypedMetadataCodec(GameTestHelper h){
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(2,1,2));
        level.setBlockAndUpdate(pos,CustomMusic.COMPUTER.get().defaultBlockState());var pc=(ComputerEntity)level.getBlockEntity(pos);pc.powered=true;
        var actor=new Actor(level);actor.setPos(pos.getCenter());actor.containerMenu=new ComputerMenu(8,actor.getInventory(),pos);
        var audio=new Ref(UUID.randomUUID(),Kind.AUDIO);var video=new Ref(audio.id(),Kind.VIDEO);
        var q=new Request(pos,pc.id,8,123,0,new Query("demo",List.of(audio,video),Kind.AUDIO));
        h.assertTrue(UnifiedMediaSearchNetwork.authorized(actor,q),"Current nearby controller");
        h.assertTrue(!UnifiedMediaSearchNetwork.authorized(actor,new Request(pos,pc.id,9,123,0,q.query())),"Stale menu denied");
        pc.powered=false;h.assertTrue(!UnifiedMediaSearchNetwork.authorized(actor,q),"Unpowered denied");pc.powered=true;
        actor.spectator=true;h.assertTrue(!UnifiedMediaSearchNetwork.authorized(actor,q),"Spectator denied");actor.spectator=false;
        actor.setPos(pos.offset(100,0,0).getCenter());h.assertTrue(!UnifiedMediaSearchNetwork.authorized(actor,q),"Distant player denied");
        var r=new Result(pos,pc.id,8,123,true,new Page(0,1,List.of(new Row(audio,"demo",true))));
        var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),level.registryAccess());
        try{
            Request.CODEC.encode(b,q);h.assertTrue(q.equals(Request.CODEC.decode(b))&&b.readableBytes()==0,"Bounded typed reference request");
            Result.CODEC.encode(b,r);h.assertTrue(r.equals(Result.CODEC.decode(b))&&b.readableBytes()==0,"Metadata only page round trip");
            boolean rejected=false;try{Result.CODEC.encode(b,new Result(pos,pc.id,8,123,true,new Page(0,2,List.of(new Row(audio,"a",true),new Row(audio,"b",true)))));Result.CODEC.decode(b);}catch(IllegalArgumentException invalid){rejected=true;}
            h.assertTrue(rejected,"Duplicate references rejected");
        }finally{b.release();}
        h.succeed();
    }
}
