package ru.custommusic.client;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Opt-in only for these mod-owned Engineering and Music inventories. */
abstract class ScalableNativeInventoryScreen<M extends AbstractContainerMenu> extends ScalableControlMenuScreen<M>{
 protected ScalableNativeInventoryScreen(M menu,Inventory inv,Component title){super(menu,inv,title);}
 @Override protected final boolean scaleNativeSlots(){return true;}
}
