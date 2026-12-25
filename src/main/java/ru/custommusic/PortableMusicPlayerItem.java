package ru.custommusic;

import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/** Player state and all asset identifiers stay on the server; only a random device ID travels with the item. */
public final class PortableMusicPlayerItem extends Item {
    static final String DEVICE="CustomMusicPortablePlayerId";
    public static Consumer<InteractionHand> onLocalUse=h->{};
    public PortableMusicPlayerItem(){super(new Properties().stacksTo(1));}
    public static UUID id(ItemStack stack){
        if(!(stack.getItem() instanceof PortableMusicPlayerItem)||stack.getCount()!=1)return null;
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return tag.hasUUID(DEVICE)?tag.getUUID(DEVICE):null;
    }
    static UUID ensure(ItemStack stack){
        UUID id=id(stack);if(id!=null)return id;
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        id=UUID.randomUUID();tag.putUUID(DEVICE,id);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return id;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand){
        var stack=p.getItemInHand(hand);
        if(!p.isAlive()||p.isSpectator()||stack.getCount()!=1)return InteractionResultHolder.fail(stack);
        if(p instanceof ServerPlayer owner)PortablePlayerSessions.use(owner,hand);
        else if(level.isClientSide)onLocalUse.accept(hand);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
}
