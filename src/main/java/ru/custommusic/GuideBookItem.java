package ru.custommusic;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
/** Read-only client handbook; dedicated servers never resolve the GUI class. */
public final class GuideBookItem extends Item {
 public static Runnable open=()->{};
 public GuideBookItem(){super(new Item.Properties().stacksTo(1));}
 @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){if(level.isClientSide)open.run();return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);}
}
