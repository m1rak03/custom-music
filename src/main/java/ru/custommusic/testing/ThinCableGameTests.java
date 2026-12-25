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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.ClipContext;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import ru.custommusic.*;
import ru.custommusic.network.*;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class ThinCableGameTests {
    private static final class CableActor extends FakePlayer {
        String feedback="";
        CableActor(net.minecraft.server.level.ServerLevel level) {
            super(level,new GameProfile(UUID.randomUUID(),"CablePullTest"));
        }
        @Override public void displayClientMessage(Component message,boolean actionBar) {
            feedback=message.getContents() instanceof TranslatableContents t
                ? t.getKey() + " " + java.util.Arrays.toString(t.getArgs()) : message.getString();
        }
    }
    private static CableActor actor(GameTestHelper h,BlockPos start,boolean media,boolean creative,int count) {
        var p=new CableActor(h.getLevel());
        p.getAbilities().mayBuild=true;p.getAbilities().instabuild=creative;
        p.setPos(start.getX()+1.5,start.getY()+.125,start.getZ()+2.75);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(media?CustomMusic.MEDIA_CABLE_ITEM.get():CustomMusic.AUDIO_CABLE_ITEM.get(),count));
        return p;
    }
    private static void press(FakePlayer p,BlockPos support,Direction face){
        var target=support.getCenter().add(Vec3.atLowerCornerOf(face.getNormal()).scale(.499));
        p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.tickCount+=4;CablePull.press(p);
    }
    /** Drive the actual pick and key press. FakePlayer normally discards feedback. */
    private static void assertPress(GameTestHelper h,CableActor p,BlockPos support,Direction face,String expected) {
        var target=support.getCenter().add(Vec3.atLowerCornerOf(face.getNormal()).scale(.499));
        p.lookAt(EntityAnchorArgument.Anchor.EYES,target);
        double reach=Math.min(16,p.blockInteractionRange());
        var rayStart=BlockPos.containing(p.getEyePosition());
        var rayEnd=BlockPos.containing(p.getEyePosition().add(p.getViewVector(1).scale(reach)));
        var low=new BlockPos(Math.min(rayStart.getX(),rayEnd.getX())-1,Math.min(rayStart.getY(),rayEnd.getY())-1,Math.min(rayStart.getZ(),rayEnd.getZ())-1);
        var high=new BlockPos(Math.max(rayStart.getX(),rayEnd.getX())+1,Math.max(rayStart.getY(),rayEnd.getY())+1,Math.max(rayStart.getZ(),rayEnd.getZ())+1);
        h.assertTrue(p.serverLevel().hasChunksAt(low,high),"Fixture's full server ray must be in loaded chunks: "+low+" .. "+high+" eye="+p.getEyePosition()+" reach="+reach);
        var picked=p.pick(reach,1,false);
        h.assertTrue(picked instanceof BlockHitResult hit&&hit.getType()==HitResult.Type.BLOCK
            &&hit.getBlockPos().equals(support)&&hit.getDirection()==face,
            "Fixture pick expected "+support+" "+face+"; got "+picked.getType()+" at "+picked.getLocation()
                +(picked instanceof BlockHitResult actual?" block="+actual.getBlockPos()+" side="+actual.getDirection():"")
                +" eye="+p.getEyePosition()+" reach="+p.blockInteractionRange());
        p.feedback="";p.tickCount+=4;CablePull.press(p);
        h.assertTrue(p.feedback.startsWith("cablepull.custommusic."+expected+" "),
            "Server expected "+expected+"; got "+p.feedback+"; support="+support+" eye="+p.getEyePosition()
                +" reach="+p.blockInteractionRange());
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
    /** Observe the real collider before the actual second placement event. */
    public static final class SelfSightProbe {
        private final CableActor actor;private final BlockPos first;
        boolean blockedByFirst;
        SelfSightProbe(CableActor actor,BlockPos first){this.actor=actor;this.first=first;}
        @SubscribeEvent public void onUse(PlayerInteractEvent.RightClickBlock e){
            if(e.getEntity()!=actor||!e.getPos().equals(first)||e.getFace()!=Direction.EAST)return;
            var ray=actor.serverLevel().clip(new ClipContext(actor.getEyePosition(),first.east().getCenter(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor));
            blockedByFirst=ray.getType()==HitResult.Type.BLOCK&&ray.getBlockPos().equals(first);
        }
    }
    @GameTest(template="test_empty",batch="r3_thin")
    public static void confirmedCablePullCannotBeBlockedByItsOwnFirstSegment(GameTestHelper h){
        // test_empty is 5×5×5. Keep both paths, supports and player within its region.
        var level=h.getLevel();var start=h.absolutePos(new BlockPos(1,2,1));
        for(boolean media:new boolean[]{false,true}){
            var at=media?start.south(2):start;floor(h,at);
            var actor=actor(h,at,media,false,4);
            // Eye ray is collinear with the middle of all three 1/16th cable centres.
            // Before placing, no collider is on the line. The first placed segment
            // alone would block the normal ray to positions two and three.
            actor.setPos(at.getX()-.65,at.getY()+.5-actor.getEyeHeight(),at.getZ()+.5);
            var eye=actor.getEyePosition();
            h.assertTrue(Math.abs(eye.y-(at.getY()+.5))<1e-6&&Math.abs(eye.z-(at.getZ()+.5))<1e-6,
                "Fixture must put the actual eye on the cable-centre ray: "+eye+" at="+at);
            for(int i=0;i<3;i++){
                var cell=at.east(i);
                var ray=level.clip(new ClipContext(eye,cell.getCenter(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor));
                h.assertTrue(ray.getType()==HitResult.Type.MISS,"Fixture sight before placing must be clear: cell="+cell
                    +" obstruction="+ray.getBlockPos()+" state="+level.getBlockState(ray.getBlockPos()));
            }
            assertPress(h,actor,at.below(),Direction.UP,"start");
            assertPress(h,actor,at.east(2).below(),Direction.UP,"preview");
            h.assertTrue(level.getBlockState(at).isAir()&&actor.getMainHandItem().getCount()==4,"Preview remains side effect free");
            var probe=new SelfSightProbe(actor,at);
            NeoForge.EVENT_BUS.register(probe);
            try{assertPress(h,actor,at.east(2).below(),Direction.UP,"result");}
            finally{NeoForge.EVENT_BUS.unregister(probe);}
            h.assertTrue(actor.feedback.equals("cablepull.custommusic.result [3, 3]"),"Server must confirm exactly three placements: "+actor.feedback);
            h.assertTrue(probe.blockedByFirst,"Unmodified vanilla COLLIDER ray to the second cell must hit the first actual placed cable");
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
