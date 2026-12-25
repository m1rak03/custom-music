package ru.custommusic.testing;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.crafting.RecipeType;
import ru.custommusic.*;
import ru.custommusic.network.*;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public class CableGameTests {
    private static void wire(GameTestHelper h,BlockPos pos){h.getLevel().setBlockAndUpdate(pos,CustomMusic.AUDIO_CABLE.get().defaultBlockState());}
    @GameTest(template="test_empty")
    public static void branchedNetworksTwoThroughTen(GameTestHelper h){
        var level=h.getLevel();BlockPos base=h.absolutePos(new BlockPos(1,1,1));level.setBlockAndUpdate(base,CustomMusic.PLAYER.get().defaultBlockState());
        for(int i=0;i<10;i++){wire(h,base.offset(i,0,1));level.setBlockAndUpdate(base.offset(i,0,2),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());AudioNetworks.flush(level);if(i>=1)for(int n=0;n<=i;n++){var speaker=(SpeakerEntity)level.getBlockEntity(base.offset(n,0,2));h.assertTrue(base.equals(speaker.source)&&speaker.sourceEntity()!=null,"Connected network size "+(i+1));}}
        long before=AudioNetworks.traversals(level);for(int i=0;i<100;i++)AudioNetworks.flush(level);h.assertTrue(before==AudioNetworks.traversals(level),"Idle ticks cannot retraverse graph");
        level.removeBlock(base.offset(5,0,1),false);AudioNetworks.flush(level);for(int i=0;i<10;i++){var s=(SpeakerEntity)level.getBlockEntity(base.offset(i,0,2));h.assertTrue((s.sourceEntity()!=null)==(i<5),"Split routes only reachable speakers");}
        wire(h,base.offset(5,0,1));AudioNetworks.flush(level);h.assertTrue(((SpeakerEntity)level.getBlockEntity(base.offset(9,0,2))).sourceEntity()!=null,"Rejoined branch restores automatically");h.succeed();
    }
    @GameTest(template="test_empty")
    public static void cableConnectsOnAllSixSides(GameTestHelper h){BlockPos base=h.absolutePos(new BlockPos(1,2,1));wire(h,base);for(Direction d:Direction.values())h.getLevel().setBlockAndUpdate(base.relative(d),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());for(Direction d:Direction.values())h.assertTrue(h.getLevel().getBlockState(base).getValue(AudioCableBlock.CONNECTIONS.get(d)),"Cable port "+d);h.getLevel().removeBlock(base.north(),false);h.assertTrue(!h.getLevel().getBlockState(base).getValue(AudioCableBlock.CONNECTIONS.get(Direction.NORTH)),"Removed endpoint updates model");h.succeed();}
    @GameTest(template="test_empty")
    public static void unloadingAndReloadingRebuildsSavedTopology(GameTestHelper h){var level=h.getLevel();BlockPos base=h.absolutePos(new BlockPos(1,1,1));level.setBlockAndUpdate(base,CustomMusic.PLAYER.get().defaultBlockState());wire(h,base.east());level.setBlockAndUpdate(base.east(2),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());AudioNetworks.flush(level);var speaker=(SpeakerEntity)level.getBlockEntity(base.east(2));speaker.preferredSource=base;var tag=speaker.saveWithoutMetadata(level.registryAccess());var restored=new SpeakerEntity(speaker.getBlockPos(),speaker.getBlockState());restored.loadWithComponents(tag,level.registryAccess());h.assertTrue(base.equals(restored.preferredSource)&&restored.autoConnect,"Network preference persists");
        var chunk=level.getChunkAt(base);AudioNetworks.reindexForTest(level,chunk,false);AudioNetworks.reindexForTest(level,chunk,true);h.assertTrue(base.equals(speaker.source)&&speaker.sourceEntity()!=null,"Chunk indexing restores routes from saved blocks");h.succeed();}
    @GameTest(template="test_empty",batch="audio_source_isolated")
    public static void sourceChangesPropagateWithoutTopologyTraversal(GameTestHelper h){var l=h.getLevel();BlockPos base=h.absolutePos(new BlockPos(1,1,1));l.setBlockAndUpdate(base,CustomMusic.PLAYER.get().defaultBlockState());wire(h,base.east());l.setBlockAndUpdate(base.east(2),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());AudioNetworks.flush(l);long before=AudioNetworks.traversals(l);var music=(MusicEntity)l.getBlockEntity(base);music.action(6,9);AudioNetworks.flush(l);var speaker=(SpeakerEntity)l.getBlockEntity(base.east(2));h.assertTrue(speaker.getUpdateTag(l.registryAccess()).getCompound("SourceData").getInt("bassDb")==9,"Remote state is synchronized");h.assertTrue(before==AudioNetworks.traversals(l),"Playback updates reuse graph cache");h.succeed();}
    @GameTest(template="test_empty",batch="audio_source_isolated")
    public static void switchedAndDisconnectedSpeakerFollowsOnlyCurrentSource(GameTestHelper h){
        var l=h.getLevel();var base=h.absolutePos(new BlockPos(1,1,1));var other=base.east(2);
        l.setBlockAndUpdate(base,CustomMusic.PLAYER.get().defaultBlockState());wire(h,base.east());
        l.setBlockAndUpdate(other,CustomMusic.PLAYER.get().defaultBlockState());
        var at=base.east().south();l.setBlockAndUpdate(at,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());AudioNetworks.flush(l);
        var speaker=(SpeakerEntity)l.getBlockEntity(at);var first=speaker.sourceEntity();
        h.assertTrue(first!=null,"Initial connected source");
        speaker.cycleSource();var second=speaker.sourceEntity();h.assertTrue(second!=null&&second!=first,"Current source switched");
        second.action(6,7);AudioNetworks.flush(l);
        h.assertTrue(speaker.getUpdateTag(l.registryAccess()).getCompound("SourceData").getInt("bassDb")==7,"New subscription receives source state");
        first.action(6,9);AudioNetworks.flush(l);
        h.assertTrue(speaker.sourceEntity()==second&&speaker.getUpdateTag(l.registryAccess()).getCompound("SourceData").getInt("bassDb")==7,"Previous subscription removed");
        AudioNetworks.disconnect(speaker);second.action(6,12);AudioNetworks.flush(l);
        h.assertTrue(speaker.sourceEntity()==null&&!speaker.getUpdateTag(l.registryAccess()).contains("SourceData"),"Disconnected output no longer receives either source");
        h.succeed();
    }
    @GameTest(template="test_empty")
    public static void cableHasEngineeringRecipeOnly(GameTestHelper h){var m=h.getLevel().getRecipeManager();h.assertTrue(m.byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"audio_cable")).orElseThrow().value() instanceof EngineeringRecipe,"Cable recipe registered");h.assertTrue(m.getAllRecipesFor(RecipeType.CRAFTING).stream().noneMatch(r->r.value().getResultItem(h.getLevel().registryAccess()).is(CustomMusic.AUDIO_CABLE_ITEM.get())),"No workbench recipe");h.succeed();}
    @GameTest(template="test_empty")
    public static void unloadedSourceChunkDisconnectsLoadedSpeaker(GameTestHelper h){
        var level=h.getLevel();BlockPos origin=h.absolutePos(new BlockPos(1,1,1));BlockPos source=new BlockPos((origin.getX()&~15)+15,origin.getY(),origin.getZ());level.setBlockAndUpdate(source,CustomMusic.PLAYER.get().defaultBlockState());wire(h,source.east());level.setBlockAndUpdate(source.east(2),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());AudioNetworks.flush(level);var speaker=(SpeakerEntity)level.getBlockEntity(source.east(2));h.assertTrue(speaker.sourceEntity()!=null,"Cross-chunk network connected");var chunk=level.getChunkAt(source);AudioNetworks.reindexForTest(level,chunk,false);h.assertTrue(speaker.sourceEntity()==null,"Loaded output stops when source chunk unloads");AudioNetworks.reindexForTest(level,chunk,true);h.assertTrue(source.equals(speaker.source)&&speaker.sourceEntity()!=null,"Source reload restores graph");h.succeed();
    }}
