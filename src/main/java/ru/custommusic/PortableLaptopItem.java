package ru.custommusic;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

public final class PortableLaptopItem extends Item {
    private static final String STATE="CustomMusicLaptop";
    public PortableLaptopItem(){super(new Properties().stacksTo(1));}
    public static PortableLaptopState state(ItemStack s){
        if(s.isEmpty()||!(s.getItem() instanceof PortableLaptopItem))return null;
        var data=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompound(STATE);
        if(!data.hasUUID("Id")||!data.hasUUID("Owner"))return null;
        try{return new PortableLaptopState(data.getUUID("Id"),data.getUUID("Owner"),data.getBoolean("Powered"),data.getInt("Theme"));}
        catch(IllegalArgumentException invalid){return null;}
    }
    static boolean hasState(ItemStack s){return s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().contains(STATE);}
    static void write(ItemStack s,PortableLaptopState value){
        var root=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        var data=new net.minecraft.nbt.CompoundTag();data.putUUID("Id",value.id());data.putUUID("Owner",value.owner());data.putBoolean("Powered",value.powered());data.putInt("Theme",value.theme());root.put(STATE,data);
        s.set(DataComponents.CUSTOM_DATA,CustomData.of(root));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        ItemStack held=player.getItemInHand(hand);
        if(player instanceof ServerPlayer p){
            if(!p.isAlive()||p.isSpectator()||p.hasDisconnected())return InteractionResultHolder.fail(held);
            var existing=state(held);
            if(existing==null){
                if(hasState(held))return InteractionResultHolder.fail(held); // malformed never silently reassigned
                existing=PortableLaptopState.create(p.getUUID());write(held,existing);p.getInventory().setChanged();
            }
            if(!existing.mayUse(p.getUUID())){p.displayClientMessage(Component.translatable("laptop.custommusic.owner"),true);return InteractionResultHolder.fail(held);}
            var id=existing.id();
            p.openMenu(new SimpleMenuProvider((i,inv,actor)->new PortableLaptopMenu(i,inv,hand,id),Component.translatable("item.custommusic.portable_laptop")),buf->{buf.writeEnum(hand);buf.writeUUID(id);});
        }
        return InteractionResultHolder.sidedSuccess(held,level.isClientSide);
    }
}
