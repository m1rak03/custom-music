package ru.custommusic;

import java.util.List;

/** Exact ordered wired-source navigation. The existing forward command ID remains compatible. */
public final class AudioSourceNavigation {
    public static final int PREVIOUS=3;
    public static final int NEXT=15;
    private AudioSourceNavigation(){}
    public static <T> T step(List<T> sources,T selected,boolean previous){
        if(sources.isEmpty())return null;
        int at=selected==null?-1:sources.indexOf(selected);
        if(at<0)return previous?sources.getLast():sources.getFirst();
        return sources.get(Math.floorMod(at+(previous?-1:1),sources.size()));
    }
}
