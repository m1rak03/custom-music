package ru.custommusic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
public final class WirelessBlock extends BaseEntityBlock {
 public static final MapCodec<WirelessBlock> CODEC=simpleCodec(WirelessBlock::new);
 public WirelessBlock(Properties p){super(p);}
 protected MapCodec<? extends BaseEntityBlock> codec(){return CODEC;}
 protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
 public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new WirelessEntity(p,s);}
 public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack){super.setPlacedBy(l,p,s,placer,stack);if(!l.isClientSide&&placer instanceof Player player&&l.getBlockEntity(p) instanceof WirelessEntity w){w.owner=player.getUUID();w.sync();}}
 protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){if(player instanceof ServerPlayer sp&&l.getBlockEntity(p) instanceof WirelessEntity w)sp.openMenu(w,p);return InteractionResult.sidedSuccess(l.isClientSide);}
 protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){super.onPlace(s,l,p,old,moving);if(!s.is(old.getBlock()))ru.custommusic.network.AudioNetworks.changed(l,p);}
 protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock()))ru.custommusic.network.AudioNetworks.changed(l,p);super.onRemove(s,l,p,next,moving);}
}
