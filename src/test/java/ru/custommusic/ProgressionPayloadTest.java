package ru.custommusic;

import java.util.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;
import ru.custommusic.ProgressionNetwork.*;
import ru.custommusic.TechnologyProgression.GateStatus;
import static org.junit.jupiter.api.Assertions.*;

class ProgressionPayloadTest {
    private static RegistryFriendlyByteBuf buffer(){return new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);}
    private static Stage stage(String id){return new Stage(id,0,false,false,List.of());}
    @Test void signedNonceGuideAndEngineeringRoundTripAndSelfOnlyFields(){
        var b=buffer();try{
            for(int menu:new int[]{-1,4}){
                var request=new Request(menu,Long.MIN_VALUE+17);Request.CODEC.encode(b,request);assertEquals(request,Request.CODEC.decode(b));assertEquals(0,b.readableBytes());
                String workshop="custommusic:workshop";
                var packet=new Snapshot(menu,request.nonce(),Mode.GATED,true,false,List.of(stage(workshop)),List.of(new Gate("custommusic:radio",GateStatus.LOCKED,List.of(workshop))));
                Snapshot.CODEC.encode(b,packet);assertTrue(b.readableBytes()<256);assertEquals(packet,Snapshot.CODEC.decode(b));assertEquals(0,b.readableBytes());
                assertEquals(GateStatus.LOCKED,packet.gate("custommusic:radio").status());assertNull(packet.gate("example:unknown"));
            }
        }finally{b.release();}
    }
    @Test void actualManifestProjectionAtCurrentContentBounds() throws Exception {
        var graph=TechnologyProgression.bundled();var evaluation=graph.evaluate(TechnologyProgression.Ledger.empty());
        var tiers=new HashMap<String,Integer>();for(var m:graph.milestones())tiers.put(m.id(),m.tier());
        var stages=evaluation.stages().stream().map(s->new Stage(s.id(),tiers.get(s.id()),s.completed(),s.evidenceReady(),s.missingPrerequisites())).toList();
        var gates=graph.recipeGates().stream().map(g->{var status=graph.gate(g.resultId(),TechnologyProgression.Mode.GATED,TechnologyProgression.Actor.SURVIVAL,evaluation.next());return new Gate(g.resultId(),status.status(),status.missingMilestones());}).toList();
        assertEquals(30,stages.size());assertEquals(47,gates.size());
        var packet=new Snapshot(-1,17,Mode.GATED,true,false,stages,gates);var b=buffer();try{Snapshot.CODEC.encode(b,packet);assertTrue(b.readableBytes()<16*1024);assertEquals(packet,Snapshot.CODEC.decode(b));assertEquals(0,b.readableBytes());}finally{b.release();}
    }
    @Test void rejectsInvalidCountsEnumsIdsReferencesAndAmbiguousAvailability(){
        assertThrows(IllegalArgumentException.class,()->new Request(-2,1));
        var stage=stage("custommusic:workshop");
        assertThrows(IllegalArgumentException.class,()->stage("custommusic:"+"x".repeat(100)));
        assertThrows(IllegalArgumentException.class,()->new Snapshot(1,1,Mode.GATED,false,false,List.of(stage),List.of()));
        assertThrows(IllegalArgumentException.class,()->new Snapshot(1,1,Mode.UNAVAILABLE,true,false,List.of(),List.of()));
        assertThrows(IllegalArgumentException.class,()->new Snapshot(1,1,Mode.GATED,true,false,List.of(stage,stage),List.of()));
        assertThrows(IllegalArgumentException.class,()->new Snapshot(1,1,Mode.GATED,true,false,List.of(stage),List.of(new Gate("custommusic:radio",GateStatus.LOCKED,List.of("example:hidden")))));
        var b=buffer();try{
            for(int n:new int[]{-1,ProgressionNetwork.MAX_STAGES+1,Integer.MAX_VALUE}){
                b.clear();header(b,Mode.GATED.ordinal());b.writeVarInt(n);assertThrows(IllegalArgumentException.class,()->Snapshot.CODEC.decode(b));
            }
            for(int n:new int[]{-1,ProgressionNetwork.MAX_GATES+1,Integer.MAX_VALUE}){
                b.clear();header(b,Mode.GATED.ordinal());b.writeVarInt(0);b.writeVarInt(n);assertThrows(IllegalArgumentException.class,()->Snapshot.CODEC.decode(b));
            }
            b.clear();header(b,255);assertThrows(IllegalArgumentException.class,()->Snapshot.CODEC.decode(b));
        }finally{b.release();}
    }
    private static void header(RegistryFriendlyByteBuf b,int mode){b.writeVarInt(-1);b.writeLong(17);b.writeByte(mode);b.writeBoolean(true);b.writeBoolean(false);}
}
