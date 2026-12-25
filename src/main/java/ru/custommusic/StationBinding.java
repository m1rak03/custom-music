package ru.custommusic;
import java.util.UUID;
import java.util.Objects;
/** Persistent two-sided placement identity, not an access token. */
public record StationBinding(UUID id,long position) {
    public StationBinding {Objects.requireNonNull(id);}
    public static boolean reciprocal(UUID a,long apos,StationBinding apeer,UUID b,long bpos,StationBinding bpeer){
        return a!=null&&b!=null&&!a.equals(b)&&apeer!=null&&bpeer!=null
            &&apos!=bpos&&apeer.id.equals(b)&&apeer.position==bpos&&bpeer.id.equals(a)&&bpeer.position==apos;
    }
    public static boolean adjacent(int ax,int ay,int az,int bx,int by,int bz){
        return Math.abs((long)ax-bx)+Math.abs((long)ay-by)+Math.abs((long)az-bz)==1;
    }
}
