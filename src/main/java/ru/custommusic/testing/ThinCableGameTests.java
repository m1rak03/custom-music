package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import ru.custommusic.*;
import ru.custommusic.network.*;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class ThinCableGameTests {
    private static FakePlayer actor(GameTestHelper h,BlockPos start,boolean media,boolean creative,int count) {
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"CablePullTest"));
        p.getAbilities().mayBuild=true;p.getAbilities().instabuild=creative;
        p.setPos(start.getX()+1.5,start.getY()+.125,start.getZ()+2.75);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(media?CustomMusic.MEDIA_CABLE_ITEM.get():CustomMusic.AUDIO_CABLE_ITEM.get(),count));
        return p;
    }
    private static void press(FakePlayer p,BlockPos support,Direction face){
        var target=support.getCenter().add(Vec3.atLowerCornerOf(face.getNormal()).scale(.499));
        p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.tickCount+=4;CablePull.press(p);
    }
    private static void floor(GameTestHelper h,BlockPos start){
        for(int i=0;i<3;i++){h.getLevel().setBlockAndUpdate(start.east(i).below(),Blocks.STONE.defaultBlockState());h.getLevel().removeBlock(start.east(i),false);}
    }
    private static void select(FakePlayer actor,BlockPos pos){
        press(actor,pos.below(),Direction.UP);press(actor,pos.east(2).below(),Direction.UP);
    }
    @GameTest(template="test_empty",batch="r3_thin")
    public static void shapeGeometryAcrossAllPorts(GameTestHelper h){
        var level=h.getLevel();var p=h.absolutePos(new BlockPos(2,2,2));
        for(var block:new net.minecraft.world.level.block.Block[]{CustomMusic.AUDIO_CABLE.get(),CustomMusic.MEDIA_CABLE.get()}){
            var hub=block.defaultBlockState();var center=hub.getShape(level,p).bounds();
            h.assertTrue(center.minX==7.5/16&&center.maxX==8.5/16&&center.getYsize()==1./16&&center.getZsize()==1./16,"1/16 hub keeps straight cable runs seamless");
            for(Direction d:Direction.values()){
                var shape=hub.setValue(AudioCableBlock.CONNECTIONS.get(d),true).getShape(level,p);
                var n=Vec3.atLowerCornerOf(d.getNormal());var middle=p.getCenter().add(n.scale(.375));
                Direction perpendicular=d.getAxis()==Direction.Axis.Y?Direction.EAST:Direction.UP;
                var side=Vec3.atLowerCornerOf(perpendicular.getNormal());
                var hit=shape.clip(middle.add(side.scale(.25)),middle.subtract(side.scale(.25)),p);
                h.assertTrue(hit!=null&&Math.abs(hit.getLocation().distanceTo(middle)-.5/16)<1e-6,"1/16 targetable arm "+d);
            }
        }
        h.succeed();
    }
    @GameTest(template="test_empty",batch="r3_thin")
    public static void previewThenPlaceConnectsAndConservesStacks(GameTestHelper h){
        var level=h.getLevel();var audio=h.absolutePos(new BlockPos(2,2,2));var media=audio.south(4);
        for(boolean m:new boolean[]{false,true}){
            var start=m?media:audio;floor(h,start);
            level.setBlockAndUpdate(start.west(),m?CustomMusic.COMPUTER.get().defaultBlockState():CustomMusic.PLAYER.get().defaultBlockState());
            level.setBlockAndUpdate(start.east(3),m?CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState():CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
            var p=actor(h,start,m,m,m?1:4);
            if(m){var c=(ComputerEntity)level.getBlockEntity(start.west());c.powered=true;c.owner=p.getUUID();((DisplayEntity)level.getBlockEntity(start.east(3))).owner=p.getUUID();}
            select(p,start);
            h.assertTrue(level.getBlockState(start).isAir()&&p.getMainHandItem().getCount()==(m?1:4),"Preview cannot place or debit");
            press(p,start.east(2).below(),Direction.UP);
            for(int i=0;i<3;i++){
                var state=level.getBlockState(start.east(i));
                h.assertTrue(state.is(m?CustomMusic.MEDIA_CABLE.get():CustomMusic.AUDIO_CABLE.get())&&state.getValue(AudioCableBlock.CONNECTIONS.get(Direction.WEST))&&state.getValue(AudioCableBlock.CONNECTIONS.get(Direction.EAST)),"Both existing IDs preserve routes");
            }
            h.assertTrue(p.getMainHandItem().getCount()==1,"Creative does not consume, survival consumes exactly three");
            if(m){MediaNetworks.flush(level);var display=(DisplayEntity)level.getBlockEntity(start.east(3));h.assertTrue(start.west().equals(display.computer),"Media graph discovers source across pull");}
            else {AudioNetworks.flush(level);var s=(SpeakerEntity)level.getBlockEntity(start.east(3));h.assertTrue(start.west().equals(s.source),"Audio graph discovers source across pull");}
        }h.succeed();
    }
    @GameTest(template="test_empty",batch="r3_thin")
    public static void confirmedCablePullCannotBeBlockedByItsOwnFirstSegment(GameTestHelper h){
        var level=h.getLevel();var start=h.absolutePos(new BlockPos(2,2,2));
        for(boolean media:new boolean[]{false,true}){
            var at=media?start.south(3):start;floor(h,at);
            var actor=actor(h,at,media,false,4);
            // Eye ray is collinear with the middle of all three 1/16th cable centres.
            // Before placing, no collider is on the line. The first placed segment
            // alone would block the normal ray to positions two and three.
            actor.setPos(at.getX()-.95,at.getY()+.5-actor.getEyeHeight(),at.getZ()+.5);
            select(actor,at);
            h.assertTrue(level.getBlockState(at).isAir()&&actor.getMainHandItem().getCount()==4,"Preview remains side effect free");
            press(actor,at.east(2).below(),Direction.UP);
            var block=media?CustomMusic.MEDIA_CABLE.get():CustomMusic.AUDIO_CABLE.get();
            for(int i=0;i<3;i++)h.assertTrue(level.getBlockState(at.east(i)).is(block),"Previously laid segment cannot obstruct later confirmed cell "+i);
            h.assertTrue(actor.getMainHandItem().getCount()==1,"Exactly three cable items consumed");
        }h.succeed();
    }
    public static final class PlacementGuard {
        private final FakePlayer actor;private final BlockPos denied;
        PlacementGuard(FakePlayer actor,BlockPos denied){this.actor=actor;this.denied=denied;}
        @SubscribeEvent public void onPlace(BlockEvent.EntityPlaceEvent e){if(e.getEntity()==actor&&e.getPos().equals(denied))e.setCanceled(true);}
    }
    @GameTest(template="test_empty",batch="r3_thin")
    public static void preflightAndCanceledPlaceNeverOverwriteOrDuplicate(GameTestHelper h){
        var level=h.getLevel();var start=h.absolutePos(new BlockPos(2,2,2));floor(h,start);
        var p=actor(h,start,false,false,2);select(p,start);press(p,start.east(2).below(),Direction.UP);
        h.assertTrue(level.getBlockState(start).isAir()&&p.getMainHandItem().getCount()==2,"Insufficient stack: no partial transaction");
        p=actor(h,start,false,false,5);level.setBlockAndUpdate(start.east(),Blocks.GLASS.defaultBlockState());select(p,start);press(p,start.east(2).below(),Direction.UP);
        h.assertTrue(level.getBlockState(start).isAir()&&level.getBlockState(start.east()).is(Blocks.GLASS)&&p.getMainHandItem().getCount()==5,"Occupied middle preserved");
        level.removeBlock(start.east(),false);var protectedActor=actor(h,start,false,false,5);select(protectedActor,start);
        var guard=new PlacementGuard(protectedActor,start.east());
        NeoForge.EVENT_BUS.register(guard);
        try{press(protectedActor,start.east(2).below(),Direction.UP);}finally{NeoForge.EVENT_BUS.unregister(guard);}
        h.assertTrue(level.getBlockState(start).is(CustomMusic.AUDIO_CABLE.get())&&level.getBlockState(start.east()).isAir()&&level.getBlockState(start.east(2)).isAir()&&protectedActor.getMainHandItem().getCount()==4,"Claim canceled segment 2: exactly one placed, one consumed");
        h.succeed();
    }
}
