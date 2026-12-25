package ru.custommusic;

import net.minecraft.world.item.Item;

/** Retired laptop ID remains loadable as an inert item; old stack data is not read or modified. */
public final class PortableLaptopItem extends Item {
    public PortableLaptopItem(){super(new Properties().stacksTo(1));}
}
