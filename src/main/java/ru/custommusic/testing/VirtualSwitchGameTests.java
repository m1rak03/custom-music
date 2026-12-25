package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import ru.custommusic.*;
import ru.custommusic.VirtualSwitchNetwork.*;
import ru.custommusic.network.MediaNetworks;
import ru.custommusic.network.WebDisplayNetworks;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class VirtualSwitchGameTests {
    private static final int MENU=76;
    private static final class Actor extends ServerPlayer {
        Actor(ServerLevel level){super(level.getServer(),level,new GameProfile(UUID.randomUUID(),"SwitchUser"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return false;}
        @Override public void displayClientMessage(net.minecraft.network.chat.Component message,boolean overlay){}
    }
    private record Room(ServerLevel level,BlockPos pos,ComputerEntity first,ComputerEntity second,DisplayEntity display,SpeakerEntity speaker,ProjectorEntity projector,WebDisplayEntity wall,Actor actor){}
    private static Room room(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(3,1,3));
        l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(2),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(3),CustomMusic.COMPUTER.get().defaultBlockState());
        l.setBlockAndUpdate(p.east().north(),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
        l.setBlockAndUpdate(p.east(2).north(),CustomMusic.PROJECTOR.get().defaultBlockState());
        l.setBlockAndUpdate(p.east().south(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(2).south(),CustomMusic.WEB_DISPLAY.get().defaultBlockState());
        var first=(ComputerEntity)l.getBlockEntity(p);var second=(ComputerEntity)l.getBlockEntity(p.east(3));
        var display=(DisplayEntity)l.getBlockEntity(p.east().north());var speaker=(SpeakerEntity)l.getBlockEntity(p.east().south());
        var projector=(ProjectorEntity)l.getBlockEntity(p.east(2).north());var wall=(WebDisplayEntity)l.getBlockEntity(p.east(2).south());
        first.powered=true;second.powered=true;display.preferredComputer=first.id;projector.preferredComputer=first.id;speaker.preferredMedia=first.id;speaker.mediaPreferred=true;
        WebDisplayNetworks.flush(l);MediaNetworks.flush(l);
        var a=new Actor(l);a.setPos(p.getCenter());a.containerMenu=new ComputerMenu(MENU,a.getInventory(),p);
        return new Room(l,p,first,second,display,speaker,projector,wall,a);
    }
    private static Reply query(Room r){return VirtualSwitchNetwork.execute(r.actor,new Request(r.pos,r.first.id,MENU,1,Operation.QUERY,0,0));}
    private static Request request(Room r,Reply reply,Operation op,int handle){return new Request(r.pos,r.first.id,MENU,reply.nonce()+1,op,reply.token(),handle);}
    private static Reply execute(Room r,Reply reply,Operation op,int handle){return VirtualSwitchNetwork.execute(r.actor,request(r,reply,op,handle));}
    private static int handle(Room r,Reply reply,BlockPos p){
        var at=p.subtract(r.pos);return reply.nodes().stream().filter(n->n.x()==at.getX()&&n.y()==at.getY()&&n.z()==at.getZ()).findFirst().orElseThrow().handle();
    }
    private static Reply preview(Room r,BlockPos receiver,BlockPos source){
        var q=query(r);var pick=execute(r,q,Operation.RECEIVER,handle(r,q,receiver));
        return execute(r,pick,Operation.PREVIEW,handle(r,pick,source));
    }
    private static boolean refused(Reply r){return r==null||r.stage()==Stage.REJECTED;}
    @GameTest(template="test_empty",batch="virtual_switch_panel")
    public static void explicitPreviewAndConfirmPreserveSourceAndOtherOutputs(GameTestHelper h){
        var r=room(h);r.display.brightness=45;r.speaker.volumePercent=37;
        var p=r.display.getBlockPos();var source=r.second.getBlockPos();
        var original=r.display.saveWithoutMetadata(r.level.registryAccess());
        var originalPc=r.second.saveWithoutMetadata(r.level.registryAccess());
        var originalSpeaker=r.speaker.saveWithoutMetadata(r.level.registryAccess());
        long walks=MediaNetworks.traversals(r.level);
        var q=query(r);
        h.assertTrue(q.stage()==Stage.RECEIVER&&q.nodes().size()==3,"Only three receivers; no computer or web wall is a receiver");
        var choices=execute(r,q,Operation.RECEIVER,handle(r,q,p));
        h.assertTrue(choices.stage()==Stage.SOURCE&&choices.nodes().size()==3,"A display is offered only the two computers");
        var pv=execute(r,choices,Operation.PREVIEW,handle(r,choices,source));
        h.assertTrue(pv.stage()==Stage.PREVIEW&&pv.previous()!=0&&pv.selected()!=0&&pv.previous()!=pv.selected(),"Preview identifies exact existing and proposed source");
        h.assertTrue(original.equals(r.display.saveWithoutMetadata(r.level.registryAccess()))&&originalPc.equals(r.second.saveWithoutMetadata(r.level.registryAccess()))
            && originalSpeaker.equals(r.speaker.saveWithoutMetadata(r.level.registryAccess()))&&walks==MediaNetworks.traversals(r.level),"Query/selection/preview are strictly read-only");
        try(varClose b=new varClose(r.level)){
            Reply.CODEC.encode(b.buf,pv);h.assertTrue(Reply.CODEC.decode(b.buf).equals(pv)&&b.buf.readableBytes()==0,"Preview codec roundtrip");
        }
        var confirm=request(r,pv,Operation.CONFIRM,0);
        h.assertTrue(VirtualSwitchNetwork.execute(r.actor,confirm).stage()==Stage.APPLIED,"Explicit confirm succeeds");
        h.assertTrue(r.second.id.equals(r.display.preferredComputer)&&r.second.id.equals(r.display.computerId)&&r.display.brightness==45
            &&r.first.id.equals(r.projector.computerId)&&r.first.id.equals(r.speaker.mediaComputerId)
            &&originalPc.equals(r.second.saveWithoutMetadata(r.level.registryAccess())),"Only requested route changes and PC unchanged");
        h.assertTrue(refused(VirtualSwitchNetwork.execute(r.actor,confirm)),"Confirmed token cannot be replayed");
        var saved=r.display.saveWithoutMetadata(r.level.registryAccess());
        var restored=new DisplayEntity(p,r.display.getBlockState());restored.loadWithComponents(saved,r.level.registryAccess());
        h.assertTrue(r.second.id.equals(restored.preferredComputer),"New preference persists in ordinary NBT");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="ranked_media_routes")
    public static void rankedAutomaticRoutesAreExactAndPreserveLegacyChoice(GameTestHelper h){
        var r=room(h);var d=r.display;var actor=r.actor;var l=r.level;
        d.preferredComputer=null;d.rememberedRoute=MediaRouteBinding.of(l,r.first,d.owner,false);
        MediaNetworks.changed(l,d.getBlockPos());MediaNetworks.flush(l);
        var q=VirtualSwitchNetwork.execute(actor,new Request(r.pos,r.first.id,MENU,4,Operation.QUERY_PRIORITIES,0,0));
        var list=execute(r,q,Operation.RECEIVER,handle(r,q,d.getBlockPos()));
        var ranks=List.of(handle(r,list,r.second.getBlockPos()),handle(r,list,r.first.getBlockPos()));
        var pv=VirtualSwitchNetwork.execute(actor,new Request(r.pos,r.first.id,MENU,6,Operation.PREVIEW_PRIORITIES,list.token(),0,ranks));
        h.assertTrue(pv.stage()==Stage.PREVIEW&&r.first.id.equals(d.computerId),"Ordering is staged, no write before confirmation");
        h.assertTrue(execute(r,pv,Operation.CONFIRM,0).stage()==Stage.APPLIED&&r.second.id.equals(d.computerId),"Highest ranked available source wins");
        h.assertTrue(d.rememberedRoute.id().equals(r.first.id)&&d.priorities.size()==2&&!d.getUpdateTag(l.registryAccess()).contains("MediaPriorities"),"Old auto choice is retained; identities stay server-only");
        var saved=d.saveWithoutMetadata(l.registryAccess());var loaded=new DisplayEntity(d.getBlockPos(),d.getBlockState());loaded.loadWithComponents(saved,l.registryAccess());
        h.assertTrue(loaded.priorities.equals(d.priorities),"Rank order persists exactly");
        r.second.powered=false;MediaNetworks.eligibilityChanged(l,r.second.getBlockPos());MediaNetworks.flush(l);
        h.assertTrue(r.first.id.equals(d.computerId),"Second exact ranked source wins when first off");
        r.first.powered=false;MediaNetworks.eligibilityChanged(l,r.first.getBlockPos());MediaNetworks.flush(l);
        h.assertTrue(d.computerId==null,"Unavailable ranked sources do not trigger arbitrary fallback");
        r.first.powered=true;r.second.powered=true;MediaNetworks.selectDisplay(d,r.first);
        h.assertTrue(r.first.id.equals(d.computerId),"Explicit choice takes precedence");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="announcement_ducking")
    public static void localAnnouncementLeaseRequiresExactActiveSourceAndSpeaker(GameTestHelper h){
        var r=room(h);var l=r.level;var m=(ComputerMenu)r.actor.containerMenu;
        var binding=MediaRouteBinding.of(l,r.first,r.actor.getUUID(),false);
        var member=new NamedOutputGroups.Member(l.dimension().location().toString(),r.speaker.getBlockPos().asLong(),r.speaker.placedOutputId(),NamedOutputGroups.Kind.SPEAKER);
        h.assertTrue(!AnnouncementDuckingNetwork.startScoped(r.actor,m,r.first,binding,List.of(member)),"Idle PC never started on behalf of an announcement");
        r.first.presenting=true;MediaNetworks.selectSpeaker(r.speaker,r.first,r.actor.getUUID());
        h.assertTrue(AnnouncementDuckingNetwork.startScoped(r.actor,m,r.first,binding,List.of(member))&&AnnouncementDuckingNetwork.activeScoped(r.actor,m),"Existing presentation can claim a lease for the current operator");
        h.assertTrue(!r.speaker.getUpdateTag(l.registryAccess()).hasUUID("PlacedOutputId"),"Client generation is independent of private placed identity");
        r.speaker.mediaComputerId=r.first.id;r.speaker.mediaComputer=r.first.getBlockPos();
        r.speaker.rememberedRoute=MediaRouteBinding.of(l,r.second,r.actor.getUUID(),true);
        h.assertTrue(!AnnouncementDuckingNetwork.activeScoped(r.actor,m),"Stale matching cached position cannot maintain a lease after authoritative route changed");
        h.assertTrue(r.first.presenting&&r.speaker.volumePercent==100,"Lease never mutates stream or server output volume");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="announcement_ducking_stale")
    public static void revokingGroupsOrReplacingSpeakerNeverMutatesOtherListeners(GameTestHelper h){
        var r=room(h);var l=r.level;var m=(ComputerMenu)r.actor.containerMenu;
        var binding=MediaRouteBinding.of(l,r.first,r.actor.getUUID(),false);var groupValid=new boolean[]{true};
        var member=new NamedOutputGroups.Member(l.dimension().location().toString(),r.speaker.getBlockPos().asLong(),r.speaker.placedOutputId(),NamedOutputGroups.Kind.SPEAKER);
        r.first.presenting=true;MediaNetworks.selectSpeaker(r.speaker,r.first,r.actor.getUUID());
        h.assertTrue(AnnouncementDuckingNetwork.acceptsSelection(r.actor,m,r.first,binding,List.of(member)),"Fresh group and source preview are ready");
        var bad=new NamedOutputGroups.Member(member.dimension(),member.pos(),UUID.randomUUID(),member.kind());
        h.assertTrue(!AnnouncementDuckingNetwork.acceptsSelection(r.actor,m,r.first,binding,List.of(bad))&&!AnnouncementDuckingNetwork.acceptsSelection(r.actor,m,r.first,binding,List.of(member,member)),"Stale and duplicate group members are not eligible");
        h.assertTrue(AnnouncementDuckingNetwork.startScoped(r.actor,m,r.first,binding,List.of(member),()->groupValid[0]),"Group starts explicitly");
        var other=new Actor(l);other.setPos(r.pos.getCenter());other.containerMenu=new ComputerMenu(MENU,other.getInventory(),r.pos);
        h.assertTrue(!AnnouncementDuckingNetwork.activeScoped(other,(ComputerMenu)other.containerMenu),"Second listener never inherits the initiator's lease");
        groupValid[0]=false;h.assertTrue(!AnnouncementDuckingNetwork.activeScoped(r.actor,m),"Group revision loss cancels without changing speaker settings");
        h.succeed();
    }
    private static final class varClose implements AutoCloseable {
        final RegistryFriendlyByteBuf buf;
        varClose(ServerLevel l){buf=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),l.registryAccess());}
        public void close(){buf.release();}
    }
    @GameTest(template="test_empty",batch="virtual_switch_panel")
    public static void incompatibleSourcesExcludedAndActualSpeakerAndProjectorRoutesWork(GameTestHelper h){
        var r=room(h);r.display.sharedActive=true; // fixture metadata only; no URL or stream
        var speaker=r.speaker.getBlockPos();var display=r.display.getBlockPos();
        var q=query(r);var pick=execute(r,q,Operation.RECEIVER,handle(r,q,speaker));
        h.assertTrue(pick.stage()==Stage.SOURCE&&handle(r,pick,display)>0,"Configured display is eligible audio-media source");
        h.assertTrue(r.wall.valid&&handle(r,pick,r.wall.getBlockPos())>0,"Canonical wired WebWall is eligible audio-media source");
        var pv=execute(r,pick,Operation.PREVIEW,handle(r,pick,display));
        h.assertTrue(execute(r,pv,Operation.CONFIRM,0).stage()==Stage.APPLIED&&r.display.id.equals(r.speaker.mediaComputerId)&&r.display.id.equals(r.speaker.preferredMedia),"Speaker explicit display route");
        pv=preview(r,speaker,r.wall.getBlockPos());
        h.assertTrue(execute(r,pv,Operation.CONFIRM,0).stage()==Stage.APPLIED&&r.wall.surface.equals(r.speaker.mediaComputerId),"Speaker explicit canonical wall route");
        pv=preview(r,r.projector.getBlockPos(),r.second.getBlockPos());
        h.assertTrue(execute(r,pv,Operation.CONFIRM,0).stage()==Stage.APPLIED&&r.second.id.equals(r.projector.computerId),"Projector has genuine selected PC");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="virtual_switch_panel")
    public static void powerMenuReplacementAndConcurrentRouteChangesRejectWithoutWrites(GameTestHelper h){
        var r=room(h);var p=r.display.getBlockPos();var s=r.second.getBlockPos();
        var pv=preview(r,p,s);
        var other=new Actor(r.level);other.setPos(r.pos.getCenter());other.containerMenu=new ComputerMenu(MENU,other.getInventory(),r.pos);
        h.assertTrue(refused(VirtualSwitchNetwork.execute(other,request(r,pv,Operation.CONFIRM,0)))&&r.first.id.equals(r.display.preferredComputer),"A different player and menu cannot use a stolen token");
        other.containerMenu.clickMenuButton(other,0);other.containerMenu.clickMenuButton(other,0);
        h.assertTrue(refused(execute(r,pv,Operation.CONFIRM,0))&&r.first.id.equals(r.display.preferredComputer),"Power epoch invalidates earlier dialog");
        pv=preview(r,p,s);
        r.display.preferredComputer=null;MediaNetworks.changed(r.level,p);MediaNetworks.flush(r.level);
        h.assertTrue(refused(execute(r,pv,Operation.CONFIRM,0))&&r.display.preferredComputer==null,"Concurrent ordinary route edit wins");
        r.display.preferredComputer=r.first.id;MediaNetworks.changed(r.level,p);MediaNetworks.flush(r.level);
        pv=preview(r,p,s);r.actor.containerMenu=new ComputerMenu(MENU,r.actor.getInventory(),r.pos);
        h.assertTrue(refused(execute(r,pv,Operation.CONFIRM,0))&&r.first.id.equals(r.display.preferredComputer),"Reopened menu with same ID does not restore token");
        pv=preview(r,p,s);r.level.removeBlock(s,false);r.level.setBlockAndUpdate(s,CustomMusic.COMPUTER.get().defaultBlockState());((ComputerEntity)r.level.getBlockEntity(s)).powered=true;MediaNetworks.flush(r.level);
        h.assertTrue(refused(execute(r,pv,Operation.CONFIRM,0))&&r.first.id.equals(r.display.preferredComputer),"Same coordinate replacement source cannot receive earlier intent");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="virtual_switch_panel")
    public static void dirtyCableCutReceiverReplacementRangeAndDuplicateSourceRejected(GameTestHelper h){
        var r=room(h);var p=r.display.getBlockPos();var s=r.second.getBlockPos();
        var pv=preview(r,p,s);r.level.removeBlock(r.pos.east(2),false);long walks=MediaNetworks.traversals(r.level);
        h.assertTrue(refused(execute(r,pv,Operation.CONFIRM,0))&&r.first.id.equals(r.display.preferredComputer)&&walks==MediaNetworks.traversals(r.level),"Cut cable blocks confirmation before ordinary flush");
        r.level.setBlockAndUpdate(r.pos.east(2),CustomMusic.MEDIA_CABLE.get().defaultBlockState());MediaNetworks.flush(r.level);
        pv=preview(r,p,s);r.actor.setPos(r.pos.west(7).getCenter());
        h.assertTrue(refused(execute(r,pv,Operation.CONFIRM,0))&&r.first.id.equals(r.display.preferredComputer),"Direct receiver reach is rechecked");
        r.actor.setPos(r.pos.getCenter());pv=preview(r,p,s);r.level.removeBlock(p,false);r.level.setBlockAndUpdate(p,CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());MediaNetworks.flush(r.level);
        var replacement=(DisplayEntity)r.level.getBlockEntity(p);
        h.assertTrue(refused(execute(r,pv,Operation.CONFIRM,0))&&replacement.preferredComputer==null,"Replacement receiver remains unaffected");
        r.second.id=r.first.id;
        var q=query(r);
        h.assertTrue(q==null||q.stage()==Stage.REJECTED||q.nodes().stream().noneMatch(n->n.x()==1&&n.z()==-1),"Ambiguous duplicate source identity cannot be offered as a computer route");
        h.succeed();
    }
}
