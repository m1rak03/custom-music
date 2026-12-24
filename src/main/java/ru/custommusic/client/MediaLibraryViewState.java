package ru.custommusic.client;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

/** Pure request ownership and fixed-page geometry for the authorized catalog browser. */
final class MediaLibraryViewState {
    static final int PAGE_SIZE=8,MAX_TOTAL=2048;
    static final long REFRESH_MS=8000;
    private static final AtomicLong NONCES=new AtomicLong();
    record Context(Object level,Object connection,Object player,Object menu,Object display,UUID device) {
        boolean matches(Context other){
            return other!=null&&level!=null&&connection!=null&&player!=null&&menu!=null&&display!=null&&device!=null
                &&level==other.level&&connection==other.connection&&player==other.player&&menu==other.menu
                &&display==other.display&&device.equals(other.device);
        }
    }
    record Ticket(long nonce,int offset,List<UUID> ids,long sentAt) {}
    private final Context context;
    private Ticket pending;
    MediaLibraryViewState(Context context){this.context=Objects.requireNonNull(context);}
    boolean current(Context live){return context.matches(live);}
    Ticket begin(int offset,List<UUID> ids,long now){
        pending=new Ticket(NONCES.incrementAndGet(),Math.max(0,offset),ids==null?null:List.copyOf(ids),now);
        return pending;
    }
    Ticket accept(Context live,UUID device,long nonce){
        if(!current(live)||!Objects.equals(context.device(),device)||pending==null||pending.nonce()!=nonce)return null;
        Ticket result=pending;pending=null;return result;
    }
    void invalidate(){pending=null;}
    boolean waiting(){return pending!=null;}
    boolean timedOut(long now){return pending!=null&&now-pending.sentAt()>=6000;}
    /** The server clamps offset to [0,total]; do not display a mismatched page or unrequested filtered ID. */
    static boolean validPage(Ticket ticket,int offset,int total,List<UUID> entries){
        if(ticket==null||total<0||total>MAX_TOTAL||offset!=Math.min(ticket.offset(),total)
                ||entries==null||entries.size()>PAGE_SIZE||entries.size()!=Math.min(PAGE_SIZE,total-offset))return false;
        if(entries.stream().anyMatch(Objects::isNull)||new HashSet<>(entries).size()!=entries.size())return false;
        return ticket.ids()==null||ticket.ids().containsAll(entries)&&total<=ticket.ids().size();
    }
    static boolean pageExpired(long received,long now){return now-received>=REFRESH_MS;}
    static int lastPage(int total){return total<=0?0:((total-1)/PAGE_SIZE)*PAGE_SIZE;}
    /** Null is all, not empty. Stable ordering avoids requerying on MRU order-only changes. */
    static List<UUID> filter(List<UUID> ids){return ids==null?null:ids.stream().distinct().sorted().toList();}

    record Layout(float scale,int width,int height,int x,int contentWidth){
        static Layout fit(int width,int height){return fit(width,height,100);}
        static Layout fit(int width,int height,int percent){
            var viewport=UiViewport.fit(width,height,500,350,percent);
            float scale=viewport.scale();
            int virtualWidth=viewport.width(),virtualHeight=viewport.height();
            int content=Math.min(620,virtualWidth-24);
            return new Layout(scale,virtualWidth,virtualHeight,(virtualWidth-content)/2,content);
        }
        int rowY(int index){return 130+19*index;}
        int statusY(){return height-62;}
        int footerY(){return height-27;}
    }
}
