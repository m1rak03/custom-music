package ru.custommusic;
import java.util.*;import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;import net.minecraft.network.codec.StreamCodec;import net.minecraft.network.protocol.common.custom.CustomPacketPayload;import net.minecraft.resources.ResourceLocation;
public record VideoQueuePayload(UUID device,List<Entry> entries) implements CustomPacketPayload {
 public record Entry(String source,String title){}
 public static Consumer<VideoQueuePayload> client=p->{};
 public static final Type<VideoQueuePayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"video_queue"));
 public static final StreamCodec<RegistryFriendlyByteBuf,VideoQueuePayload> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.device);if(p.entries.size()>32)throw new IllegalArgumentException("Queue limit");b.writeVarInt(p.entries.size());for(var row:p.entries){b.writeUtf(row.source,2048);b.writeUtf(row.title,128);}},b->{var id=b.readUUID();int size=b.readVarInt();if(size<0||size>32)throw new IllegalArgumentException("Queue limit");var rows=new ArrayList<Entry>();for(int i=0;i<size;i++)rows.add(new Entry(b.readUtf(2048),b.readUtf(128)));return new VideoQueuePayload(id,List.copyOf(rows));});
 public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
