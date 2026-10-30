package ru.custommusic;

import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public class MusicMenu extends AbstractContainerMenu {
    public final MusicEntity entity;
    public MusicMenu(int id, Inventory inventory, MusicEntity entity) {
        super(CustomMusic.MENU.get(), id); this.entity = entity;
        int count = entity.getContainerSize();
        for (int i = 0; i < count; i++)
            addSlot(new Slot(entity, i, 12 + (i % 10) * 22, entity.writer() ? 32 : 22 + (i / 10) * 30) {
                @Override public boolean mayPlace(ItemStack stack) { return !entity.radio() && stack.is(CustomMusic.DISC.get()); }
                @Override public boolean mayPickup(Player player) { return !entity.radio(); }
                @Override public int getMaxStackSize() { return 1; }
            });
        int inventoryY = entity.writer() ? 158 : 160;
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inventory, col + row * 9 + 9, 31 + col * 18, inventoryY + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 31 + col * 18, inventoryY + 58));
    }
    @Override public boolean stillValid(Player player) { return entity.stillValid(player); }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (entity.radio()) return ItemStack.EMPTY;
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        int count = entity.getContainerSize();
        if (index < count) {
            if (!moveItemStackTo(stack, count, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!stack.is(CustomMusic.DISC.get()) || !moveItemStackTo(stack, 0, count, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(player, stack); entity.changed(); return original;
    }
}
