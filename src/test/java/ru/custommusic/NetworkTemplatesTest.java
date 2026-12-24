package ru.custommusic;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import ru.custommusic.NetworkTemplates.*;
final class NetworkTemplatesTest {
    private static final Anchor A=new Anchor("minecraft:overworld",1,UUID.randomUUID());
    private static final NamedOutputGroups.Member S=new NamedOutputGroups.Member(A.dimension(),2,UUID.randomUUID(),NamedOutputGroups.Kind.SPEAKER);
    private static final Values V=new Values(NamedOutputGroups.Kind.SPEAKER,List.of(75,-2,0,4,120,1));
    @Test void boundedValues(){
        assertThrows(IllegalArgumentException.class,()->new Values(S.kind(),List.of(101,0,0,0,120,0)));
        assertThrows(IllegalArgumentException.class,()->new Values(S.kind(),List.of(1,0,0,13,120,0)));
        assertThrows(IllegalArgumentException.class,()->new Values(S.kind(),List.of(1,0,0,0,201,0)));
        assertThrows(IllegalArgumentException.class,()->new Values(S.kind(),List.of(1,0,0,0,120,3)));
        assertThrows(IllegalArgumentException.class,()->new Values(NamedOutputGroups.Kind.DISPLAY,List.of(100,5)));
        assertThrows(IllegalArgumentException.class,()->new Values(NamedOutputGroups.Kind.DISPLAY,List.of(100,2,3)));
    }
    @Test void boundedPacketRoundTripAndRejectHiddenComparison(){
        var pos=new net.minecraft.core.BlockPos(-5,64,7);UUID device=UUID.randomUUID();
        var output=new NetworkTemplateNetwork.Output(1,-1,0,2,V);
        var intent=new NetworkTemplateNetwork.Intent(pos,device,3,Long.MIN_VALUE,4,2,NetworkTemplateNetwork.Action.CAPTURE,null,"Studio",List.of(1));
        var preview=new NetworkTemplateNetwork.Preview(NetworkTemplateNetwork.Action.RESTORE,"Studio",2,List.of(new NetworkTemplateNetwork.Row(output,V)));
        var snapshot=new NetworkTemplateNetwork.Snapshot(pos,device,3,7,4,2,NetworkTemplateNetwork.Result.PREVIEW,false,11,0,List.of(output),
            List.of(new NetworkTemplateNetwork.Summary(UUID.randomUUID(),"Studio",2,1,true)),preview);
        var buf=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),net.minecraft.core.RegistryAccess.EMPTY);
        try{
            NetworkTemplateNetwork.Intent.CODEC.encode(buf,intent);assertEquals(intent,NetworkTemplateNetwork.Intent.CODEC.decode(buf));assertEquals(0,buf.readableBytes());
            NetworkTemplateNetwork.Snapshot.CODEC.encode(buf,snapshot);assertEquals(snapshot,NetworkTemplateNetwork.Snapshot.CODEC.decode(buf));assertEquals(0,buf.readableBytes());
            assertFalse(preview.confirmable());assertEquals(1,preview.missing());
            assertThrows(IllegalArgumentException.class,()->new NetworkTemplateNetwork.Snapshot(pos,device,3,7,4,2,NetworkTemplateNetwork.Result.PREVIEW,false,11,0,List.of(),List.of(),preview));
            assertThrows(IllegalArgumentException.class,()->new NetworkTemplateNetwork.Intent(pos,device,3,7,4,2,NetworkTemplateNetwork.Action.CAPTURE,null,"Studio",List.of(1,1)));
        }finally{buf.release();}
    }
    @Test void namedScopeAndStrictPersistence(){
        var t=new Template(UUID.randomUUID(),A,"Studio",List.of(new Entry(S,V)));
        var ledger=Ledger.empty().create(t).withPrevious(t);
        var nbt=NetworkTemplateStore.encode(ledger);
        assertEquals(ledger,NetworkTemplateStore.decode(nbt));
        nbt.putString("Url","secret");assertNull(NetworkTemplateStore.decode(nbt));
        assertThrows(IllegalArgumentException.class,()->ledger.create(new Template(UUID.randomUUID(),A,"studio",t.entries())));
        assertThrows(IllegalArgumentException.class,()->new Template(UUID.randomUUID(),A,"",t.entries()));
        assertThrows(IllegalArgumentException.class,()->new Template(UUID.randomUUID(),A,"x",List.of(new Entry(S,V),new Entry(S,V))));
        var other=new Anchor(A.dimension(),A.pos(),UUID.randomUUID());
        assertEquals(List.of(),ledger.templates(other));
        assertEquals(t,ledger.ownedTemplate(t.id()));
        assertNull(ledger.template(other,t.id()));
        assertNull(ledger.previous(other));
        var foreign=new NetworkTemplateNetwork.Summary(t.id(),t.name(),1,0,false);
        assertFalse(foreign.sameAnchor());
        assertThrows(IllegalArgumentException.class,()->new NetworkTemplateNetwork.Summary(t.id(),t.name(),1,1,false));
        assertEquals(t,ledger.previous(A));
        assertTrue(ledger.delete(t.id()).templates(A).isEmpty());
    }
}
