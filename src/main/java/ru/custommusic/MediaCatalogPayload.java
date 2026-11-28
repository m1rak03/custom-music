package ru.custommusic;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
/** ACL-filtered catalog metadata only. Never contains filenames, tokens or server paths. */
public record MediaCatalogPayload(UUID device,int offset,int total,List<Entry> entries,String error) implements CustomPacketPayload {
 public record Entry(UUID id,String title){}
 public static Consumer<MediaCatalogPayload> client=p->{};
 public static final Type<MediaCatalogPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"media_catalog"));
 public static final StreamCodec<RegistryFriendlyByteBuf,MediaCatalogPayload> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.device);b.writeVarInt(p.offset);b.writeVarInt(p.total);b.writeVarInt(p.entries.size());for(var e:p.entries){b.writeUUID(e.id);b.writeUtf(e.title,128);}b.writeUtf(p.error,64);},b->{UUID id=b.readUUID();int offset=b.readVarInt(),total=b.readVarInt(),n=b.readVarInt();if(offset<0||total<0||total>1024||n<0||n>8)throw new IllegalArgumentException("Invalid catalog page");var entries=new ArrayList<Entry>();for(int i=0;i<n;i++)entries.add(new Entry(b.readUUID(),b.readUtf(128)));return new MediaCatalogPayload(id,offset,total,List.copyOf(entries),b.readUtf(64));});
 public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
