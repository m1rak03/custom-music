package ru.custommusic.client;
/** Clips the scaled/offset image to the physical canvas while adjusting UVs, without per-tile work. */
public final class ProjectionLayout {
 public record Rect(double x0,double y0,double x1,double y1,float uAtMin,float uAtMax,float vTop,float vBottom){public boolean visible(){return x1>x0&&y1>y0;}}
 public static Rect fit(int width,int height,int aspect,int scale,int offsetX,int offsetY,VideoSessions.Frame frame){
  double cx=(1-width)/2d,cy=(height-1)/2d;var size=VideoFit.fit(width,height,aspect,frame.aspect());double w=size.width()*scale/100d,h=size.height()*scale/100d;
  double imageX=cx-offsetX/4d,imageY=cy+offsetY/4d,left=imageX-w/2,right=imageX+w/2,bottom=imageY-h/2,top=imageY+h/2;
  double x0=Math.max(.5-width,left),x1=Math.min(.5,right),y0=Math.max(-.5,bottom),y1=Math.min(height-.5,top);
  float du=frame.u1()-frame.u0(),dv=frame.v1()-frame.v0();return new Rect(x0,y0,x1,y1,(float)(frame.u1()-(x0-left)/w*du),(float)(frame.u1()-(x1-left)/w*du),(float)(frame.v1()-(y1-bottom)/h*dv),(float)(frame.v1()-(y0-bottom)/h*dv));
 }
}
