package ru.custommusic;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Sneak-use at a device to bind; use in the air to open the server-authoritative menu. */
public final class PocketRemoteItem extends Item {
    private static final String LINK="CustomMusicRemote";
    public PocketRemoteItem(){super(new Properties().stacksTo(1));}

    public static PocketRemoteLink link(ItemStack stack){
        if(stack.isEmpty()||!(stack.getItem() instanceof PocketRemoteItem))return null;
        var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return data.contains(LINK,Tag.TAG_COMPOUND)?PocketRemoteLink.read(data.getCompound(LINK)):null;
    }

    public static void writeLink(ItemStack stack,PocketRemoteLink link){
        if(stack.isEmpty()||!(stack.getItem() instanceof PocketRemoteItem))return;
        var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if(link==null)data.remove(LINK);else data.put(LINK,link.save());
        if(data.isEmpty())stack.remove(DataComponents.CUSTOM_DATA);else stack.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
    }

    @Override public InteractionResult useOn(UseOnContext context){
        var player=context.getPlayer();var level=context.getLevel();var pos=context.getClickedPos();
        if(player==null||!player.isShiftKeyDown())return InteractionResult.PASS;
        if(level.isClientSide)return InteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer server)||player.getItemInHand(context.getHand())!=context.getItemInHand()
            ||!player.mayUseItemAt(pos,context.getClickedFace(),context.getItemInHand()))return InteractionResult.FAIL;
        var link=PocketRemoteControl.bind(server,pos);
        if(link==null){server.displayClientMessage(Component.translatable("pocketremote.custommusic.unavailable"),true);return InteractionResult.FAIL;}
        writeLink(context.getItemInHand(),link);
        server.getInventory().setChanged();
        server.displayClientMessage(Component.translatable("pocketremote.custommusic.paired"),true);
        return InteractionResult.sidedSuccess(false);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        if(player instanceof ServerPlayer server&&!player.isSpectator()&&player.isAlive()){
            server.openMenu(new SimpleMenuProvider((id,inv,who)->new PocketRemoteMenu(id,inv,hand),
                Component.translatable("item.custommusic.pocket_remote")),buf->buf.writeEnum(hand));
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> tooltip,TooltipFlag flag){
        super.appendHoverText(stack,context,tooltip,flag);
        tooltip.add(Component.translatable(link(stack)==null?"pocketremote.custommusic.hint":"pocketremote.custommusic.paired"));
    }
}
