package ru.custommusic;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.*;
/** Selection shape matches cabinet and visible controls. Collision remains the previous block collision. */
final class PhysicalPanelShapes {
 private PhysicalPanelShapes(){}
 private static VoxelShape orient(Direction f,double x,double y,double z,double X,double Y,double Z){
  return switch(f){
   case EAST->Block.box(16-Z,y,x,16-z,Y,X);
   case SOUTH->Block.box(16-X,y,16-Z,16-x,Y,16-z);
   case WEST->Block.box(z,y,16-X,Z,Y,16-x);
   default->Block.box(x,y,z,X,Y,Z);
  };
 }
 private static VoxelShape topKnob(Direction facing,PhysicalPanelLayout.Rect r){return orient(facing,16-r.u1(),8,r.v0(),16-r.u0(),9,r.v1());}
 static VoxelShape cinema(Direction f){return Shapes.or(orient(f,1,0,1,15,6,15),orient(f,2,6,3,14,8,13),topKnob(f,PhysicalPanelLayout.SHOW),topKnob(f,PhysicalPanelLayout.IDLE));}
 static VoxelShape display(Direction f,DisplayType t){
  boolean crt=t==DisplayType.OLD||t==DisplayType.CHANNELS;
  if(crt)return Shapes.or(orient(f,0,0,2,16,16,14),orient(f,1,1,1.5,15,3.75,2.25));
  return Shapes.or(orient(f,0,4,6,16,Math.min(16,4+t.height*16),10),orient(f,6,1,7,10,4,10),orient(f,3,0,4,13,1,12),orient(f,1,1,4,15,3.75,7.25));
 }
}
