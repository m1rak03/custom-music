package ru.custommusic;
import java.util.ArrayList;
import java.util.List;

/** A single axis only. Invalid user selection has no cells; differences cannot wrap. */
final class CablePullLine {
    static final int LIMIT=16;
    record Cell(int x,int y,int z){}
    private CablePullLine(){}
    static List<Cell> between(Cell a, Cell b){
        long x=(long)b.x-a.x,y=(long)b.y-a.y,z=(long)b.z-a.z;
        if((x==0?0:1)+(y==0?0:1)+(z==0?0:1)>1)return List.of();
        long distance=Math.max(Math.abs(x),Math.max(Math.abs(y),Math.abs(z)));
        if(distance>=LIMIT)return List.of();
        var out=new ArrayList<Cell>((int)distance+1);
        for(int i=0;i<=distance;i++)out.add(new Cell(a.x+i*Long.signum(x),a.y+i*Long.signum(y),a.z+i*Long.signum(z)));
        return List.copyOf(out);
    }
}
