package ru.custommusic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
/** Horizontal optical axis, with independent floor/wall/ceiling bracket. */
public final class ProjectorBlock extends BaseEntityBlock {
 public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
 public static final EnumProperty<AttachFace> MOUNT=BlockStateProperties.ATTACH_FACE;
 public ProjectorBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(MOUNT,AttachFace.FLOOR));}
 protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(ProjectorBlock::new);}
 protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(FACING,MOUNT);}
 public BlockState getStateForPlacement(BlockPlaceContext c){Direction face=c.getClickedFace();return defaultBlockState().setValue(FACING,face.getAxis().isHorizontal()?face:c.getHorizontalDirection()).setValue(MOUNT,face==Direction.UP?AttachFace.FLOOR:face==Direction.DOWN?AttachFace.CEILING:AttachFace.WALL);}
 protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
 protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
 protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
 private static VoxelShape cabinet(BlockState s){return s.getValue(MOUNT)==AttachFace.CEILING?Block.box(2,6,2,14,16,14):Block.box(2,0,2,14,10,14);}
 protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return cabinet(s);}
 protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
   var lens=switch(s.getValue(FACING)){
     case NORTH->Block.box(5,5,1,11,11,3);case EAST->Block.box(13,5,5,15,11,11);
     case SOUTH->Block.box(5,5,13,11,11,15);case WEST->Block.box(1,5,5,3,11,11);
     default->Shapes.empty();};
   return Shapes.or(cabinet(s),lens);
 }
 public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new ProjectorEntity(p,s);}
 public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity actor,ItemStack stack){super.setPlacedBy(l,p,s,actor,stack);if(!l.isClientSide&&l.getBlockEntity(p) instanceof ProjectorEntity e){e.id=java.util.UUID.randomUUID();e.owner=actor instanceof Player player?player.getUUID():null;e.resetPlacedMediaRoute();e.sync();}}
 protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player actor,BlockHitResult hit){
   if(l instanceof net.minecraft.server.level.ServerLevel server&&actor instanceof ServerPlayer player&&l.getBlockEntity(p) instanceof ProjectorEntity e){
     var result=CinemaPhysicalUse.lens(server,p,s,e,player,hit);
     if(result==CinemaPhysicalUse.Result.DENIED)return InteractionResult.FAIL;
     if(result==CinemaPhysicalUse.Result.PASS)player.openMenu(e,p);
     else player.displayClientMessage(net.minecraft.network.chat.Component.translatable("projector.custommusic.scale",e.scale),true);
   }return InteractionResult.sidedSuccess(l.isClientSide);
 }
 protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){super.onPlace(s,l,p,old,moving);if(!s.is(old.getBlock())){ru.custommusic.network.MediaNetworks.changed(l,p);ru.custommusic.network.ProjectionNetworks.changed(l,p);}}
 protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock())){ru.custommusic.network.MediaNetworks.changed(l,p);ru.custommusic.network.ProjectionNetworks.changed(l,p);}super.onRemove(s,l,p,next,moving);}
}
