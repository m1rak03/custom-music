package ru.custommusic.testing;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import ru.custommusic.PortablePlayerBelt;
import top.theillusivec4.curios.api.CuriosApi;

/** This helper is resolved only during the separate -PwithCurios GameTest run. */
final class CuriosBeltTestSupport {
    static void exercise(GameTestHelper h,PortableBeltGameTests.Actor player){
        var inventory=CuriosApi.getCuriosInventory(player).orElseThrow(()->new IllegalStateException("Curios inventory missing in test actor"));
        // Synthetic ServerPlayer has no login/join lifecycle; initialize its fresh Curios attachment from real datapack slots.
        if(inventory.getStacksHandler("belt").isEmpty())inventory.reset();
        var belt=inventory.getStacksHandler("belt").orElseThrow(()->new IllegalStateException("CustomMusic belt datapack not loaded"));
        if(belt.getStacks().getSlots()<1)throw new IllegalStateException("Functional belt slot missing");
        // This fixture is not a connected player: extend its server-only slot inventory through the public API.
        if(belt.getStacks().getSlots()<2)inventory.addTransientSlotModifier("belt",
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("custommusic","test_extra_belt"),1,AttributeModifier.Operation.ADD_VALUE);
        var equipment=belt.getStacks();var cosmetic=belt.getCosmeticStacks();
        h.assertTrue(equipment.getSlots()>=2,"Fixture needs two actual functional belt slots to test non-stacking");
        var speed=player.getAttribute(Attributes.MOVEMENT_SPEED);var id=PortableBeltGameTests.ID;
        var item=PortableBeltGameTests.legacy();double before=speed.getValue();
        h.assertTrue(equipment.isItemValid(0,item),"Curios belt item tag is loaded");
        if(cosmetic.getSlots()>0){
            cosmetic.setStackInSlot(0,item.copy());PortablePlayerBelt.refresh(player);
            h.assertTrue(speed.getModifier(id)==null,"Cosmetic slot alone is not functional equipment");
            cosmetic.setStackInSlot(0,ItemStack.EMPTY);
        }
        belt.getActiveStates().set(0,true);equipment.setStackInSlot(0,item.copy());
        for(int i=0;i<20;i++)PortablePlayerBelt.refresh(player);
        h.assertTrue(speed.getModifier(id)!=null&&speed.getModifier(id).operation()==AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
            &&Math.abs(speed.getModifier(id).amount()-.10)<1e-9&&Math.abs(speed.getValue()-before*1.10)<1e-8,
            "Actual functional Curios belt equips exactly one +10% speed multiplier");
        // A saved/externally added equal permanent value must never be mistaken for our transient lease.
        speed.removeModifier(id);
        speed.addPermanentModifier(new AttributeModifier(id,.10,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        h.assertTrue(speed.save().toString().contains(id.toString()),"Fixture persists a previously added equal modifier");
        PortablePlayerBelt.refresh(player);
        h.assertTrue(speed.getModifier(id)!=null&&Math.abs(speed.getValue()-before*1.10)<1e-8
            &&!speed.save().toString().contains(id.toString()),"Exactly equal foreign modifier is replaced with a nonpersistent instance");
        // The same item in inventory and repeated refresh never stack; datapacks may add more functional belts too.
        player.getInventory().setItem(17,item.copy());
        belt.getActiveStates().set(1,true);equipment.setStackInSlot(1,item.copy());
        for(int i=0;i<20;i++)PortablePlayerBelt.refresh(player);
        h.assertTrue(Math.abs(speed.getValue()-before*1.10)<1e-8,"Multiple copies never stack");
        equipment.setStackInSlot(1,ItemStack.EMPTY);
        // Mutate the fixture's actual authoritative active-state list, not the packet-sending live setter.
        belt.getActiveStates().set(0,false);PortablePlayerBelt.refresh(player);
        h.assertTrue(speed.getModifier(id)==null,"An inactive accessory slot has no bonus");
        belt.getActiveStates().set(0,true);equipment.setStackInSlot(0,item.copy());PortablePlayerBelt.refresh(player);
        h.assertTrue(speed.getModifier(id)!=null,"Re-equipping restores one modifier");
        player.disconnected=true;PortablePlayerBelt.refresh(player);
        h.assertTrue(speed.getModifier(id)==null,"Disconnected actor loses modifier");
        player.disconnected=false;PortablePlayerBelt.refresh(player);
        equipment.setStackInSlot(0,ItemStack.EMPTY);PortablePlayerBelt.refresh(player);
        h.assertTrue(speed.getModifier(id)==null&&Math.abs(speed.getValue()-before)<1e-8,"Unequip removes the speed bonus completely");
    }
}
