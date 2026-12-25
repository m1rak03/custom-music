package ru.custommusic.network;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import ru.custommusic.*;
import java.util.*;

/** Server-only index of LOADED nodes. Work is queued by edits/chunk events, never polled for connectivity. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class AudioNetworks {
    private static final Map<ServerLevel,State> STATES=Collections.synchronizedMap(new IdentityHashMap<>());
    private static final class State {
        final Map<BlockPos,Set<BlockPos>> wireless=new HashMap<>();
        final CableGraph<BlockPos> graph=new CableGraph<>(p->{List<BlockPos> result=new ArrayList<>(6);for(Direction d:Direction.values())result.add(p.relative(d));result.addAll(wireless.getOrDefault(p,Set.of()));return result;},AudioNetworkConfig.CABLES.get(),AudioNetworkConfig.DEVICES.get());
        final Set<BlockPos> dirty=new HashSet<>(),sourceChanges=new HashSet<>();
        final Map<Long,Set<BlockPos>> chunks=new HashMap<>();
        final Map<Long,Optional<LevelChunk>> chunkChanges=new HashMap<>();
        final Set<Long> unloaded=new HashSet<>();
        final Map<BlockPos,Set<BlockPos>> subscribers=new HashMap<>();
        boolean limitsChanged;
    }
    private static State state(ServerLevel level){return STATES.computeIfAbsent(level,l->new State());}
    public static CableGraph.Kind kind(BlockState block){if(block.getBlock() instanceof ComputerBlock)return CableGraph.Kind.RELAY;if(block.is(CustomMusic.TRANSMITTER.get())||block.is(CustomMusic.RECEIVER_BLOCK.get()))return CableGraph.Kind.RELAY;if(block.is(CustomMusic.AUDIO_CABLE.get()))return CableGraph.Kind.CABLE;if(block.getBlock() instanceof SpeakerBlock)return AudioEquipment.of(block).emits()?CableGraph.Kind.SPEAKER:CableGraph.Kind.RELAY;if(block.is(CustomMusic.PLAYER.get())||block.is(CustomMusic.RADIO.get()))return CableGraph.Kind.SOURCE;return null;}
    public static void changed(Level level,BlockPos pos){if(level instanceof ServerLevel server)state(server).dirty.add(pos.immutable());}
    public static void sourceChanged(MusicEntity music){if(music.getLevel() instanceof ServerLevel server)state(server).sourceChanges.add(music.getBlockPos());}
    public static void reloadLimits(){List<Map.Entry<ServerLevel,State>> entries;synchronized(STATES){entries=STATES.entrySet().stream().map(e->Map.entry(e.getKey(),e.getValue())).toList();}for(var entry:entries)entry.getKey().getServer().execute(()->entry.getValue().limitsChanged=true);}
    @SubscribeEvent public static void load(ChunkEvent.Load event){if(event.getLevel() instanceof ServerLevel level&&event.getChunk() instanceof LevelChunk chunk)level.getServer().execute(()->state(level).chunkChanges.put(chunk.getPos().toLong(),Optional.of(chunk)));}
    @SubscribeEvent public static void unload(ChunkEvent.Unload event){if(event.getLevel() instanceof ServerLevel level){long key=event.getChunk().getPos().toLong();level.getServer().execute(()->state(level).chunkChanges.put(key,Optional.empty()));}}
    @SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event){STATES.clear();}
    @SubscribeEvent public static void levelUnload(LevelEvent.Unload event){if(event.getLevel() instanceof ServerLevel level)STATES.remove(level);}
    @SubscribeEvent public static void tick(LevelTickEvent.Post event){if(event.getLevel() instanceof ServerLevel level)flush(level);}
    /** Also used by tests and menu actions to finish the current edit batch before querying. */
    public static void flush(ServerLevel level){
        State s=state(level);
        if(!s.chunkChanges.isEmpty()){
            for(var change:s.chunkChanges.entrySet()){
                Set<BlockPos> old=s.chunks.getOrDefault(change.getKey(),Set.of());s.dirty.addAll(old);
                if(change.getValue().isEmpty()){s.unloaded.add(change.getKey());continue;}
                s.unloaded.remove(change.getKey());LevelChunk chunk=change.getValue().get();var sections=chunk.getSections();
                for(int i=0;i<sections.length;i++)if(sections[i].maybeHas(block->kind(block)!=null)){
                    int y0=(chunk.getMinSection()+i)<<4;
                    for(int x=0;x<16;x++)for(int y=0;y<16;y++)for(int z=0;z<16;z++)if(kind(sections[i].getBlockState(x,y,z))!=null)s.dirty.add(new BlockPos(chunk.getPos().getMinBlockX()+x,y0+y,chunk.getPos().getMinBlockZ()+z));
                }
            }s.chunkChanges.clear();
        }
        boolean wirelessChanged=refreshWireless(level,s,!s.dirty.isEmpty());
        if(!wirelessChanged&&s.dirty.isEmpty()&&s.sourceChanges.isEmpty()&&!s.limitsChanged){s.unloaded.clear();return;}
        Set<BlockPos> affected=new HashSet<>();if(wirelessChanged){s.graph.invalidate();affected.addAll(s.graph.allNodes());}
        if(s.limitsChanged){s.graph.limits(AudioNetworkConfig.CABLES.get(),AudioNetworkConfig.DEVICES.get());affected.addAll(s.graph.allNodes());s.limitsChanged=false;}
        if(!s.dirty.isEmpty()){
            Set<BlockPos> edits=new HashSet<>(s.dirty);s.dirty.clear();
            for(BlockPos pos:edits){long chunk=ChunkPos.asLong(pos.getX()>>4,pos.getZ()>>4);var k=s.unloaded.contains(chunk)||!level.hasChunkAt(pos)?null:kind(level.getBlockState(pos));affected.add(pos);if(k==CableGraph.Kind.SOURCE||s.graph.kind(pos)==CableGraph.Kind.SOURCE)s.sourceChanges.add(pos);affected.addAll(s.graph.update(pos,k));
                if(k==null){Set<BlockPos> indexed=s.chunks.get(chunk);if(indexed!=null){indexed.remove(pos);if(indexed.isEmpty())s.chunks.remove(chunk);}}
                else s.chunks.computeIfAbsent(chunk,c->new HashSet<>()).add(pos);
            }
        }
        if(refreshWireless(level,s,!affected.isEmpty())){s.graph.invalidate();affected.addAll(s.graph.allNodes());}
        Set<BlockPos> speakers=new HashSet<>();
        for(BlockPos pos:affected)if(routedDevice(level,s,pos))speakers.add(pos);
        for(BlockPos source:s.sourceChanges)speakers.addAll(s.subscribers.getOrDefault(source,Set.of()));s.sourceChanges.clear();
        for(BlockPos pos:speakers)if(level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof SpeakerEntity speaker)route(level,s,speaker);
        // Server-authoritative headsets: transmitter binds to a source from its cable component.
        // No MP3 bytes, local file names or headset profiles are sent with this block update.
        for(var node:s.graph.allNodes())if(level.hasChunkAt(node)&&level.getBlockEntity(node) instanceof WirelessEntity tx&&tx.transmitter()){
            BlockPos source=null;
            if(!tx.headphones.isEmpty()){var network=s.graph.component(node);if(!network.overflow())source=network.nodes().stream().filter(n->s.graph.kind(n)==CableGraph.Kind.SOURCE&&level.hasChunkAt(n)&&level.getBlockEntity(n) instanceof MusicEntity).sorted(Comparator.comparingLong(BlockPos::asLong)).findFirst().orElse(null);}
            tx.setHeadphonesSource(source);
        }
        // Drop subscriptions for devices no longer indexed (including unloaded chunks).
        for(var set:s.subscribers.values())set.removeIf(p->!routedDevice(level,s,p));s.subscribers.values().removeIf(Set::isEmpty);s.unloaded.clear();
    }
    private static boolean routedDevice(ServerLevel l,State s,BlockPos p){return s.graph.kind(p)==CableGraph.Kind.SPEAKER||s.graph.kind(p)==CableGraph.Kind.RELAY&&l.hasChunkAt(p)&&l.getBlockEntity(p) instanceof SpeakerEntity e&&e.equipment()==AudioEquipment.DJ;}
    private static void route(ServerLevel level,State s,SpeakerEntity speaker){
        var component=s.graph.component(speaker.getBlockPos());List<BlockPos> sources=component.nodes().stream().filter(p->s.graph.kind(p)==CableGraph.Kind.SOURCE).sorted(Comparator.comparingLong(BlockPos::asLong)).toList();
        BlockPos selected=null;String status=component.overflow()?"too_large":!speaker.autoConnect?"unlinked":sources.isEmpty()?"no_source":"connected";
        if(status.equals("connected"))selected=sources.contains(speaker.preferredSource)?speaker.preferredSource:sources.get(0);
        for(var set:s.subscribers.values())set.remove(speaker.getBlockPos());
        MusicEntity source=null;if(selected!=null&&level.hasChunkAt(selected)&&level.getBlockEntity(selected) instanceof MusicEntity music){source=music;s.subscribers.computeIfAbsent(selected,k->new HashSet<>()).add(speaker.getBlockPos());}
        if(selected!=null&&source==null)status="no_source";
        speaker.applyRoute(source,status);
    }
    public static void cycle(SpeakerEntity speaker){if(!(speaker.getLevel() instanceof ServerLevel level))return;flush(level);State s=state(level);var component=s.graph.component(speaker.getBlockPos());var sources=component.nodes().stream().filter(p->s.graph.kind(p)==CableGraph.Kind.SOURCE).sorted(Comparator.comparingLong(BlockPos::asLong)).toList();int index=sources.indexOf(speaker.source);speaker.autoConnect=true;speaker.preferredSource=sources.isEmpty()?null:sources.get((index+1)%sources.size());route(level,s,speaker);speaker.sync();}
    public static void disconnect(SpeakerEntity speaker){speaker.autoConnect=false;speaker.preferredSource=speaker.source;speaker.applyRoute(null,"unlinked");if(speaker.getLevel() instanceof ServerLevel level){State s=state(level);for(var set:s.subscribers.values())set.remove(speaker.getBlockPos());}speaker.sync();}
    public static long traversals(ServerLevel level){return state(level).graph.traversals();}
    public static void reindexForTest(ServerLevel level,LevelChunk chunk,boolean loaded){state(level).chunkChanges.put(chunk.getPos().toLong(),loaded?Optional.of(chunk):Optional.empty());flush(level);}
    public static List<WirelessEntity> transmitters(ServerLevel level){return state(level).graph.allNodes().stream().filter(level::hasChunkAt).map(level::getBlockEntity).filter(WirelessEntity.class::isInstance).map(WirelessEntity.class::cast).filter(WirelessEntity::transmitter).toList();}
    /** Observation of the already-built wireless edge, checked against currently loaded exact endpoints. */
    public static boolean hasWirelessLink(ServerLevel level,WirelessEntity rx){
        if(rx==null||rx.transmitter()||rx.bound==null||rx.isRemoved()||rx.getLevel()!=level||!level.hasChunkAt(rx.getBlockPos())||level.getBlockEntity(rx.getBlockPos())!=rx)return false;
        var edges=state(level).wireless.getOrDefault(rx.getBlockPos(),Set.of());
        for(var pos:edges)if(level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof WirelessEntity tx&&!tx.isRemoved()
            &&tx.getLevel()==level&&tx.transmitter()&&rx.bound.equals(tx.network)
            &&ru.custommusic.compat.MovingAudio.worldPosition(level,pos).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(level,rx.getBlockPos()))<=tx.range*(double)tx.range)return true;
        return false;
    }
    private static boolean refreshWireless(ServerLevel level,State s,boolean force){
        if(!force&&s.dirty.isEmpty()&&s.chunkChanges.isEmpty()&&level.getGameTime()%20!=0)return false;
        List<WirelessEntity> devices=s.graph.allNodes().stream().filter(p->s.graph.kind(p)==CableGraph.Kind.RELAY&&!s.unloaded.contains(ChunkPos.asLong(p.getX()>>4,p.getZ()>>4))&&level.hasChunkAt(p)).map(level::getBlockEntity).filter(WirelessEntity.class::isInstance).map(WirelessEntity.class::cast).toList();
        var transmitters=WirelessTransmitterIndex.build(devices,WirelessEntity::transmitter,tx->tx.network);
        Map<BlockPos,Set<BlockPos>> edges=new HashMap<>();
        for(var rx:devices)if(rx!=null&&!rx.transmitter()&&rx.bound!=null)for(var tx:transmitters.matching(rx.bound)){
            double distance=ru.custommusic.compat.MovingAudio.worldPosition(level,rx.getBlockPos()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(level,tx.getBlockPos()));
            if(distance<=tx.range*tx.range){edges.computeIfAbsent(rx.getBlockPos(),k->new HashSet<>()).add(tx.getBlockPos());edges.computeIfAbsent(tx.getBlockPos(),k->new HashSet<>()).add(rx.getBlockPos());}
        }
        if(edges.equals(s.wireless))return false;s.wireless.clear();s.wireless.putAll(edges);return true;
    }    public static void group(SpeakerEntity control,java.util.function.Consumer<SpeakerEntity> action){if(!(control.getLevel() instanceof ServerLevel level))return;flush(level);State s=state(level);var component=s.graph.component(control.getBlockPos());if(component.overflow())return;for(var pos:component.nodes())if(level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof SpeakerEntity speaker&&speaker!=control&&speaker.equipment().emits()){action.accept(speaker);speaker.sync();}} public static void transport(SpeakerEntity control,int action){if(!(control.getLevel() instanceof ServerLevel level))return;flush(level);State s=state(level);var c=s.graph.component(control.getBlockPos());if(c.overflow())return;var music=c.nodes().stream().filter(p->s.graph.kind(p)==CableGraph.Kind.SOURCE&&level.hasChunkAt(p)).map(level::getBlockEntity).filter(MusicEntity.class::isInstance).map(MusicEntity.class::cast).toList();boolean play=music.stream().noneMatch(m->m.playing);for(var m:music)if(action!=0||m.playing!=play)m.action(action,0);} public static void stopPublished(ServerLevel level,UUID asset){
        State s=STATES.get(level);if(s==null)return;
        for(var pos:s.graph.allNodes())if(level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof MusicEntity music
          &&asset.toString().equals(DiscData.id(music.getItem(music.selected)))){
            music.playing=false;music.offsetMs=0;
            for(int slot=0;slot<music.getContainerSize();slot++)if(asset.toString().equals(DiscData.id(music.getItem(slot)))){
                DiscData.clear(music.getItem(slot));
            }
            music.changed();
        }
    }
    public static java.util.List<BlockPos> connectedDevices(ServerLevel level,BlockPos pos){flush(level);State s=state(level);var c=s.graph.component(pos);if(c.overflow())return java.util.List.of();return c.nodes().stream().filter(p->s.graph.kind(p)!=CableGraph.Kind.CABLE&&level.hasChunkAt(p)).sorted(java.util.Comparator.comparingLong(BlockPos::asLong)).toList();}}
