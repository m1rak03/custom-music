package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ru.custommusic.CustomMusic;
import ru.custommusic.PortablePlayerBelt;
import java.util.UUID;

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class PortableBeltGameTests {
    static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"portable_player_belt_speed");
    static final class Actor extends ServerPlayer {
        boolean disconnected;
        Actor(ServerLevel level){super(level.getServer(),level,new GameProfile(UUID.randomUUID(),"portableBeltTest"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return disconnected;}
        @Override public boolean isFakePlayer(){return false;}
    }
    static ItemStack legacy(){
        var stack=new ItemStack(CustomMusic.PORTABLE_MUSIC_PLAYER.get());
        var tag=new CompoundTag();tag.putUUID("CustomMusicPortablePlayerId",UUID.randomUUID());tag.putString("oldData","retained");
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return stack;
    }
    @GameTest(template="test_empty")
    public static void oldPortableItemHasNoUseActionOrInventorySpeed(GameTestHelper h){
        var p=new Actor(h.getLevel());var stack=legacy();var before=stack.get(DataComponents.CUSTOM_DATA);
        var speed=p.getAttribute(Attributes.MOVEMENT_SPEED);
        var foreignId=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"test_unrelated_speed");
        speed.addTransientModifier(new AttributeModifier(foreignId,.25,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        double initial=speed.getValue();
        p.setItemInHand(InteractionHand.MAIN_HAND,stack);
        p.getInventory().setItem(21,stack.copy());
        h.assertTrue(stack.getItem().use(h.getLevel(),p,InteractionHand.MAIN_HAND).getResult()==InteractionResult.PASS,"Decoration must never open playback or start any session");
        h.assertTrue(before.equals(stack.get(DataComponents.CUSTOM_DATA)),"Old item data is untouched");
        // A stale modifier is scrubbed even when the accessory mod is missing and nothing is worn.
        speed.addTransientModifier(new AttributeModifier(ID,.10,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        PortablePlayerBelt.refresh(p);
        h.assertTrue(speed.getModifier(ID)==null&&Math.abs(speed.getValue()-initial)<1e-9,"Carrying/holding multiple copies does not grant a bonus");
        h.assertTrue(speed.getModifier(foreignId)!=null,"Unrelated modifiers are unchanged");
        h.succeed();
    }
    @GameTest(template="test_empty")
    public static void functionalCuriosBeltWearUnequipAndCleanup(GameTestHelper h){
        var p=new Actor(h.getLevel());
        // Normal no-Curios run explicitly tests optional absence (never load test support containing Curios types).
        if(!ModList.get().isLoaded("curios")){
            PortablePlayerBelt.refresh(p);
            h.assertTrue(p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(ID)==null,"No Curios, no speed bonus");
        }else CuriosBeltTestSupport.exercise(h,p);
        h.succeed();
    }
}
