package ru.custommusic;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

/** Main-server-thread reservation for the recording studio's single disc slot. */
final class LegacyRecordingGate<T> {
    static final class Lease<T> {
        final UUID owner; final T target; final long started;
        private long progress,bytes; private boolean verifying;
        Lease(UUID owner,T target,long now){this.owner=owner;this.target=target;started=progress=now;}
        long bytes(){return bytes;}
        boolean verifying(){return verifying;}
    }
    private final long maxBytes,idle,total;
    private final Map<UUID,Lease<T>> owners=new HashMap<>();
    private final Map<T,Lease<T>> targets=new IdentityHashMap<>();
    LegacyRecordingGate(long maxBytes,long idle,long total){this.maxBytes=maxBytes;this.idle=idle;this.total=total;}
    Lease<T> reserve(UUID owner,T target,long now){
        if(owner==null||target==null||owners.containsKey(owner)||targets.containsKey(target))return null;
        var lease=new Lease<>(owner,target,now);owners.put(owner,lease);targets.put(target,lease);return lease;
    }
    boolean live(Lease<T> lease,long now){
        return lease!=null&&owners.get(lease.owner)==lease&&targets.get(lease.target)==lease
            &&now-lease.progress>=0&&now-lease.progress<idle&&now-lease.started>=0&&now-lease.started<total;
    }
    boolean accept(Lease<T> lease,long offset,int count,long now){
        if(!live(lease,now)||lease.verifying||offset!=lease.bytes||count<=0||count>maxBytes-lease.bytes)return false;
        lease.bytes+=count;lease.progress=now;return true;
    }
    boolean beginVerification(Lease<T> lease,long offset,long now){
        if(!live(lease,now)||lease.verifying||offset!=lease.bytes||offset<=0)return false;
        lease.verifying=true;lease.progress=now;return true;
    }
    void release(Lease<T> lease){
        if(lease!=null){owners.remove(lease.owner,lease);targets.remove(lease.target,lease);}
    }
}
