package ru.custommusic;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.network.chat.Component;
import java.util.UUID;

public final class DiscData {
    public static String id(ItemStack stack) {
        String id = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString("music");
        try { return UUID.fromString(id).toString(); } catch (IllegalArgumentException e) { return ""; }
    }
    public static String title(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString("title");
    }
    public static long duration(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getLong("duration");
    }
    public static void clear(ItemStack stack) {
        CompoundTag tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        tag.remove("music");tag.remove("title");tag.remove("duration");tag.remove("published");
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        stack.remove(DataComponents.CUSTOM_NAME);
    }
    public static boolean published(ItemStack stack){
        return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getBoolean("published");
    }
    public static void writePublished(ItemStack stack,String id,String title,long duration){
        write(stack,id,title,duration);
        CompoundTag tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        tag.putBoolean("published",true);
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
    }
    public static void write(ItemStack stack, String id, String title, long duration) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putString("music", id); tag.putString("title", title); tag.putLong("duration", duration);
        tag.remove("published"); // A regular disc overwrite must not inherit server publication status.
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(title));
    }
}
