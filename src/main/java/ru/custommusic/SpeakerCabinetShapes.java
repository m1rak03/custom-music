package ru.custommusic;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.EnumMap;

/** One immutable exact union of the authored cabinet cuboids per model and facing.
 * The four articulated/multi-piece cabinets must not fill visible empty space. */
final class SpeakerCabinetShapes {
    private SpeakerCabinetShapes(){}
    private static final EnumMap<AudioEquipment,EnumMap<Direction,VoxelShape>> CACHE=new EnumMap<>(AudioEquipment.class);
    static {
        for(var type:AudioEquipment.values()){
            var variants=new EnumMap<Direction,VoxelShape>(Direction.class);
            for(Direction facing:Direction.Plane.HORIZONTAL){
                VoxelShape shape=Shapes.empty();
                for(double[] b:boxes(type))shape=Shapes.or(shape,orient(facing,b));
                variants.put(facing,shape);
            }
            CACHE.put(type,variants);
        }
    }
    static VoxelShape get(AudioEquipment type,Direction facing){return CACHE.get(type).get(facing);}
    private static double[][] boxes(AudioEquipment t){return switch(t){
        case SMALL -> new double[][]{{3,0,4,13,12,12}};
        case HOME -> new double[][]{{2,0,3,14,15,13}};
        case WALL -> new double[][]{{2,2,11,14,15,16}};
        case OUTDOOR -> new double[][]{{2,4,4,14,14,14},{0,3,1,16,15,5},{6,0,8,10,4,12}};
        case CONCERT -> new double[][]{{0,0,1,16,16,15}};
        case ARRAY -> new double[][]{{1,0,5,15,5,13},{1,5.5,5,15,10.5,13},{1,11,5,15,16,13}};
        case SUB -> new double[][]{{0,0,0,16,13,16}};
        case AMPLIFIER -> new double[][]{{1,0,2,15,7,14}};
        case DJ -> new double[][]{{0,0,1,16,4,15},{1,4,2,7,5,8},{9,4,2,15,5,8},{6,4,10,10,5,13},{2,4,11,4,6,13},{12,4,11,14,6,13}};
        case CONTROLLER -> new double[][]{{1,0,1,15,5,15},{2,5,10,14,13,15}};
    };}
    private static VoxelShape orient(Direction facing,double[] b){return switch(facing){
        case EAST->Block.box(16-b[5],b[1],b[0],16-b[2],b[4],b[3]);
        case SOUTH->Block.box(16-b[3],b[1],16-b[5],16-b[0],b[4],16-b[2]);
        case WEST->Block.box(b[2],b[1],16-b[3],b[5],b[4],16-b[0]);
        default->Block.box(b[0],b[1],b[2],b[3],b[4],b[5]);
    };}
}
