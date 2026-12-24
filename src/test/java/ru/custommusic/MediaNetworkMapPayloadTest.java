package ru.custommusic;

import java.util.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;
import ru.custommusic.MediaNetworkMapNetwork.*;
import static org.junit.jupiter.api.Assertions.*;

class MediaNetworkMapPayloadTest {
    private final UUID anchorId=new UUID(0,1);
    private static Node anchor(){return new Node(0,0,0,Kind.COMPUTER,Status.READY);}
    private static Node cable(int x,int y,int z){return new Node(x,y,z,Kind.CABLE,Status.READY);}
    private Snapshot snapshot(List<Node> nodes,List<Edge> edges){return new Snapshot(new BlockPos(-20,60,4),anchorId,7,Long.MIN_VALUE+1,true,nodes,edges);}
    private RegistryFriendlyByteBuf buffer(){return new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);}
    @Test void requestAndSignedNonceAndCoordinatesRoundTrip(){
        var request=new Request(new BlockPos(-103,75,42),anchorId,12,Long.MIN_VALUE+42);
        var b=buffer();try{
            Request.CODEC.encode(b,request);assertEquals(request,Request.CODEC.decode(b));assertEquals(0,b.readableBytes());
            var packet=snapshot(List.of(anchor(),cable(-1,0,0),new Node(-2,0,0,Kind.PROJECTOR,Status.OFF)),List.of(new Edge(0,1),new Edge(1,2)));
            Snapshot.CODEC.encode(b,packet);assertEquals(packet,Snapshot.CODEC.decode(b));assertEquals(0,b.readableBytes());
        }finally{b.release();}
    }
    @Test void maximumNodeBudgetEncodesInLessThanThreeKiB(){
        var nodes=new ArrayList<Node>();var edges=new ArrayList<Edge>();
        for(int x=0;x<8;x++)for(int y=0;y<8;y++)for(int z=0;z<4;z++)nodes.add(nodes.isEmpty()?anchor():cable(x,y,z));
        assertEquals(MediaNetworkMapNetwork.MAX_NODES,nodes.size());
        for(int x=0;x<8;x++)for(int y=0;y<8;y++)for(int z=0;z<4;z++){
            int at=x*32+y*4+z;
            if(x<7)edges.add(new Edge(at,at+32));if(y<7)edges.add(new Edge(at,at+4));if(z<3)edges.add(new Edge(at,at+1));
        }
        var packet=snapshot(nodes,edges);var b=buffer();try{
            Snapshot.CODEC.encode(b,packet);
            assertTrue(b.readableBytes()<3072,"Fixed relative coordinates, enums and edge IDs keep the payload bounded");
            assertEquals(packet,Snapshot.CODEC.decode(b));assertEquals(0,b.readableBytes());
        }finally{b.release();}
    }
    @Test void rejectsDuplicateOrDisconnectedPositionsAndNonWiredEdges(){
        assertThrows(IllegalArgumentException.class,()->new Node(65,0,0,Kind.CABLE,Status.READY));
        assertThrows(IllegalArgumentException.class,()->snapshot(List.of(anchor(),cable(0,0,0)),List.of(new Edge(0,1))));
        assertThrows(IllegalArgumentException.class,()->snapshot(List.of(anchor(),cable(1,0,0)),List.of()));
        assertThrows(IllegalArgumentException.class,()->snapshot(List.of(anchor(),cable(2,0,0)),List.of(new Edge(0,1))));
        assertThrows(IllegalArgumentException.class,()->snapshot(List.of(anchor(),new Node(1,0,0,Kind.DISPLAY,Status.CONNECTED)),List.of(new Edge(0,1))));
        assertThrows(IllegalArgumentException.class,()->snapshot(List.of(anchor(),cable(1,0,0)),List.of(new Edge(0,1),new Edge(0,1))));
        assertThrows(IllegalArgumentException.class,()->snapshot(List.of(anchor(),cable(1,0,0)),List.of(new Edge(1,0))));
        assertThrows(IllegalArgumentException.class,()->snapshot(List.of(anchor()),List.of(new Edge(0,256))));
    }
    private void header(RegistryFriendlyByteBuf b,int nodes){
        b.writeBlockPos(BlockPos.ZERO);b.writeUUID(anchorId);b.writeVarInt(1);b.writeLong(13);b.writeBoolean(false);b.writeVarInt(nodes);
    }
    private static void rawNode(RegistryFriendlyByteBuf b,int x,int kind,int status){
        b.writeByte(x);b.writeByte(0);b.writeByte(0);b.writeByte(kind);b.writeByte(status);
    }
    @Test void decoderRejectsMalformedBoundsAndEnumsBeforeUnboundedAllocation(){
        var b=buffer();try{
            for(int nodes:new int[]{-1,0,257,Integer.MAX_VALUE}){
                b.clear();header(b,nodes);assertThrows(IllegalArgumentException.class,()->Snapshot.CODEC.decode(b));
            }
            for(int kind:new int[]{8,255}){
                b.clear();header(b,1);rawNode(b,0,kind,0);assertThrows(IllegalArgumentException.class,()->Snapshot.CODEC.decode(b));
            }
            b.clear();header(b,1);rawNode(b,0,0,255);assertThrows(IllegalArgumentException.class,()->Snapshot.CODEC.decode(b));
            b.clear();header(b,1);rawNode(b,127,0,0);assertThrows(IllegalArgumentException.class,()->Snapshot.CODEC.decode(b));
            for(int links:new int[]{-1,769,Integer.MAX_VALUE}){
                b.clear();header(b,1);rawNode(b,0,0,0);b.writeVarInt(links);
                assertThrows(IllegalArgumentException.class,()->Snapshot.CODEC.decode(b));
            }
        }finally{b.release();}
    }
}
