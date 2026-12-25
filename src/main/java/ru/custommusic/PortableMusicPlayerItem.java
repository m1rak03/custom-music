package ru.custommusic;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.fml.ModList;

/** The legacy identity, model and recipe are preserved. No use action, local media or network capability. */
public final class PortableMusicPlayerItem extends Item {
    public PortableMusicPlayerItem(){super(new Properties().stacksTo(1));}

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flags){
        super.appendHoverText(stack,context,lines,flags);
        lines.add(Component.translatable("portable.custommusic.belt_hint").withStyle(ChatFormatting.GRAY));
        if(!ModList.get().isLoaded("curios"))lines.add(Component.translatable("portable.custommusic.no_curios").withStyle(ChatFormatting.GRAY));
        // TooltipFlag advanced is not the user's Shift key. Client-only contributor credit is separate.
    }
}
