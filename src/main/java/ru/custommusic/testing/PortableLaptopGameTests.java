package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class PortableLaptopGameTests {
    private static final class Participant extends ServerPlayer {
        Participant(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"retiredLaptopTester"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return false;}
    }
    @GameTest(template="test_empty")
    public static void oldLaptopIsInertAndPreservesOpaqueSavedData(GameTestHelper h){
        var l=h.getLevel();var p=new Participant(l);p.setPos(h.absolutePos(new BlockPos(1,1,1)).getCenter());
        var laptop=new ItemStack(CustomMusic.LAPTOP.get());var old=new CompoundTag();var state=new CompoundTag();
        state.putUUID("Id",UUID.randomUUID());state.putUUID("Owner",p.getUUID());state.putBoolean("Powered",true);state.putInt("Theme",2);old.put("CustomMusicLaptop",state);
        laptop.set(DataComponents.CUSTOM_DATA,CustomData.of(old));p.setItemInHand(InteractionHand.MAIN_HAND,laptop);
        h.assertTrue(!laptop.use(l,p,InteractionHand.MAIN_HAND).getResult().consumesAction()&&p.containerMenu==p.inventoryMenu,"Saved laptop cannot open any menu");
        h.assertTrue(laptop.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().equals(old),"Opaque stored laptop data remains unchanged");
        var fresh=new ItemStack(CustomMusic.LAPTOP.get());p.setItemInHand(InteractionHand.OFF_HAND,fresh);
        h.assertTrue(!fresh.use(l,p,InteractionHand.OFF_HAND).getResult().consumesAction()&&fresh.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().isEmpty(),"Fresh legacy item also inert and not assigned identity");h.succeed();
    }
}
