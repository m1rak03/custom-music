package ru.custommusic.client;

import ru.custommusic.StorageReadProtocol;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Stop-and-wait READ state. All transitions are short and never block on IO. */
final class StorageReadCoordinator {
    static final class Scope {}
    record Chunk(long offset,String text,byte[] data) {}

    static final class Pending {
        final Scope scope;
        final Object route;
        final UUID file,nonce=UUID.randomUUID();
        final long offset;
        final boolean metadataOnly;
        final CompletableFuture<Chunk> result=new CompletableFuture<>();
        private boolean dispatched;
        Pending(Scope scope,Object route,UUID file,long offset,boolean metadataOnly) {
            this.scope=scope;this.route=route;this.file=file;this.offset=offset;this.metadataOnly=metadataOnly;
        }
        String requestText(){return StorageReadProtocol.request(nonce,metadataOnly);}
    }

    private Object connection,world,player;
    private WeakReference<Object> unloadedWorld=new WeakReference<>(null), loggedOutConnection=new WeakReference<>(null);
    private Scope scope;
    private Pending pending;

    synchronized Scope update(Object nextConnection,Object nextWorld,Object nextPlayer) {
        // Unload/logout can be emitted before Minecraft clears its fields.
        // A queued callback must not manufacture a new scope for those old objects.
        if(nextConnection!=null&&nextConnection==loggedOutConnection.get()){
            nextConnection=null;nextWorld=null;nextPlayer=null;
        }else if(nextConnection!=null)loggedOutConnection.clear();
        if(nextWorld!=null&&nextWorld==unloadedWorld.get()){nextWorld=null;nextPlayer=null;}
        else if(nextWorld!=null)unloadedWorld.clear();
        if(connection==nextConnection&&world==nextWorld&&player==nextPlayer)return scope;
        cancelPending("Storage world changed");
        connection=nextConnection;world=nextWorld;player=nextPlayer;
        scope=connection!=null&&world!=null&&player!=null?new Scope():null;
        return scope;
    }

    synchronized Scope unload(Object unloaded){
        if(world==unloaded&&unloaded!=null){
            unloadedWorld=new WeakReference<>(unloaded);
            cancelPending("Storage world unloaded");
            world=null;player=null;scope=null;
        }
        return scope;
    }

    synchronized void logout(){
        if(connection!=null)loggedOutConnection=new WeakReference<>(connection);
        if(world!=null)unloadedWorld=new WeakReference<>(world);
        cancelPending("Disconnected");
        connection=null;world=null;player=null;scope=null;
    }

    synchronized boolean current(Scope candidate){return candidate!=null&&candidate==scope;}

    synchronized Pending begin(Scope candidate,Object route,UUID file,long offset,boolean metadataOnly)throws IOException{
        if(!current(candidate)||pending!=null)throw new IOException("Stale storage route");
        return pending=new Pending(candidate,route,file,offset,metadataOnly);
    }

    /** A Minecraft.execute callback queued before timeout/logout cannot send later. */
    synchronized boolean dispatch(Pending read){
        if(pending!=read||!current(read.scope)||read.dispatched||read.result.isDone())return false;
        read.dispatched=true;
        return true;
    }

    synchronized boolean receive(UUID file,long offset,String text,byte[] data){
        var read=pending;
        if(read==null||!read.dispatched||!current(read.scope)||!read.file.equals(file)
                ||(offset>=0&&offset!=read.offset))return false;
        var body=StorageReadProtocol.body(read.nonce,text);
        if(body.isEmpty())return false;
        return read.result.complete(new Chunk(offset,body.get(),data));
    }

    synchronized void forgetRoute(Object route){
        if(pending!=null&&pending.route==route)cancelPending("Storage route expired");
    }

    synchronized void fail(Pending read,String reason){
        if(pending==read)cancelPending(reason);
    }

    synchronized void finish(Pending read){
        if(pending==read)cancelPending("Storage read ended");
    }

    private void cancelPending(String reason){
        var old=pending;pending=null;
        if(old!=null)old.result.completeExceptionally(new IOException(reason));
    }
}
