package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public final class SpeakerRedstoneGameTests {
    private static FakePlayer user(GameTestHelper h,BlockPos pos){
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"redstoneTest"));
        p.setPos(pos.south().getCenter());return p;
    }
    private static SpeakerMenu menu(GameTestHelper h,FakePlayer p,BlockPos pos){
        var m=new SpeakerMenu(31,p.getInventory(),pos);p.containerMenu=m;return m;
    }
    private static int comparator(GameTestHelper h,BlockPos pos){return ((ComparatorBlockEntity)h.getLevel().getBlockEntity(pos)).getOutputSignal();}

    @GameTest(template="test_empty")
    public static void defaultOffRisingPulseAndManualOverrideAreRealNeighborUpdates(GameTestHelper h){
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(1,1,1));var input=pos.north();
        level.setBlockAndUpdate(pos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var speaker=(SpeakerEntity)level.getBlockEntity(pos);var player=user(h,pos);var menu=menu(h,player,pos);
        level.setBlockAndUpdate(input,Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(speaker.redstoneMode()==SpeakerRedstone.Mode.OFF&&speaker.enabled,"Legacy/off ignores placed redstone block");
        h.assertTrue(menu.clickMenuButton(player,21)&&speaker.redstoneMode()==SpeakerRedstone.Mode.PULSE&&speaker.enabled,"Opt-in samples existing high without toggling");
        level.removeBlock(input,false);h.assertTrue(speaker.enabled,"Falling edge does not toggle");
        level.setBlockAndUpdate(input,Blocks.REDSTONE_BLOCK.defaultBlockState());h.assertTrue(!speaker.enabled,"A physical rising edge toggles output exactly once");
        var state=level.getBlockState(pos);level.neighborChanged(pos,Blocks.REDSTONE_BLOCK,input);
        level.neighborChanged(pos,Blocks.REDSTONE_BLOCK,input);
        h.assertTrue(!speaker.enabled&&state.getAnalogOutputSignal(level,pos)==0,"Held signal and repeated notifications never toggle or emit comparator signal");
        h.assertTrue(menu.clickMenuButton(player,0)&&speaker.enabled,"Manual override works during held pulse");
        level.neighborChanged(pos,Blocks.REDSTONE_BLOCK,input);
        h.assertTrue(speaker.enabled,"Repeated high cannot undo manual override");
        level.removeBlock(input,false);level.setBlockAndUpdate(input,Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(!speaker.enabled&&speaker.volumePercent==100&&speaker.source==null,"Next new edge toggles; volume and routing unchanged");
        h.succeed();
    }

    @GameTest(template="test_empty",timeoutTicks=100)
    public static void actualComparatorFollowsVolumeAndEnableWithoutFeedback(GameTestHelper h){
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(1,1,1));var comparator=pos.east();
        level.setBlockAndUpdate(pos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        level.setBlockAndUpdate(comparator.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(comparator,Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING,Direction.WEST));
        var speaker=(SpeakerEntity)level.getBlockEntity(pos);var player=user(h,pos);var menu=menu(h,player,pos);
        h.assertTrue(menu.clickMenuButton(player,21)&&menu.clickMenuButton(player,21)&&speaker.redstoneMode()==SpeakerRedstone.Mode.COMPARATOR,"Explicitly select output mode");
        h.runAfterDelay(6,()->{
            h.assertTrue(comparator(h,comparator)==15&&speaker.enabled,"A real vanilla comparator reads enabled 100% output");
            for(int i=0;i<5;i++)menu.clickMenuButton(player,1);
            h.runAfterDelay(6,()->{
                h.assertTrue(speaker.volumePercent==50&&comparator(h,comparator)==8,"Comparator updates when volume changes");
                level.setBlockAndUpdate(pos.north(),Blocks.REDSTONE_BLOCK.defaultBlockState());
                h.assertTrue(speaker.enabled,"Output mode ignores external power, no feedback toggle");
                h.assertTrue(menu.clickMenuButton(player,0)&&!speaker.enabled,"Manual power off remains effective");
                h.runAfterDelay(6,()->{
                    h.assertTrue(comparator(h,comparator)==0,"Comparator updates to zero for disabled device");
                    h.assertTrue(menu.clickMenuButton(player,21)&&speaker.redstoneMode()==SpeakerRedstone.Mode.OFF,"Reset to off from output mode");
                    h.assertTrue(menu.clickMenuButton(player,0)&&speaker.enabled,"Manual enabled works when redstone is off");
                    h.runAfterDelay(6,()->{
                        h.assertTrue(comparator(h,comparator)==0,"Default/off mode emits no comparator output");
                        h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template="test_empty")
    public static void modePersistsButOnlyRealCurrentEmittingEquipmentCanBeConfigured(GameTestHelper h){
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(1,1,1));
        level.setBlockAndUpdate(pos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var speaker=(SpeakerEntity)level.getBlockEntity(pos);var player=user(h,pos);var menu=menu(h,player,pos);
        h.assertTrue(menu.clickMenuButton(player,21),"Configure current selected speaker");
        var tag=speaker.saveWithoutMetadata(level.registryAccess());
        var clone=new SpeakerEntity(pos,speaker.getBlockState());clone.loadWithComponents(tag,level.registryAccess());
        h.assertTrue(clone.redstoneMode()==SpeakerRedstone.Mode.PULSE,"Mode persisted in actual speaker save");
        tag.remove("RedstoneMode");clone.loadWithComponents(tag,level.registryAccess());
        h.assertTrue(clone.redstoneMode()==SpeakerRedstone.Mode.OFF,"Old saves without mode stay off");
        player.setPos(pos.offset(30,0,0).getCenter());h.assertTrue(!menu.clickMenuButton(player,21),"Out of direct menu range cannot configure");
        player.setPos(pos.south().getCenter());level.removeBlock(pos,false);level.setBlockAndUpdate(pos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var replacement=(SpeakerEntity)level.getBlockEntity(pos);
        h.assertTrue(!menu.clickMenuButton(player,21)&&replacement.redstoneMode()==SpeakerRedstone.Mode.OFF,"Stale menu cannot configure replacement");
        var controllerPos=pos.east();level.setBlockAndUpdate(controllerPos,CustomMusic.EQUIPMENT.get(AudioEquipment.CONTROLLER).get().defaultBlockState());
        var controller=(SpeakerEntity)level.getBlockEntity(controllerPos);player.setPos(controllerPos.south().getCenter());
        h.assertTrue(!menu(h,player,controllerPos).clickMenuButton(player,21)&&controller.redstoneMode()==SpeakerRedstone.Mode.OFF,"Non-emitting controller never pretends to control a redstone audio output");
        h.succeed();
    }
}
