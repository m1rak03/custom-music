package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import ru.custommusic.compat.MovingAudio;

/** Existing empty-hand block interaction, never a new untrusted custom mutation packet. */
final class EquipmentPanelAccess {
    private EquipmentPanelAccess(){}
    static boolean near(Player p,Level l,BlockPos pos){
        return p instanceof ServerPlayer&&l instanceof ServerLevel&&p.level()==l&&p.isAlive()&&!p.isSpectator()
            &&l.hasChunkAt(pos)&&l.getWorldBorder().isWithinBounds(pos)&&l.mayInteract(p,pos)
            &&MovingAudio.worldPosition(l,p.position()).distanceToSqr(MovingAudio.worldPosition(l,pos))<=64;
    }
    static boolean current(Player p,Level l,BlockPos pos,BlockState observed,BlockEntity e){
        return near(p,l,pos)&&l.getBlockState(pos)==observed&&e!=null&&!e.isRemoved()&&e.getLevel()==l&&l.getBlockEntity(pos)==e;
    }
    static EquipmentPanelLayout.Action action(EquipmentPanelLayout.Kind kind,BlockState state,BlockPos pos,Player p,BlockHitResult hit){
        if(hit==null||hit.getDirection()==null||hit.getLocation()==null||!pos.equals(hit.getBlockPos())||hit.isInside()||hit.getType()!=net.minecraft.world.phys.HitResult.Type.BLOCK)return EquipmentPanelLayout.Action.INVALID;
        if(!ExteriorControlHand.canOperate(p,state))return EquipmentPanelLayout.Action.GUI;
        var v=hit.getLocation();
        return EquipmentPanelLayout.hit(kind,
            EquipmentPanelLayout.Facing.valueOf(state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING).name()),
            EquipmentPanelLayout.Face.valueOf(hit.getDirection().name()),v.x-pos.getX(),v.y-pos.getY(),v.z-pos.getZ(),p.isShiftKeyDown());
    }
}
