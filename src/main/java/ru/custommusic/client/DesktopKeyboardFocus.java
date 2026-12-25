package ru.custommusic.client;
import java.util.*;
/** A live control identity, not a row number in a mutable list. */
final class DesktopKeyboardFocus {
    record Key(Object window,int x,int y,int w,int h,String label){}
    private Key selected;
    Key current(List<Key> visible){
        if(selected==null)return null;
        if(Collections.frequency(visible,selected)!=1)selected=null;
        return selected;
    }
    Key move(List<Key> visible,int direction){
        Key current=current(visible);var valid=visible.stream().filter(k->Collections.frequency(visible,k)==1).toList();
        if(valid.isEmpty()){selected=null;return null;}
        int at=valid.indexOf(current);
        selected=valid.get(at<0?(direction<0?valid.size()-1:0):Math.floorMod(at+(direction<0?-1:1),valid.size()));
        return selected;
    }
    void clear(){selected=null;}
}
