package ru.custommusic;

/** Advance only past one known cell on the current sight ray. The caller must verify
 * that the cell is a successfully placed cable belonging to the same pull. */
final class CablePullSight {
    private CablePullSight(){}
    static double pastCell(double x,double y,double z,double endX,double endY,double endZ,int bx,int by,int bz){
        double t=Math.min(exit(x,endX,bx),Math.min(exit(y,endY,by),exit(z,endZ,bz)));
        // A non-finite or out-of-segment exit means the ray cannot safely continue.
        // A tiny epsilon is required at cell boundaries; remain inside the original segment.
        return Double.isFinite(t)&&t>=-1e-8&&t<1 ? Math.min(1,Math.max(0,t)+1e-7) : Double.NaN;
    }
    private static double exit(double origin,double end,int cell){
        double d=end-origin;
        if(!Double.isFinite(origin)||!Double.isFinite(end)||!Double.isFinite(d))return Double.NaN;
        if(d==0)return origin>=cell&&origin<=cell+1d?Double.POSITIVE_INFINITY:Double.NaN;
        return ((d>0?cell+1d:cell)-origin)/d;
    }
}
