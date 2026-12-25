package ru.custommusic.client;

import java.util.*;
import java.util.function.IntPredicate;

/** Pure projection and hit testing of a bounded, already authorized relative
 * topology snapshot. No world, block lookup, media state, or private data. */
public final class MediaNetworkMapLayout {
    public static final int MAX_NODES=256;
    private static final int MARKER_CELL=8;
    private MediaNetworkMapLayout(){}

    public record Position(int x,int y,int z){}
    public record Pixel(int x,int y){}

    // Prefer an intuitive top-down plan when it does not hide other nodes.
    // For stacked/three-dimensional networks choose a projection with better
    // marker separation, rather than silently dropping the vertical axis.
    private enum View {
        XZ { double u(Position p){return p.x;} double v(Position p){return p.z;} },
        XY { double u(Position p){return p.x;} double v(Position p){return -(double)p.y;} },
        ZY { double u(Position p){return p.z;} double v(Position p){return -(double)p.y;} },
        ISO { double u(Position p){return ((double)p.x-p.z)*0.8660254037844386;}
              double v(Position p){return ((double)p.x+p.z)*0.5-p.y;} },
        ALT_ISO { double u(Position p){return ((double)p.x+p.z)*0.8660254037844386;}
                  double v(Position p){return ((double)p.x-p.z)*0.5-p.y;} };
        abstract double u(Position p);
        abstract double v(Position p);
    }

    /** Coordinates are inclusive within the supplied screen rectangle.
     * Empty and degenerate viewports are safe; colliding nodes remain in the
     * output and can be selected via the independent device list. */
    public static List<Pixel> project(List<Position> nodes,int x,int y,int width,int height){
        Objects.requireNonNull(nodes);
        if(nodes.size()>MAX_NODES)throw new IllegalArgumentException("Network map node limit");
        if(nodes.isEmpty())return List.of();
        for(var node:nodes)Objects.requireNonNull(node);
        long right=Math.min(Integer.MAX_VALUE,(long)x+Math.max(1,width)-1L);
        long bottom=Math.min(Integer.MAX_VALUE,(long)y+Math.max(1,height)-1L);
        boolean vertical=false;int firstY=nodes.getFirst().y;
        for(var node:nodes)if(node.y!=firstY){vertical=true;break;}
        List<Pixel> best=List.of();int bestCells=-1,bestPixels=-1;
        for(View view:View.values()){
            if(!vertical&&view!=View.XZ)continue;
            List<Pixel> candidate=fit(nodes,view,x,y,right,bottom);
            Set<Long> occupied=new HashSet<>(),exact=new HashSet<>();
            for(var pixel:candidate){
                exact.add(pair(pixel.x,pixel.y));
                occupied.add(pair((int)(((long)pixel.x-x)/MARKER_CELL),(int)(((long)pixel.y-y)/MARKER_CELL)));
            }
            int cells=occupied.size(),pixels=exact.size();
            if(cells>bestCells||(cells==bestCells&&pixels>bestPixels)){
                best=candidate;bestCells=cells;bestPixels=pixels;
            }
        }
        return List.copyOf(best);
    }

    private static long pair(int x,int y){return ((long)x<<32)|(y&0xffffffffL);}

    private static List<Pixel> fit(List<Position> nodes,View view,long left,long top,long right,long bottom){
        double minU=Double.POSITIVE_INFINITY,maxU=Double.NEGATIVE_INFINITY;
        double minV=Double.POSITIVE_INFINITY,maxV=Double.NEGATIVE_INFINITY;
        for(var node:nodes){
            double u=view.u(node),v=view.v(node);
            minU=Math.min(minU,u);maxU=Math.max(maxU,u);
            minV=Math.min(minV,v);maxV=Math.max(maxV,v);
        }
        double w=right-left,h=bottom-top;
        double innerW=w-2*Math.min(8,w*0.25),innerH=h-2*Math.min(8,h*0.25);
        double rangeU=maxU-minU,rangeV=maxV-minV;
        double scaleU=rangeU==0?Double.POSITIVE_INFINITY:innerW/rangeU;
        double scaleV=rangeV==0?Double.POSITIVE_INFINITY:innerH/rangeV;
        // Keep aspect ratio except for a truly one-pixel/degenerate axis;
        // then the other axis can still display a vertical/horizontal line.
        double common=Math.min(scaleU,scaleV);
        if(!Double.isFinite(common))common=0;
        double sx=w==0?0:h==0?finiteScale(scaleU):common;
        double sy=h==0?0:w==0?finiteScale(scaleV):common;
        double centerU=minU+rangeU*0.5,centerV=minV+rangeV*0.5;
        double cx=left+w*0.5,cy=top+h*0.5;
        var pixels=new ArrayList<Pixel>(nodes.size());
        for(var node:nodes){
            int px=rounded(cx+(view.u(node)-centerU)*sx,left,right);
            int py=rounded(cy+(view.v(node)-centerV)*sy,top,bottom);
            pixels.add(new Pixel(px,py));
        }
        return pixels;
    }

    private static double finiteScale(double scale){return Double.isFinite(scale)?scale:0;}
    private static int rounded(double value,long min,long max){return (int)Math.max(min,Math.min(max,Math.round(value)));}

    /** Inclusive radius. Ignore hidden/filtered marker indices, choose the
     * nearest eligible one, and break exact ties in original index order. */
    public static int nearest(List<Pixel> nodes,double x,double y,int radius,IntPredicate allowed){
        Objects.requireNonNull(nodes);Objects.requireNonNull(allowed);
        if(nodes.size()>MAX_NODES)throw new IllegalArgumentException("Network map node limit");
        if(radius<0||!Double.isFinite(x)||!Double.isFinite(y))return -1;
        int best=-1;double bestDistance=(double)radius*radius;
        for(int i=0;i<nodes.size();i++){
            if(!allowed.test(i))continue;
            Pixel p=Objects.requireNonNull(nodes.get(i));
            double dx=p.x()-x,dy=p.y()-y,distance=dx*dx+dy*dy;
            if(distance<=bestDistance&&(best==-1||distance<bestDistance)){
                best=i;bestDistance=distance;
            }
        }
        return best;
    }
}
