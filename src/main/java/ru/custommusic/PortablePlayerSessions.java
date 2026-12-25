package ru.custommusic;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.custommusic.media.*;

/** Sessions are ephemeral and scoped to the running level and actual carried equipment. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class PortablePlayerSessions {
    private static final Map<MinecraftServer,Book> BOOKS=new IdentityHashMap<>();
    private static final ThreadPoolExecutor IO=new ThreadPoolExecutor(2,2,30,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(24),r->{var t=new Thread(r,"CustomMusic portable media reader");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    static { IO.allowCoreThreadTimeOut(true); }
    private PortablePlayerSessions(){}
    static final class Book {
        final Function<UUID,ServerPlayer> players;
        final Function<UUID,PublishedMediaStore.Item> publications;
        final BiConsumer<ServerPlayer,CustomPacketPayload> deliver;
        Book(MinecraftServer server){
            this(id->server.getPlayerList().getPlayer(id),id->{var service=ServerMediaLibrary.service(server);return service==null?null:service.audioItem(id);},
                (p,packet)->PacketDistributor.sendToPlayer(p,packet));
        }
        Book(Function<UUID,ServerPlayer> players,Function<UUID,PublishedMediaStore.Item> publications,BiConsumer<ServerPlayer,CustomPacketPayload> deliver){
            this.players=players;this.publications=publications;this.deliver=deliver;
        }
        final Map<UUID,Source> sources=new LinkedHashMap<>();
        final Set<UUID> listeners=new LinkedHashSet<>();
        final Map<UUID,View> views=new HashMap<>();
        final Map<UUID,Integer> lastResync=new HashMap<>();
        final LinkedHashMap<UUID,Integer> lastDenied=new LinkedHashMap<>();
        int readTick=-1, reads;
    }
    static final class Source {
        final UUID session=UUID.randomUUID(),owner,device,asset;
        final ServerLevel level;
        final Path file;
        final PublishedMediaStore.Item publication;
        PortableTrackIndex index;
        long started;
        int fileCheckAt;boolean checkingFile;
        Source(ServerPlayer p,UUID device,PublishedMediaStore.Item item,Path file){
            owner=p.getUUID();level=p.serverLevel();this.device=device;asset=item.id();publication=item;this.file=file;
        }
        long elapsed(){return Math.max(0,(System.nanoTime()-started)/1_000_000);}
    }
    static final class View {
        final UUID handle=UUID.randomUUID();
        final Source source;
        final long cycle;
        final PortablePlayerNetwork.Cue cue;
        int offset,lastReadTick=Integer.MIN_VALUE;
        boolean inFlight;
        View(Source s,long elapsed){
            source=s;cycle=elapsed/s.index.durationMs();
            long ms=elapsed%s.index.durationMs();var point=s.index.cue(ms);offset=point.offset();
            cue=new PortablePlayerNetwork.Cue(handle,s.session,s.owner,s.level.dimension().location().toString(),offset,s.index.bytes(),(int)(ms-point.timeMs()),false);
        }
    }
    static boolean alive(ServerPlayer p){return p!=null&&!p.isFakePlayer()&&p.isAlive()&&!p.isSpectator()&&!p.hasDisconnected();}
    private static UUID disc(ItemStack s){
        if(!PortableMusicPlayerItem.publishedDisc(s))return null;
        String id=DiscData.id(s);return id.isEmpty()?null:UUID.fromString(id);
    }
    /** Dropping/losing either item stops playback. A duplicate same-ID player cannot extend a lease. */
    static boolean carries(ServerPlayer p,UUID device,UUID asset){
        if(!alive(p)||device==null||asset==null)return false;
        int devices=0;boolean disc=false;
        for(var list:List.of(p.getInventory().items,p.getInventory().offhand))for(var item:list){
            if(device.equals(PortableMusicPlayerItem.id(item)))devices++;
            if(!disc&&asset.equals(disc(item)))disc=true;
        }
        return devices==1&&disc;
    }
    private static boolean valid(MinecraftServer server,Book b,Source s){
        if(b.sources.get(s.owner)!=s||server.getLevel(s.level.dimension())!=s.level)return false;
        var owner=b.players.apply(s.owner);
        return alive(owner)&&owner.serverLevel()==s.level&&s.owner.equals(s.publication.owner())&&carries(owner,s.device,s.asset)&&s.publication.equals(b.publications.apply(s.asset));
    }
    private static double distance(ServerPlayer a,ServerPlayer b){
        return ru.custommusic.compat.MovingAudio.worldPosition(a.level(),a.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(b.level(),b.position()));
    }
    static boolean hears(ServerPlayer viewer,ServerPlayer owner,boolean optedIn){
        return alive(viewer)&&alive(owner)&&PortablePlayerPolicy.canHear(viewer==owner,optedIn,viewer.serverLevel()==owner.serverLevel(),distance(viewer,owner));
    }
    private static boolean authorized(MinecraftServer server,Book b,ServerPlayer p,View v){
        return BOOKS.get(server)==b&&activeRoute(server,b,p,v);
    }
    static boolean activeRoute(MinecraftServer server,Book b,ServerPlayer p,View v){
        return alive(p)&&b.players.apply(p.getUUID())==p&&b.views.get(p.getUUID())==v
            &&valid(server,b,v.source)&&hears(p,b.players.apply(v.source.owner),b.listeners.contains(p.getUUID()))
            &&v.cycle==v.source.elapsed()/v.source.index.durationMs();
    }
    private static void message(ServerPlayer p,String key){p.displayClientMessage(Component.translatable("portable.custommusic."+key),true);}
    public static void use(ServerPlayer p,InteractionHand hand){
        var held=p.getItemInHand(hand);
        if(!alive(p)||p.server.getPlayerList().getPlayer(p.getUUID())!=p||!held.is(CustomMusic.PORTABLE_MUSIC_PLAYER.get())||held.getCount()!=1)return;
        var previous=BOOKS.get(p.server);
        var existing=previous==null?null:previous.sources.get(p.getUUID());
        var other=p.getItemInHand(hand==InteractionHand.MAIN_HAND?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND);
        UUID asset=disc(other);
        switch(PortablePlayerPolicy.action(existing!=null,asset!=null)){
            case STOP_SHARED -> {remove(p.server,previous,existing);message(p,"stopped");return;}
            // Local playback is not a server session. Assign identity only; no media, paths or track metadata.
            case PRIVATE_PANEL -> {
                if(PortableMusicPlayerItem.id(held)==null){
                    PortableMusicPlayerItem.ensure(held);p.inventoryMenu.broadcastChanges();
                }
                return;
            }
            default -> {}
        }
        var b=BOOKS.computeIfAbsent(p.server,Book::new);
        if(p.getCooldowns().isOnCooldown(held.getItem())||b.sources.size()>=PortablePlayerPolicy.MAX_SOURCES){message(p,"busy");return;}
        var svc=ServerMediaLibrary.service(p.server);var item=svc==null?null:svc.audioItem(asset);
        if(item==null||!item.owner().equals(p.getUUID())||item.durationMs()<1){message(p,"invalid");return;}
        var file=svc.audioFile(asset);if(file==null){message(p,"invalid");return;}
        UUID device=PortableMusicPlayerItem.ensure(held);
        if(!carries(p,device,asset)){message(p,"invalid");return;}
        var s=new Source(p,device,item,file);b.sources.put(p.getUUID(),s);
        p.getCooldowns().addCooldown(held.getItem(),20);
        try{
            IO.execute(()->{
                PortableTrackIndex result;
                try{result=PortableTrackIndex.open(s.file,s.publication.bytes());}catch(IOException|RuntimeException ex){result=null;}
                final PortableTrackIndex index=result;
                if(p.server.isRunning())p.server.execute(()->{
                    if(BOOKS.get(p.server)!=b||b.sources.get(s.owner)!=s)return;
                    if(index==null||!valid(p.server,b,s)){remove(p.server,b,s);if(alive(p))message(p,"invalid");return;}
                    s.index=index;s.started=System.nanoTime();message(p,"started");assign(p.server,b,p);
                });
            });message(p,"loading");
        }catch(RejectedExecutionException busy){remove(p.server,b,s);message(p,"busy");}
    }
    public static void listen(ServerPlayer p,boolean enabled){
        if(!alive(p)||p.server.getPlayerList().getPlayer(p.getUUID())!=p)return;
        var b=BOOKS.computeIfAbsent(p.server,Book::new);
        if(enabled){
            if(b.listeners.contains(p.getUUID()))return;
            if(b.listeners.size()>=PortablePlayerPolicy.MAX_LISTENERS){
                int now=p.server.getTickCount();var last=b.lastDenied.get(p.getUUID());if(last!=null&&now-last<20)return;
                if(last==null&&b.lastDenied.size()>=256)b.lastDenied.pollFirstEntry();
                b.lastDenied.put(p.getUUID(),now);message(p,"busy");b.deliver.accept(p,new PortablePlayerNetwork.Refused());return;
            }
            b.lastDenied.remove(p.getUUID());
            b.listeners.add(p.getUUID());
        }else{
            b.listeners.remove(p.getUUID());if(!b.sources.containsKey(p.getUUID()))b.lastResync.remove(p.getUUID());var v=b.views.get(p.getUUID());
            if(v!=null&&!v.source.owner.equals(p.getUUID()))end(p.server,b,p.getUUID());
        }
    }
    private static void end(MinecraftServer server,Book b,UUID id){
        var old=b.views.remove(id);var viewer=b.players.apply(id);
        if(old!=null&&alive(viewer))b.deliver.accept(viewer,new PortablePlayerNetwork.Stop(old.handle));
    }
    private static void remove(MinecraftServer server,Book b,Source s){
        if(!b.sources.remove(s.owner,s))return;
        if(!b.listeners.contains(s.owner))b.lastResync.remove(s.owner);
        for(var e:List.copyOf(b.views.entrySet()))if(e.getValue().source==s)end(server,b,e.getKey());
    }
    private static void assign(MinecraftServer server,Book b,ServerPlayer viewer){
        if(!alive(viewer))return;
        Source best=null;double distance=Double.POSITIVE_INFINITY;
        for(var s:b.sources.values()){
            if(s.index==null)continue;
            var owner=b.players.apply(s.owner);
            if(!hears(viewer,owner,b.listeners.contains(viewer.getUUID())))continue;
            double d=distance(viewer,owner);
            if(owner==viewer){best=s;break;}
            if(d<distance){distance=d;best=s;}
        }
        var old=b.views.get(viewer.getUUID());long elapsed=best==null?0:best.elapsed();
        if(old!=null&&(old.source!=best||old.cycle!=elapsed/best.index.durationMs())){end(server,b,viewer.getUUID());old=null;}
        if(best==null||!valid(server,b,best))return;
        if(old==null){old=new View(best,elapsed);b.views.put(viewer.getUUID(),old);b.deliver.accept(viewer,old.cue);}
        else if(server.getTickCount()%20==0)b.deliver.accept(viewer,old.cue.pulse()); // heartbeat, not a restart
    }
    // Only an existing listener may restart its own decoder after local volume/output availability changes.
    static void resync(ServerPlayer p,UUID handle){
        var b=BOOKS.get(p.server);if(b==null)return;var v=b.views.get(p.getUUID());
        if(v==null||!v.handle.equals(handle)||!authorized(p.server,b,p,v))return;
        int now=p.server.getTickCount();Integer last=b.lastResync.get(p.getUUID());if(last!=null&&now-last<30)return;
        b.lastResync.put(p.getUUID(),now);end(p.server,b,p.getUUID());assign(p.server,b,p);
    }
    public static void read(ServerPlayer p,PortablePlayerNetwork.Read request){
        Book b=BOOKS.get(p.server);if(b==null)return;
        var v=b.views.get(p.getUUID());int now=p.server.getTickCount();
        if(v==null||!v.handle.equals(request.handle())||v.offset!=request.offset()||v.offset>=v.source.index.bytes()||v.inFlight||v.lastReadTick==now)return;
        if(b.readTick!=now){b.readTick=now;b.reads=0;}if(b.reads>=24)return;
        if(!authorized(p.server,b,p,v)){end(p.server,b,p.getUUID());return;}
        // Pull a short decoder window, never an arbitrary offset or ahead-of-playback bulk copy.
        var s=v.source;long ms=s.elapsed()%s.index.durationMs();
        int horizon=s.index.readHorizon(ms);
        if(v.offset>=horizon)return;
        final int offset=v.offset, count=Math.min(PortablePlayerPolicy.CHUNK,horizon-offset);
        v.inFlight=true;v.lastReadTick=now;b.reads++;
        try{
            IO.execute(()->{
                byte[] result=new byte[count];
                try(var f=FileChannel.open(s.file,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
                    if(f.size()!=s.publication.bytes())throw new IOException("Publication changed");
                    var buf=ByteBuffer.wrap(result);f.position(offset);while(buf.hasRemaining())if(f.read(buf)<0)throw new EOFException();
                }catch(IOException|RuntimeException ex){result=null;}
                final byte[] data=result;
                if(p.server.isRunning())p.server.execute(()->{
                    v.inFlight=false;
                    if(b.views.get(p.getUUID())!=v||v.offset!=offset)return;
                    if(!authorized(p.server,b,p,v)){end(p.server,b,p.getUUID());return;}
                    if(data==null){remove(p.server,b,s);return;}
                    v.offset+=count;
                    PacketDistributor.sendToPlayer(p,new PortablePlayerNetwork.Slice(v.handle,offset,data));
                });
            });
        }catch(RejectedExecutionException busy){v.inFlight=false;}
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var server=event.getServer();var b=BOOKS.get(server);advance(server,b,server.getTickCount()%5==0);
        if(b==null)return;
        for(var s:b.sources.values()){
            if(s.index==null||s.checkingFile||server.getTickCount()-s.fileCheckAt<40)continue;
            s.fileCheckAt=server.getTickCount();s.checkingFile=true;
            try{IO.execute(()->{
                boolean ok;
                try{ok=Files.isRegularFile(s.file,LinkOption.NOFOLLOW_LINKS)&&Files.size(s.file)==s.publication.bytes();}
                catch(IOException|RuntimeException ex){ok=false;}
                final boolean available=ok;
                if(server.isRunning())server.execute(()->{
                    s.checkingFile=false;
                    if(!available&&BOOKS.get(server)==b&&b.sources.get(s.owner)==s)remove(server,b,s);
                });
            });}catch(RejectedExecutionException busy){s.checkingFile=false;}
        }
    }
    static void advance(MinecraftServer server,Book b,boolean select){
        if(b==null||b.sources.isEmpty())return;
        for(var s:List.copyOf(b.sources.values()))if(!valid(server,b,s))remove(server,b,s);
        for(var e:List.copyOf(b.views.entrySet())){
            var viewer=b.players.apply(e.getKey());
            if(!alive(viewer)||!hears(viewer,b.players.apply(e.getValue().source.owner),b.listeners.contains(e.getKey())))end(server,b,e.getKey());
        }
        if(!select)return;
        var participants=new LinkedHashSet<>(b.sources.keySet());participants.addAll(b.listeners);
        for(var id:participants)assign(server,b,b.players.apply(id));
    }
    private static void leave(ServerPlayer player){
        var b=BOOKS.get(player.server);if(b==null)return;
        var id=player.getUUID();var source=b.sources.get(id);if(source!=null)remove(player.server,b,source);
        b.listeners.remove(id);b.lastDenied.remove(id);b.lastResync.remove(id);end(player.server,b,id);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p)leave(p);}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p)leave(p);}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e){BOOKS.remove(e.getServer());}
}
