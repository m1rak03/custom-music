package ru.custommusic.testing;
import java.util.*;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.*;
import ru.custommusic.*;
import ru.custommusic.SharedCollectionLedger.*;
import ru.custommusic.SharedCollectionNetwork.*;
import static ru.custommusic.SharedCollectionNetwork.ZERO;
import ru.custommusic.UnifiedMediaSearch.*;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class SharedCollectionsGameTests{
    @GameTest(template="test_empty",batch="shared_media_collections")
    public static void persistedRolesAndCodecDoNotExposePrivateSource(GameTestHelper h){
        var l=h.getLevel();var registry=l.registryAccess();var data=SharedCollectionData.fresh();
        UUID owner=UUID.randomUUID(),viewer=UUID.randomUUID(),editor=UUID.randomUUID();
        var video=new Ref(UUID.randomUUID(),Kind.VIDEO);var audio=new Ref(UUID.randomUUID(),Kind.AUDIO);
        var row=new Row(video,"synthetic clip",false,120000);var hidden=new Row(audio,"private sound",true);
        UUID group=data.ledger().create(owner,"Friends",List.of(video,audio),Map.of(video,row,audio,hidden));
        h.assertTrue(group!=null,"Create with explicit permitted metadata");
        h.assertTrue(data.ledger().grant(owner,group,1,new Grant(viewer,"Viewer",Role.VIEWER))&&data.ledger().grant(owner,group,2,new Grant(editor,"Editor",Role.EDITOR)),"Owner assigns roles");
        var saved=data.save(new CompoundTag(),registry);var reopened=SharedCollectionData.load(saved,registry);
        h.assertTrue(reopened.writable()&&reopened.ledger().stored().equals(data.ledger().stored()),"Real SavedData NBT reload preserves roles and typed references");
        var projected=reopened.ledger().view(viewer,group,Map.of(video,row));
        h.assertTrue(projected.rows().equals(List.of(row))&&projected.grants().isEmpty()&&projected.selected().role()==Role.VIEWER,"No private audio, member lists or hidden row counts for viewer");
        var payload=new Result(BlockPos.ZERO,UUID.randomUUID(),3,42,true,projected);var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),registry);
        try{Result.CODEC.encode(b,payload);h.assertTrue(Result.CODEC.decode(b).equals(payload)&&b.readableBytes()==0,"Bounded private projection and video duration round-trip");}finally{b.release();}
        h.assertTrue(reopened.ledger().revoke(owner,group,3,viewer)&&reopened.ledger().view(viewer,group,Map.of(video,row,audio,hidden)).selected()==null,"Revocation denies the group even with independently allowed media");
        var invalid=saved.copy();invalid.putInt("schema",99);var blocked=SharedCollectionData.load(invalid,registry);
        h.assertTrue(!blocked.writable()&&blocked.save(new CompoundTag(),registry).equals(invalid),"Unknown world data preserved");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="shared_media_collections")
    public static void staleMenuAndUnpoweredComputerCannotIssueSharedEdits(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
        var c=(ComputerEntity)l.getBlockEntity(p);c.powered=true;
        var actor=new ServerPlayer(l.getServer(),l,new GameProfile(UUID.randomUUID(),"CollectionUser"),ClientInformation.createDefault());
        actor.setPos(p.getCenter());actor.containerMenu=new ComputerMenu(6,actor.getInventory(),p);
        var req=new Request(p,c.id,6,1,Action.CREATE,ZERO,0,"Shared","",ZERO,List.of());
        h.assertTrue(SharedCollectionNetwork.authorized(actor,req),"Current menu authorized");
        h.assertTrue(!SharedCollectionNetwork.authorized(actor,new Request(p,c.id,7,1,Action.CREATE,ZERO,0,"Shared","",ZERO,List.of())),"Wrong menu denied");
        c.powered=false;h.assertTrue(!SharedCollectionNetwork.authorized(actor,req),"Power loss revokes request");c.powered=true;
        actor.setPos(p.offset(100,0,0).getCenter());h.assertTrue(!SharedCollectionNetwork.authorized(actor,req),"Distant actor denied");h.succeed();
    }
}
