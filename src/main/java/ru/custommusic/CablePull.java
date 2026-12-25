package ru.custommusic;

import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.CommonHooks;

/** Main-thread only. The client sends a key press, never trusted positions, item IDs, stacks or quantity. */
public final class CablePull {
    private CablePull() {}
    record Face(BlockPos pos,Direction side) {
        BlockPos target(){return pos.relative(side);}
        BlockHitResult hit(){return new BlockHitResult(pos.getCenter().add(Vec3.atLowerCornerOf(side.getNormal()).scale(.5)),side,pos,false);}
    }
    private record Selection(ServerLevel level,Block block,Face start,Face end,int tick){}
    private static final Map<ServerPlayer,Selection> selections=new WeakHashMap<>();
    private static final Map<ServerPlayer,Integer> last=new WeakHashMap<>();

    public static boolean cable(ItemStack held) {
        return held.is(CustomMusic.AUDIO_CABLE_ITEM.get())||held.is(CustomMusic.MEDIA_CABLE_ITEM.get());
    }
    private static boolean usable(ServerPlayer p,Block block){
        var s=p.getMainHandItem();
        return p.isAlive()&&!p.isSpectator()&&p.getAbilities().mayBuild&&p.containerMenu==p.inventoryMenu
            && cable(s)&&s.getItem() instanceof BlockItem bi&&bi.getBlock()==block&&!p.getCooldowns().isOnCooldown(s.getItem());
    }
    private static boolean loadedPath(ServerPlayer p,BlockPos end){
        var start=BlockPos.containing(p.getEyePosition());
        return p.serverLevel().hasChunksAt(new BlockPos(Math.min(start.getX(),end.getX())-1,Math.min(start.getY(),end.getY()),Math.min(start.getZ(),end.getZ())-1),
            new BlockPos(Math.max(start.getX(),end.getX())+1,Math.max(start.getY(),end.getY()),Math.max(start.getZ(),end.getZ())+1));
    }
    private static Face picked(ServerPlayer p){
        double reach=Math.min(CablePullLine.LIMIT,p.blockInteractionRange());
        if(!Double.isFinite(reach)||reach<=0)return null;
        var end=p.getEyePosition().add(p.getViewVector(1).scale(reach));
        if(!loadedPath(p,BlockPos.containing(end)))return null;
        var hit=p.pick(reach,1,false);
        return hit instanceof BlockHitResult h&&h.getType()==HitResult.Type.BLOCK?new Face(h.getBlockPos().immutable(),h.getDirection()):null;
    }
    public static void press(ServerPlayer p){
        int now=p.tickCount;Integer before=last.get(p);
        if(before!=null&&now-before>=0&&now-before<3)return;
        last.put(p,now);
        var held=p.getMainHandItem();
        if(!cable(held)||!(held.getItem() instanceof BlockItem bi)||!usable(p,bi.getBlock())){selections.remove(p);return;}
        var current=picked(p); var prior=selections.get(p);var level=p.serverLevel();var block=bi.getBlock();
        if(current==null){selections.remove(p);say(p,"cancel");return;}
        if(prior==null||prior.level!=level||prior.block!=block||now-prior.tick<0||now-prior.tick>600){
            selections.remove(p);
            if(!faceReady(p,current)||!free(p,block,current.target())){say(p,"blocked");return;}
            selections.put(p,new Selection(level,block,current,null,now));say(p,"start",current.target().toShortString());return;
        }
        var cells=plan(prior.start.target(),current.target());
        if(!ready(p,block,prior.start,current,cells)){selections.remove(p);say(p,"blocked");return;}
        if(!current.equals(prior.end)){
            selections.put(p,new Selection(level,block,prior.start,current,now));
            say(p,"preview",cells.size(),prior.start.target().toShortString(),current.target().toShortString());return;
        }
        selections.remove(p);int placed=place(p,block,prior.start,current);say(p,"result",placed,cells.size());
    }
    private static void say(ServerPlayer p,String key,Object...args){p.displayClientMessage(Component.translatable("cablepull.custommusic."+key,args),true);}
    private static List<BlockPos> plan(BlockPos a,BlockPos b){
        return CablePullLine.between(new CablePullLine.Cell(a.getX(),a.getY(),a.getZ()),new CablePullLine.Cell(b.getX(),b.getY(),b.getZ())).stream()
            .map(c->new BlockPos(c.x(),c.y(),c.z())).toList();
    }
    private static boolean within(ServerPlayer p,BlockPos pos){
        var l=p.serverLevel();double reach=Math.min(CablePullLine.LIMIT,p.blockInteractionRange());
        return Double.isFinite(reach)&&reach>0&&p.getEyePosition().distanceToSqr(pos.getCenter())<=reach*reach
            &&!l.isOutsideBuildHeight(pos)&&l.getWorldBorder().isWithinBounds(pos)&&loadedPath(p,pos)&&l.mayInteract(p,pos);
    }
    private static boolean faceReady(ServerPlayer p,Face face){
        if(!within(p,face.pos)||!within(p,face.target())||!p.mayUseItemAt(face.target(),face.side,p.getMainHandItem()))return false;
        var ctx=new BlockPlaceContext(new UseOnContext(p,InteractionHand.MAIN_HAND,face.hit()));
        return !p.serverLevel().getBlockState(face.pos).isAir()&&ctx.getClickedPos().equals(face.target());
    }
    private static boolean free(ServerPlayer p,Block block,BlockPos pos){return free(p,block,pos,Set.of());}
    private static boolean free(ServerPlayer p,Block block,BlockPos pos,Set<BlockPos> laid){
        var l=p.serverLevel();if(!within(p,pos)||!l.getBlockState(pos).isAir()||!l.getFluidState(pos).isEmpty())return false;
        // Preflight even arms that will only connect after the next block is placed.
        BlockState conservative=block.defaultBlockState();
        for(var port:AudioCableBlock.CONNECTIONS.values())conservative=conservative.setValue(port,true);
        if(!l.isUnobstructed(conservative,pos,CollisionContext.empty()))return false;
        return clearSight(p,block,pos,laid);
    }
    private static boolean clearSight(ServerPlayer p,Block block,BlockPos pos,Set<BlockPos> laid){
        var level=p.serverLevel();var from=p.getEyePosition();var end=pos.getCenter();
        // While laying this already confirmed line, its own prior successful
        // segments can obstruct a later target along the same ray. Skip those
        // cells only, then ray-test the rest of the original sight segment.
        for(int i=0;i<=laid.size();i++){
            var ray=level.clip(new ClipContext(from,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
            if(ray.getType()==HitResult.Type.MISS||ray.getBlockPos().equals(pos))return true;
            var cell=ray.getBlockPos();
            if(!laid.contains(cell)||!level.getBlockState(cell).is(block))return false;
            double t=CablePullSight.pastCell(from.x,from.y,from.z,end.x,end.y,end.z,cell.getX(),cell.getY(),cell.getZ());
            if(!Double.isFinite(t)||t<=0||t>=1)return false;
            var next=from.lerp(end,t);
            if(next.equals(from))return false;
            from=next;
        }
        return false;
    }
    private static Direction toward(BlockPos a,BlockPos b){
        return Direction.fromDelta(b.getX()-a.getX(),b.getY()-a.getY(),b.getZ()-a.getZ());
    }
    private static boolean ready(ServerPlayer p,Block block,Face start,Face end,List<BlockPos> cells){
        if(!usable(p,block)||cells.isEmpty()||(!p.getAbilities().instabuild&&p.getMainHandItem().getCount()<cells.size())
            ||!faceReady(p,start)||!faceReady(p,end))return false;
        for(int i=0;i<cells.size();i++){
            var pos=cells.get(i);var face=i==0?start.side:toward(cells.get(i-1),pos);
            if(!free(p,block,pos)||!p.mayUseItemAt(pos,face,p.getMainHandItem()))return false;
        }
        return true;
    }
    static int place(ServerPlayer p,Block block,Face start,Face end){
        var cells=plan(start.target(),end.target());
        if(!ready(p,block,start,end,cells))return 0;
        int n=0;var l=p.serverLevel();Set<BlockPos> laid=new HashSet<>();
        for(var pos:cells){
            Face surface=n==0?start:new Face(cells.get(n-1),toward(cells.get(n-1),pos));
            if(!usable(p,block)||!free(p,block,pos,laid)||!faceReady(p,surface))break;
            ItemStack held=p.getMainHandItem();var hit=surface.hit();
            var event=CommonHooks.onRightClickBlock(p,InteractionHand.MAIN_HAND,surface.pos,hit);
            if(event.isCanceled()||event.getUseItem().isFalse()||event.getUseBlock().isFalse())break;
            var context=new UseOnContext(p,InteractionHand.MAIN_HAND,hit);
            if(held.onItemUseFirst(context)!=InteractionResult.PASS)break;
            // Do not open an adjacent machine. Only the held cable item performs the placement.
            if(p.getMainHandItem()!=held||!usable(p,block)||!faceReady(p,surface)||!free(p,block,pos,laid))break;
            int count=held.getCount();boolean creative=p.getAbilities().instabuild;
            var result=held.useOn(context); // NeoForge UseItemOnBlock/EntityPlace + vanilla BlockItem (including consumption).
            if(creative&&p.getMainHandItem()==held)held.setCount(count); // Same restoration as vanilla game mode.
            if(!result.consumesAction()||!l.getBlockState(pos).is(block))break;
            laid.add(pos);n++;
        }
        return n;
    }
}
