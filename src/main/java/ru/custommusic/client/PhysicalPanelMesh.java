package ru.custommusic.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import ru.custommusic.PhysicalPanelLayout;

/** Original opaque textured geometry; uses the normal world buffers, never changes global shader state. */
final class PhysicalPanelMesh {
 private static final ResourceLocation SURFACE=ResourceLocation.fromNamespaceAndPath("custommusic","textures/block/physical_panel_mesh.png");
 static final int PANEL=0x29343e,RIM=0x694831, BRASS=0xc39c60, STEEL=0x5d8292, IVORY=0xe7d8b0,GREEN=0x80e0a2,AMBER=0xf6b754,OFF=0x4d565c;
 final PoseStack p;private final VertexConsumer out;private final int light,overlay;
 PhysicalPanelMesh(PoseStack pose,MultiBufferSource buffers,int light,int overlay){p=pose;out=buffers.getBuffer(RenderType.entityCutoutNoCull(SURFACE));this.light=light;this.overlay=overlay;}
 static void orient(PoseStack p,Direction f){p.translate(.5,0,.5);p.mulPose(Axis.YP.rotationDegrees(switch(f){case EAST->-90;case SOUTH->180;case WEST->90;default->0;}));p.translate(-.5,0,-.5);}
 private static float u(double x){return (float)(1-x/16);}
 private static float n(double x){return (float)(x/16);}
 void front(double u0,double y0,double u1,double y1,double d0,double d1,int color){box(u(u1),n(y0),n(d0),u(u0),n(y1),n(d1),color);}
 void top(double u0,double d0,double u1,double d1,double y0,double y1,int color){box(u(u1),n(y0),n(d0),u(u0),n(y1),n(d1),color);}
 void frontKnob(PhysicalPanelLayout.Rect r,double depth,double fraction){
  float radius=n(Math.min(r.u1()-r.u0(),r.v1()-r.v0())*.45);p.pushPose();try{
   p.translate(u(r.u()),n(r.v()),n(depth));disc(radius,.001f,.018f,RIM,BRASS);
   p.mulPose(Axis.ZP.rotationDegrees((float)(-135+270*fraction)));
   disc(radius*.85f,.018f,.040f,STEEL,PANEL);
   box(-radius*.12f,radius*.14f,-.044f,radius*.12f,radius*.75f,-.039f,IVORY);
  }finally{p.popPose();}
 }
 void topKnob(PhysicalPanelLayout.Rect r,double fraction,int color){
  float radius=n(Math.min(r.u1()-r.u0(),r.v1()-r.v0())*.46);p.pushPose();try{
   p.translate(u(r.u()),n(8.35),n(r.v()));p.mulPose(Axis.XP.rotationDegrees(90));
   disc(radius,.001f,.015f,RIM,BRASS);p.mulPose(Axis.ZP.rotationDegrees((float)(-135+270*fraction)));
   disc(radius*.84f,.015f,n(.7),color,PANEL);
   box(-radius*.105f,radius*.20f,-n(.74),radius*.105f,radius*.73f,-n(.69),IVORY);
  }finally{p.popPose();}
 }
 void box(float x0,float y0,float z0,float x1,float y1,float z1,int rgb){
  int s=shade(rgb,.74f),bot=shade(rgb,.55f);
  quad(x0,y0,z0,x0,y1,z0,x1,y1,z0,x1,y0,z0,0,0,-1,rgb);
  quad(x1,y0,z1,x1,y1,z1,x0,y1,z1,x0,y0,z1,0,0,1,s);
  quad(x0,y0,z1,x0,y1,z1,x0,y1,z0,x0,y0,z0,-1,0,0,s);
  quad(x1,y0,z0,x1,y1,z0,x1,y1,z1,x1,y0,z1,1,0,0,s);
  quad(x0,y0,z1,x0,y0,z0,x1,y0,z0,x1,y0,z1,0,-1,0,bot);
  quad(x0,y1,z0,x0,y1,z1,x1,y1,z1,x1,y1,z0,0,1,0,rgb);
 }
 private void disc(float r,float back,float front,int rgb,int rim){
  for(int i=0;i<12;i++){
   double a=i*Math.PI/6,b=(i+1)*Math.PI/6;float x=(float)Math.cos(a)*r,y=(float)Math.sin(a)*r,xx=(float)Math.cos(b)*r,yy=(float)Math.sin(b)*r;
   quad(x,y,-back,x,y,-front,xx,yy,-front,xx,yy,-back,(float)Math.cos((a+b)/2),(float)Math.sin((a+b)/2),0,(i&1)==0?rim:shade(rgb,.65f));
   quad(0,0,-front,xx,yy,-front,x,y,-front,0,0,-front,0,0,-1,rgb);
  }
 }
 private void quad(float ax,float ay,float az,float bx,float by,float bz,float cx,float cy,float cz,float dx,float dy,float dz,float nx,float ny,float nz,int rgb){
  vertex(ax,ay,az,0,0,nx,ny,nz,rgb);vertex(bx,by,bz,0,1,nx,ny,nz,rgb);vertex(cx,cy,cz,1,1,nx,ny,nz,rgb);vertex(dx,dy,dz,1,0,nx,ny,nz,rgb);
 }
 private void vertex(float x,float y,float z,float u,float v,float nx,float ny,float nz,int rgb){var pose=p.last();out.addVertex(pose,x,y,z).setColor((rgb>>16)&255,(rgb>>8)&255,rgb&255,255).setUv(u,v).setOverlay(overlay).setLight(light).setNormal(pose,nx,ny,nz);}
 private static int shade(int rgb,float f){return ((int)(((rgb>>16)&255)*f)<<16)|((int)(((rgb>>8)&255)*f)<<8)|(int)((rgb&255)*f);}
 static final class Motion {
  private double last=Double.NaN,a,b,c;
  void sample(double time,double x,double y,double z){
   double dt=time-last;if(!Double.isFinite(dt)||dt<0||dt>20){a=x;b=y;c=z;}else{a=PhysicalPanelLayout.approach(a,x,dt);b=PhysicalPanelLayout.approach(b,y,dt);c=PhysicalPanelLayout.approach(c,z,dt);}last=time;
  }
  double a(){return a;}double b(){return b;}double c(){return c;}
 }
}
