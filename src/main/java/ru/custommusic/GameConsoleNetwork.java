package ru.custommusic;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.PacketDistributor;
public final class GameConsoleNetwork {
 public record Input(int menu,UUID nonce,int seq,int controls) implements CustomPacketPayload{
  public static final Type<Input> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"console_input"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Input> CODEC=StreamCodec.of((b,v)->{b.writeVarInt(v.menu);b.writeUUID(v.nonce);b.writeVarInt(v.seq);b.writeByte(v.controls);},b->new Input(b.readVarInt(),b.readUUID(),b.readVarInt(),b.readUnsignedByte()));
  @Override public Type<Input> type(){return TYPE;}
 }
 public static void register(RegisterPayloadHandlersEvent event){
  event.registrar("1").playToServer(Input.TYPE,Input.CODEC,(r,c)->{
   if(!(c.player() instanceof ServerPlayer p))return;
   var connection=p.connection;var world=p.serverLevel();var menu=p.containerMenu;
   c.enqueueWork(()->{
    if(p.connection==connection&&p.serverLevel()==world&&p.containerMenu==menu&&p.server.getPlayerList().getPlayer(p.getUUID())==p&&menu instanceof GameConsoleMenu m&&m.containerId==r.menu)m.input(p,r.nonce,r.seq,r.controls);
   });
  });
 }
 public static void send(GameConsoleMenu menu,int sequence,int controls){PacketDistributor.sendToServer(new Input(menu.containerId,menu.nonce(),sequence,controls));}
}
