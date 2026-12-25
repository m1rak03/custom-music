package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
public class EngineeringBlock extends Block {
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty NOTEBOOK_OPEN=net.minecraft.world.level.block.state.properties.BooleanProperty.create("notebook_open");
    public EngineeringBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(NOTEBOOK_OPEN,false));}
    @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block,BlockState> b){b.add(NOTEBOOK_OPEN);}
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(level instanceof net.minecraft.server.level.ServerLevel serverLevel&&player instanceof ServerPlayer server){
            if(!WorkshopControls.validHit(pos,hit)||!level.hasChunkAt(pos)||level.getBlockState(pos)!=state)return InteractionResult.FAIL;
            var q=hit.getLocation();
            var target=server.getMainHandItem().isEmpty()&&server.getOffhandItem().isEmpty()
              ?WorkshopGeometry.table(state.getValue(NOTEBOOK_OPEN),hit.getDirection().name(),q.x-pos.getX(),q.y-pos.getY(),q.z-pos.getZ())
              :WorkshopGeometry.Table.CRAFT;
            if(target!=WorkshopGeometry.Table.CRAFT&&!WorkshopControls.direct(server,serverLevel,pos,q))return InteractionResult.FAIL;
            if(target==WorkshopGeometry.Table.COVER){level.setBlock(pos,state.cycle(NOTEBOOK_OPEN),3);return InteractionResult.sidedSuccess(false);}
            boolean research=target==WorkshopGeometry.Table.RESEARCH;
            var provider=new SimpleMenuProvider((id,inv,p)->new EngineeringMenu(id,inv,pos),Component.translatable("block.custommusic.engineering_table"));
            if(research)server.openMenu(provider,data->{data.writeBlockPos(pos);data.writeBoolean(true);});
            else server.openMenu(provider,pos); // preserve the ordinary legacy payload exactly
            if(server.containerMenu instanceof EngineeringMenu menu&&menu.pos.equals(pos))ProgressionService.observeTable(server,menu);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
