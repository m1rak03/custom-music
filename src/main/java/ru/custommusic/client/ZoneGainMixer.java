package ru.custommusic.client;

import java.util.*;
import java.util.function.Predicate;

/** Bounded client-only output multipliers. Identity keys ensure a replacement at
 * the same block position cannot inherit a listener's old selection. */
final class ZoneGainMixer<K> {
    static final int MAX_KEYS=256,MIN_FADE_MS=100,MAX_FADE_MS=2000;
    private final Map<K,Ramp> ramps=new IdentityHashMap<>();
    private Set<K> focused=identitySet();
    private static <T> Set<T> identitySet(){return Collections.newSetFromMap(new IdentityHashMap<>());}
    private static boolean parameters(float floor,int duration){return Float.isFinite(floor)&&floor>=0&&floor<=1&&duration>=MIN_FADE_MS&&duration<=MAX_FADE_MS;}
    private static final class Ramp {
        float from=1,target=1;
        long start;
        int duration=1;
        float at(long now){
            if(now<=start)return from;
            long elapsed=now-start;if(elapsed<0||elapsed>=duration)return target;
            double t=elapsed/(double)duration;t=t*t*(3-2*t);
            return (float)Math.max(0,Math.min(1,from+(target-from)*t));
        }
        void to(float next,int ms,long now){if(next==target)return;from=at(now);target=next;start=now;duration=ms;}
    }
    boolean select(Collection<K> universe,Collection<K> selected,float floor,int duration,long now){
        if(universe==null||selected==null||universe.size()>MAX_KEYS||selected.isEmpty()||selected.size()>MAX_KEYS||!parameters(floor,duration))return false;
        Set<K> available=identitySet(),wanted=identitySet();
        for(K k:universe){if(k==null)return false;available.add(k);}
        for(K k:selected){if(k==null||!available.contains(k))return false;wanted.add(k);}
        // Anything no longer in the authorized visible selection immediately falls
        // back to legacy (rather than retaining an invisible/replaced output).
        ramps.keySet().removeIf(k->!available.contains(k));focused=wanted;
        for(K k:available)ramps.computeIfAbsent(k,ignored->new Ramp()).to(focused.contains(k)?1:floor,duration,now);
        return true;
    }
    void retarget(float floor,int duration,long now){
        if(!active()||!parameters(floor,duration))return;
        for(var entry:ramps.entrySet())entry.getValue().to(focused.contains(entry.getKey())?1:floor,duration,now);
    }
    void clear(int duration,long now){
        if(!parameters(1,duration)){reset();return;}
        focused.clear();for(var ramp:ramps.values())ramp.to(1,duration,now);
    }
    float gain(K key,long now){var ramp=ramps.get(key);return ramp==null?1:ramp.at(now);}
    boolean contains(K key){return ramps.containsKey(key);}
    boolean focused(K key){return focused.contains(key);}
    boolean active(){return !focused.isEmpty();}
    boolean empty(){return ramps.isEmpty();}
    void reset(){ramps.clear();focused.clear();}
    void prune(Predicate<K> valid,long now){
        boolean hadFocus=active();
        ramps.keySet().removeIf(k->!valid.test(k));focused.removeIf(k->!ramps.containsKey(k));
        if(hadFocus&&!active()){reset();return;} // no selected output remains
        if(!active())ramps.values().removeIf(r->r.target==1&&r.at(now)==1);
    }
}
