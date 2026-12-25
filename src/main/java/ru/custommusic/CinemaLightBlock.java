package ru.custommusic;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Retained registry ID and saved properties only. Never emits or responds to redstone or physical controls. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class CinemaLightBlock extends Block {
    public static final IntegerProperty LEVEL=BlockStateProperties.POWER;
    public static final BooleanProperty SHUTTER_CLOSED=BooleanProperty.create("shutter_closed");
    public static int emission(BlockState ignored){return 0;}
    public CinemaLightBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(LEVEL,0).setValue(SHUTTER_CLOSED,false));}
    @Override protected MapCodec<? extends Block> codec(){return simpleCodec(CinemaLightBlock::new);}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(LEVEL,SHUTTER_CLOSED);}
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player actor,BlockHitResult h){return InteractionResult.PASS;}
    @Override protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){
        super.onPlace(s,l,p,old,moving);
        if(l instanceof ServerLevel server&&s.getValue(LEVEL)!=0)server.scheduleTick(p,this,1);
    }
    @Override protected void tick(BlockState s,ServerLevel l,BlockPos p,RandomSource random){
        if(!l.hasChunkAt(p)||l.getBlockState(p)!=s||s.getValue(LEVEL)==0)return;
        l.setBlock(p,s.setValue(LEVEL,0),3);
        // Old saves may contain the formerly lit block-light nibble. Force the
        // light engine to reconsider the old source even though emission is now always zero.
        l.getChunkSource().getLightEngine().checkBlock(p);
    }
    @SubscribeEvent public static void loaded(ChunkEvent.Load e){
        if(!(e.getLevel() instanceof ServerLevel l)||!(e.getChunk() instanceof LevelChunk chunk))return;
        l.getServer().execute(()->{
            if(l.getChunkSource().getChunkNow(chunk.getPos().x,chunk.getPos().z)!=chunk)return;
            var sections=chunk.getSections();
            for(int i=0;i<sections.length;i++){
                var section=sections[i];
                if(!section.maybeHas(s->s.getBlock() instanceof CinemaLightBlock&&s.getValue(LEVEL)!=0))continue;
                int yBase=(chunk.getMinSection()+i)<<4;
                for(int x=0;x<16;x++)for(int y=0;y<16;y++)for(int z=0;z<16;z++){
                    var s=section.getBlockState(x,y,z);
                    if(s.getBlock() instanceof CinemaLightBlock light&&s.getValue(LEVEL)!=0)
                        l.scheduleTick(new BlockPos(chunk.getPos().getMinBlockX()+x,yBase+y,chunk.getPos().getMinBlockZ()+z),light,1);
                }
            }
        });
    }
}
