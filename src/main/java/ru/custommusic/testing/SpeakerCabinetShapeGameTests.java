package ru.custommusic.testing;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public final class SpeakerCabinetShapeGameTests {
    /** Independently apply vanilla horizontal model rotations, world from local 16-pixel points. */
    private static Vec3 point(BlockPos p,Direction f,double x,double y,double z){
        double[] a=switch(f){case NORTH->new double[]{x,z};case EAST->new double[]{16-z,x};case SOUTH->new double[]{16-x,16-z};case WEST->new double[]{z,16-x};default->throw new AssertionError(f);};
        return new Vec3(p.getX()+a[0]/16,p.getY()+y/16,p.getZ()+a[1]/16);
    }
    @GameTest(template="test_empty",batch="physical_speakers")
    public static void multiPieceCabinetsDoNotCreateInvisibleSurfaces(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,2,2));
        for(var facing:Direction.Plane.HORIZONTAL)for(var type:new AudioEquipment[]{AudioEquipment.OUTDOOR,AudioEquipment.ARRAY,AudioEquipment.DJ,AudioEquipment.CONTROLLER}){
            var block=CustomMusic.EQUIPMENT.get(type).get();
            var s=block.defaultBlockState().setValue(SpeakerBlock.FACING,facing);l.setBlockAndUpdate(p,s);
            var cab=s.getShape(l,p);var collision=s.getCollisionShape(l,p);
            // Ray through the unsupported lower outdoor corner, between array speakers,
            // between DJ dials, or past the narrow rear controller screen.
            var xy=switch(type){case OUTDOOR->new double[]{2,1};case ARRAY->new double[]{8,5.25};case DJ->new double[]{8,5.5};case CONTROLLER->new double[]{1.5,8};default->throw new AssertionError();};
            var from=point(p,facing,xy[0],xy[1],-1);var to=point(p,facing,xy[0],xy[1],17);
            h.assertTrue(cab.clip(from,to,p)==null&&collision.clip(from,to,p)==null,"Empty model space is not an invisible cabinet or collider "+type+" "+facing);
            var c=SpeakerFaceGeometry.Cabinet.valueOf(type.name());
            for(var key:SpeakerFaceGeometry.Control.values()){
                var q=SpeakerFaceGeometry.center(c,SpeakerFaceGeometry.Facing.valueOf(facing.name()),key);
                var current=new Vec3(p.getX()+q.x(),p.getY()+q.y(),p.getZ()+q.z());
                var normal=Vec3.atLowerCornerOf(facing.getNormal());
                var hit=cab.clip(current.add(normal),current.subtract(normal.scale(.2)),p);
                h.assertTrue(hit!=null&&hit.getDirection()==facing&&hit.getLocation().distanceToSqr(current)<.000001,"Native control stays reachable on actual cabinet "+type+" "+facing+" "+key);
            }
        }h.succeed();
    }
}
