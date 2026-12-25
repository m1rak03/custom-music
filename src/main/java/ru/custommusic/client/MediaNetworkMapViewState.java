package ru.custommusic.client;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

/** Pure request, validation, and bounded screen geometry for the read-only map. */
final class MediaNetworkMapViewState {
    static final int MAX_NODES=256,MAX_EDGES=768,RADIUS=64,PAGE_SIZE=7;
    static final long REFRESH_MS=8000,TIMEOUT_MS=6000,THROTTLE_MS=1100;
    private static final AtomicLong NONCES=new AtomicLong();
    record Scope(Object level,Object connection,Object player,Object menu,Object desktop,Object anchor,
                 Object pos,UUID device,int menuId){
        boolean matches(Scope other){
            return other!=null&&level!=null&&connection!=null&&player!=null&&menu!=null&&desktop!=null&&anchor!=null
                &&pos!=null&&device!=null&&level==other.level&&connection==other.connection&&player==other.player
                &&menu==other.menu&&desktop==other.desktop&&anchor==other.anchor&&Objects.equals(pos,other.pos)
                &&device.equals(other.device)&&menuId==other.menuId;
        }
    }
    static final class Throttle {
        private Long last;
        boolean acquire(long now){
            if(last!=null&&now-last<THROTTLE_MS)return false;
            last=now;return true;
        }
    }
    record Ticket(long nonce,long sentAt){}
    record NodeKey(int x,int y,int z,String kind){}
    record Link(int from,int to){}
    private final Scope scope;
    private Ticket pending;
    MediaNetworkMapViewState(Scope scope){this.scope=Objects.requireNonNull(scope);}
    boolean current(Scope live){return scope.matches(live);}
    Ticket begin(long now){return pending=new Ticket(NONCES.incrementAndGet(),now);}
    boolean accept(Scope live,Object pos,UUID device,int menuId,long nonce,long now){
        if(!current(live)||!Objects.equals(scope.pos(),pos)||!scope.device().equals(device)||scope.menuId()!=menuId
                ||pending==null||pending.nonce()!=nonce||timedOut(now))return false;
        pending=null;return true;
    }
    void invalidate(){pending=null;}
    boolean waiting(){return pending!=null;}
    boolean timedOut(long now){return pending!=null&&now-pending.sentAt()>=TIMEOUT_MS;}
    static boolean expired(long received,long now){return now-received>=REFRESH_MS;}
    static boolean validTopology(List<NodeKey> nodes,List<Link> edges){
        if(nodes==null||edges==null||nodes.isEmpty()||nodes.size()>MAX_NODES||edges.size()>MAX_EDGES)return false;
        Set<List<Integer>> positions=new HashSet<>();
        for(var n:nodes){
            if(n==null||n.kind()==null||Math.abs((long)n.x())>RADIUS||Math.abs((long)n.y())>RADIUS
                    ||Math.abs((long)n.z())>RADIUS||!positions.add(List.of(n.x(),n.y(),n.z())))return false;
        }
        if(!nodes.isEmpty()){
            var origin=nodes.getFirst();
            if(origin.x()!=0||origin.y()!=0||origin.z()!=0||!"COMPUTER".equals(origin.kind()))return false;
        }
        Set<Long> seen=new HashSet<>();
        var neighbours=new ArrayList<List<Integer>>(nodes.size());
        for(int i=0;i<nodes.size();i++)neighbours.add(new ArrayList<>());
        for(var edge:edges){
            if(edge==null||edge.from()<0||edge.to()>=nodes.size()||edge.from()>=edge.to())return false;
            long key=(long)edge.from()*MAX_NODES+edge.to();
            if(!seen.add(key))return false;
            var a=nodes.get(edge.from());var b=nodes.get(edge.to());
            if(Math.abs(a.x()-b.x())+Math.abs(a.y()-b.y())+Math.abs(a.z()-b.z())!=1
                    ||!"CABLE".equals(a.kind())&&!"CABLE".equals(b.kind()))return false;
            neighbours.get(edge.from()).add(edge.to());neighbours.get(edge.to()).add(edge.from());
        }
        BitSet visited=new BitSet(nodes.size());var queue=new ArrayDeque<Integer>();visited.set(0);queue.add(0);
        while(!queue.isEmpty())for(int next:neighbours.get(queue.remove()))if(!visited.get(next)){visited.set(next);queue.add(next);}
        return visited.cardinality()==nodes.size();
    }
    static int lastPage(int total,int per){return Math.max(0,(total-1)/Math.max(1,per));}
    record Layout(float scale,int width,int height,int x,int content,int graphWidth,int listX,int listWidth){
        static Layout fit(int width,int height){
            return fit(width,height,100);
        }
        static Layout fit(int width,int height,int percent){
            var v=UiViewport.fit(width,height,600,395,percent);
            float scale=v.scale();int vw=v.width(),vh=v.height();
            int content=Math.min(860,vw-24),x=(vw-content)/2,graph=content*56/100,listX=x+graph+6;
            return new Layout(scale,vw,vh,x,content,graph,listX,content-graph-6);
        }
        int panelsTop(){return 82;}
        int panelsBottom(){return height-111;}
        int rowY(int index){return panelsTop()+25+20*index;}
        int paginationY(){return panelsBottom()-24;}
        int detailsY(){return height-106;}
        int footerY(){return height-27;}
    }
}
