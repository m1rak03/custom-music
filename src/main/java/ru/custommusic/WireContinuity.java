package ru.custommusic;

import java.util.*;
import java.util.function.Function;

/** A bounded continuity check for an actual wired arm. The reader returns local cable geometry
 * only: no endpoint locations, identities, routes, configuration, media or network operations. */
public final class WireContinuity {
    public static final int MAX_SEGMENTS=32, RADIUS=6;
    public enum Family { NONE, UNSEEN, AUDIO, MEDIA }
    public enum State { NO_CABLE, UNKNOWN, NO_CONTACT, CONTACT }
    public enum Face {
        DOWN(0,-1,0), UP(0,1,0), NORTH(0,0,-1), SOUTH(0,0,1), WEST(-1,0,0), EAST(1,0,0);
        final int x,y,z;
        Face(int x,int y,int z){this.x=x;this.y=y;this.z=z;}
        public Face opposite(){return values()[ordinal()^1];}
    }
    public record Point(int x,int y,int z) {
        public Point step(Face f){return new Point(x+f.x,y+f.y,z+f.z);}
        public int distance(){return Math.abs(x)+Math.abs(y)+Math.abs(z);}
    }
    public record Port(Family family,int mask) {
        public static final Port EMPTY=new Port(Family.NONE,0), UNSEEN=new Port(Family.UNSEEN,0);
        public Port {Objects.requireNonNull(family);if(mask<0||mask>63)throw new IllegalArgumentException("Invalid cable face mask");}
        boolean has(Face face){return (mask & (1<<face.ordinal()))!=0;}
    }
    public record Result(State state,Family family,int segments,boolean limited,boolean unseen) {}
    private static final Point ORIGIN=new Point(0,0,0);
    private WireContinuity(){}
    public static Result trace(Face face,Function<Point,Port> reader){
        Point start=ORIGIN.step(Objects.requireNonNull(face));Port first=Objects.requireNonNull(reader.apply(start));
        State state=switch(first.family){case NONE->State.NO_CABLE;case UNSEEN->State.UNKNOWN;
            case AUDIO,MEDIA->first.has(face.opposite())?State.CONTACT:State.NO_CONTACT;};
        if(state!=State.CONTACT)return new Result(state,first.family,0,false,state==State.UNKNOWN);
        Map<Point,Port> observed=new HashMap<>();observed.put(start,first);
        Set<Point> accepted=new HashSet<>();accepted.add(start);
        var todo=new ArrayDeque<Point>();todo.add(start);
        boolean limit=false,unseen=false;
        while(!todo.isEmpty()){
            var at=todo.remove();var part=observed.get(at);
            for(Face dir:Face.values()){
                if(!part.has(dir))continue;
                var next=at.step(dir);
                if(next.equals(ORIGIN)||accepted.contains(next))continue;
                if(next.distance()>RADIUS){limit=true;continue;}
                var other=observed.computeIfAbsent(next,p->Objects.requireNonNull(reader.apply(p)));
                if(other.family==Family.UNSEEN){unseen=true;continue;}
                if(other.family!=first.family||!other.has(dir.opposite()))continue;
                if(accepted.size()>=MAX_SEGMENTS){limit=true;continue;}
                accepted.add(next);todo.add(next);
            }
        }
        return new Result(State.CONTACT,first.family,accepted.size(),limit,unseen);
    }
}
