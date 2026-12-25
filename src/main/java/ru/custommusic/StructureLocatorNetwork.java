package ru.custommusic;
import java.util.*;import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;import net.minecraft.network.RegistryFriendlyByteBuf;import net.minecraft.network.codec.StreamCodec;import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;import net.minecraft.server.level.ServerPlayer;import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
public final class StructureLocatorNetwork {
 private StructureLocatorNetwork(){}
 public static final int DIM_PAGE=3,ROWS=5;
 public enum Op{BROWSE,SCAN,CLEAR}public enum Status{READY,SCANNING,FOUND,MISS,WAIT,CLEARED}
 public record Target(String dim,String structure,BlockPos pos){public Target{key(dim,false);key(structure,false);pos=Objects.requireNonNull(pos).immutable();}}
 static void key(String s,boolean empty){if(s==null||s.length()>255||(!empty||!s.isEmpty())&&(s.isEmpty()||ResourceLocation.tryParse(s)==null))throw new IllegalArgumentException("Invalid registry key");}
 public record Request(int menu,UUID token,long seq,Op op,String dim,String query,int dims,int page,String structure) implements CustomPacketPayload{
  public Request{Objects.requireNonNull(token);Objects.requireNonNull(op);if(menu<0||seq<0||query==null||query.length()>64||query.codePoints().anyMatch(Character::isISOControl)||dims<0||page<0)throw new IllegalArgumentException("Bad locator request");key(dim,true);key(structure,op!=Op.SCAN);}
  public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"locator_request"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,r)->{b.writeVarInt(r.menu);b.writeUUID(r.token);b.writeVarLong(r.seq);b.writeEnum(r.op);b.writeUtf(r.dim,255);b.writeUtf(r.query,64);b.writeVarInt(r.dims);b.writeVarInt(r.page);b.writeUtf(r.structure,255);},b->new Request(b.readVarInt(),b.readUUID(),b.readVarLong(),b.readEnum(Op.class),b.readUtf(255),b.readUtf(64),b.readVarInt(),b.readVarInt(),b.readUtf(255)));
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public record Reply(int menu,UUID token,long seq,Status status,String dim,List<String> dims,int dimPage,int dimPages,List<String> rows,int page,int pages,Target target) implements CustomPacketPayload{
  public Reply{Objects.requireNonNull(token);Objects.requireNonNull(status);key(dim,false);dims=List.copyOf(dims);rows=List.copyOf(rows);if(menu<0||seq<0||dims.size()>DIM_PAGE||rows.size()>ROWS||dimPage<0||dimPages<=dimPage||page<0||pages<=page)throw new IllegalArgumentException("Bad locator page");for(var k:dims)key(k,false);for(var k:rows)key(k,false);}
  public static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"locator_reply"));
  private static void write(RegistryFriendlyByteBuf b,List<String> keys){b.writeVarInt(keys.size());for(var k:keys)b.writeUtf(k,255);}
  private static List<String> read(RegistryFriendlyByteBuf b,int max){int n=b.readVarInt();if(n<0||n>max)throw new IllegalArgumentException("Invalid row count");var out=new ArrayList<String>(n);for(int i=0;i<n;i++)out.add(b.readUtf(255));return out;}
  public static final StreamCodec<RegistryFriendlyByteBuf,Reply> CODEC=StreamCodec.of((b,r)->{
   b.writeVarInt(r.menu);b.writeUUID(r.token);b.writeVarLong(r.seq);b.writeEnum(r.status);b.writeUtf(r.dim,255);write(b,r.dims);b.writeVarInt(r.dimPage);b.writeVarInt(r.dimPages);write(b,r.rows);b.writeVarInt(r.page);b.writeVarInt(r.pages);
   b.writeBoolean(r.target!=null);if(r.target!=null){b.writeUtf(r.target.dim,255);b.writeUtf(r.target.structure,255);b.writeBlockPos(r.target.pos);}
  },b->new Reply(b.readVarInt(),b.readUUID(),b.readVarLong(),b.readEnum(Status.class),b.readUtf(255),read(b,DIM_PAGE),b.readVarInt(),b.readVarInt(),read(b,ROWS),b.readVarInt(),b.readVarInt(),b.readBoolean()?new Target(b.readUtf(255),b.readUtf(255),b.readBlockPos()):null));
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public static BiConsumer<Player,Reply> client=(p,r)->{};
 public static void register(RegisterPayloadHandlersEvent e){var r=e.registrar("1");r.playToServer(Request.TYPE,Request.CODEC,(req,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer p&&!p.hasDisconnected()&&p.server.getPlayerList().getPlayer(p.getUUID())==p){var page=StructureLocatorService.handle(p,req);if(page!=null)send(p,page);}}));r.playToClient(Reply.TYPE,Reply.CODEC,(reply,c)->c.enqueueWork(()->client.accept(c.player(),reply)));}
 static void send(ServerPlayer p,Reply r){if(p.connection!=null&&!p.hasDisconnected()&&p.server.getPlayerList().getPlayer(p.getUUID())==p)PacketDistributor.sendToPlayer(p,r);}
 public static void send(Request r){PacketDistributor.sendToServer(r);}
}
