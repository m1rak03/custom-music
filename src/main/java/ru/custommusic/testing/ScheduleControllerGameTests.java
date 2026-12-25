package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class ScheduleControllerGameTests {
    @GameTest(template="test_empty",batch="retired_scheduler")
    public static void oldArmedSchedulerNeverOperatesTargetAndRemainsInertAfterLoad(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var target=p.east();
        var actor=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"retired-clock"));
        actor.setPos(p.south().getCenter());
        l.setBlockAndUpdate(target,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var speaker=(SpeakerEntity)l.getBlockEntity(target);speaker.enabled=true;speaker.volumePercent=85;
        var block=CustomMusic.SCHEDULE_CONTROLLER.get();
        var state=block.defaultBlockState().setValue(ScheduleControllerBlock.ARMED,true);
        h.assertTrue(state.getLightEmission()==0,"Even formerly armed saved states emit no light");
        l.setBlockAndUpdate(p,state);var clock=(ScheduleControllerEntity)l.getBlockEntity(p);
        var link=new PocketRemoteLink(actor.getUUID(),l.dimension().location(),target,speaker.placedOutputId(),PocketRemoteLink.Kind.SPEAKER);
        var legacy=clock.saveWithoutMetadata(l.registryAccess());
        legacy.putUUID("Owner",actor.getUUID());legacy.put("Link",link.save());
        legacy.putInt("DayTick",(int)Math.floorMod(l.getDayTime()+2,24000L));legacy.putBoolean("Armed",true);
        legacy.putLong("LastAttempt",-1);legacy.putBoolean("CapMode",true);legacy.putInt("Cap",1);legacy.putInt("Result",0);
        clock.loadWithComponents(legacy,l.registryAccess());
        clock.onLoad();
        h.assertTrue(block.getTicker(l,state,CustomMusic.SCHEDULE_ENTITY.get())==null,"Former tick path cannot ever execute scheduled target actions");
        var remote=new ItemStack(CustomMusic.POCKET_REMOTE.get());PocketRemoteItem.writeLink(remote,link);actor.setItemInHand(InteractionHand.MAIN_HAND,remote);
        var before=actor.containerMenu;
        for(double x:new double[]{4,8,12}){
            var hit=new BlockHitResult(new Vec3(p.getX()+x/16,p.getY()+.4,p.getZ()+13./16),Direction.UP,p,false);
            h.assertTrue(!state.useWithoutItem(l,actor,hit).consumesAction()&&actor.containerMenu==before,"Legacy knob/switch/blank area cannot open a menu or mutate");
        }
        h.assertTrue(clock.getUpdateTag(l.registryAccess()).isEmpty()&&!clock.triggerEvent(55,1),"No secret data or old knob event accepted by client");
        h.runAfterDelay(5,()->{
            h.assertTrue(speaker.enabled&&speaker.volumePercent==85,"Persisted schedule and linked target have no effect");
            h.assertTrue(!l.getBlockState(p).getValue(ScheduleControllerBlock.ARMED),"Old powered indicator normalized");
            var saved=clock.saveWithoutMetadata(l.registryAccess());
            for(String key:List.of("Owner","Link","DayTick","Armed","LastAttempt","CapMode","Cap","Result"))
                h.assertTrue(legacy.get(key).equals(saved.get(key)),"Opaque historical field survives: "+key);
            var copy=new ScheduleControllerEntity(p,l.getBlockState(p));
            copy.loadWithComponents(saved,l.registryAccess());
            h.assertTrue(copy.saveWithoutMetadata(l.registryAccess()).equals(saved),"Historical data round-trips into inert compatibility block entity");
            clock.removeComponentsFromTag(saved);
            h.assertTrue(!saved.contains("Link")&&!saved.contains("Owner")&&!saved.contains("Armed"),"Opaque data must not leak into portable item components");
            h.assertTrue(CustomMusic.retiredCatalogueItem(CustomMusic.SCHEDULE_CONTROLLER_ITEM.get()),"Former scheduler hidden from modern catalogue");
            h.succeed();
        });
    }
}
