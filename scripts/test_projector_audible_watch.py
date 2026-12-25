"""Execute actual SharedVideoClient observer/tick with deterministic loaded-object fixtures.
No CEF, Minecraft client, websites or playable media requests."""
from pathlib import Path
import subprocess,tempfile,unittest
SRC=Path(__file__).resolve().parents[1]/'src/main/java/ru/custommusic/client/SharedVideoClient.java'
def method(s,sig):
 i=s.index(sig);a=s.index('{',i);d=1
 for j in range(a+1,len(s)):
  d+=(s[j]=='{')-(s[j]=='}')
  if not d:return s[i:j+1]
STUBS=r'''
import java.util.*;
class Proof {
 record BlockPos(int n){BlockPos immutable(){return this;}long asLong(){return n;}BlockPos getCenter(){return this;}double distToCenterSqr(BlockPos p){return (n-p.n)*(double)(n-p.n);}}
 static class Level{final Map<BlockPos,Object> blocks=new HashMap<>();boolean hasChunkAt(BlockPos p){return blocks.containsKey(p);}Object getBlockEntity(BlockPos p){return blocks.get(p);}}
 static class Player{int tickCount=10;boolean alive=true;BlockPos at=new BlockPos(0);boolean isAlive(){return alive;}BlockPos position(){return at;}double distanceToSqr(BlockPos p){return at.distToCenterSqr(p);}}
 static class Minecraft{static final Minecraft instance=new Minecraft();Level level=new Level();Player player=new Player();static Minecraft getInstance(){return instance;}}
 static class ClientTickEvent{static class Post{}}
 static boolean ready(Minecraft mc){return mc.level!=null&&mc.player!=null;}
 static class DisplayEntity{UUID id=UUID.randomUUID();BlockPos pos;Level level;boolean enabled=true,view=true,removed,shared=true,mirror;String route="connected";UUID computerId=UUID.randomUUID();BlockPos computer=new BlockPos(1000);Object getBlockState(){return null;}DisplayEntity(Level level,BlockPos p){this.level=level;pos=p;}Level getLevel(){return level;}BlockPos getBlockPos(){return pos;}boolean isRemoved(){return removed;}boolean canView(Player p){return view;}boolean hasSharedVideo(){return shared;}boolean isCinemaMirror(){return mirror;}}
 static class ProjectorEntity extends DisplayEntity{ProjectorEntity(Level level,BlockPos p){super(level,p);}}
 enum DisplayType{CHANNELS,SMALL;static DisplayType of(Object o){return SMALL;}}
 static class Equipment{boolean emitting=true;boolean emits(){return emitting;}}
 static class Legacy{boolean playing=true;}
 static class SpeakerEntity{Level level;BlockPos pos,mediaComputer;UUID mediaComputerId;String mediaState="connected";boolean enabled=true,removed,preferred;int volumePercent=100,soundRange=16;Equipment equipment=new Equipment();Legacy legacy;SpeakerEntity(Level l,BlockPos p,DisplayEntity q){level=l;pos=p;mediaComputer=q.pos;mediaComputerId=q.id;}Level getLevel(){return level;}BlockPos getBlockPos(){return pos;}boolean isRemoved(){return removed;}Equipment equipment(){return equipment;}Legacy sourceEntity(){return legacy;}boolean prefersMediaRoute(){return preferred;}}
 static class MediaClientIndex{static final List<SpeakerEntity> indexed=new ArrayList<>();static List<SpeakerEntity> speakers(){return indexed;}}
 static class SpeakerMediaClaims{record Route(UUID device,long position){}static boolean mediaWins(boolean preferred,boolean legacy,boolean pcm){return pcm&&(preferred||!legacy);}}
 static class DesktopAudio{static SpeakerMediaClaims.Route route(SpeakerEntity s){return s.removed||s.level!=Minecraft.instance.level||!s.enabled||s.volumePercent<=0||s.mediaComputerId==null||s.mediaComputer==null||!"connected".equals(s.mediaState)?null:new SpeakerMediaClaims.Route(s.mediaComputerId,s.mediaComputer.asLong());}}
 static class MediaLimitsConfig{static final int VIDEO=4;static int value(int v){return v;}}
 static class SharedPlayback{static final int PLAYING=1,PAUSED=2;static long time=1000;static long now(){return time;}}
 static class SharedVideoNetwork{static final int WATCH=0;record State(UUID session,long revision,boolean loop,String source,int mode){}record Request(BlockPos pos,UUID id,UUID session,long rev,int action,String url,long seek,long nonce){}static final List<Request> sent=new ArrayList<>();static void send(Request r){sent.add(r);}}
 static class Watch{final BlockPos pos;final long created;long seen,request,unavailable;SharedVideoNetwork.State state;Watch(BlockPos pos,long now){this.pos=pos;this.created=now;}}
 static final Map<UUID,Watch> WATCHES=new HashMap<>();
 static void leave(UUID id,Watch w){WATCHES.remove(id,w);}static void closeShared(UUID id){}
 static class DesktopRelayClient{static int textureFor(DisplayEntity d){return 0;}}
 static class VideoSessions{static int opens;static class Session{boolean shared=true;BlockPos pos;Object resumeSample;}static Session session(UUID id){return null;}static int count(){return 0;}static void openShared(DisplayEntity d,int w,int h){opens++;}}
 static boolean usable(Watch w,long now){return false;} // no server grant; the client cannot open playback
 static long position(UUID id){return 0;}
 static class ru{static class custommusic{static class media{static class MediaCatalog{static UUID asset(String s){return null;}}}}}
 static class MediaResumeTracker{static class Candidate{}static Candidate eligible(Object... o){return null;}static Candidate nearer(Candidate a,Candidate b){return null;}Object observe(Object scope,Candidate nearest,long now){return null;}}
 static final MediaResumeTracker RESUME=new MediaResumeTracker();
 static class MediaCollectionProfile{static Object current(){return null;}static void observationEnded(Object o){}}
'''
MAIN=r'''
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 static ProjectorEntity projector(int at){var mc=Minecraft.instance;var p=new ProjectorEntity(mc.level,new BlockPos(at));mc.level.blocks.put(p.pos,p);return p;}
 static SpeakerEntity speaker(int at,DisplayEntity p){var mc=Minecraft.instance;var s=new SpeakerEntity(mc.level,new BlockPos(at),p);mc.level.blocks.put(s.pos,s);MediaClientIndex.indexed.add(s);return s;}
 static void reset(){Minecraft.instance.level=new Level();Minecraft.instance.player=new Player();WATCHES.clear();MediaClientIndex.indexed.clear();SharedVideoNetwork.sent.clear();SharedPlayback.time=1000;VideoSessions.opens=0;}
 static void tickOnce(){tick(new ClientTickEvent.Post());}
 static void denied(java.util.function.BiConsumer<ProjectorEntity,SpeakerEntity> edit,String why){reset();var p=projector(3);var s=speaker(1,p);edit.accept(p,s);tickOnce();check(WATCHES.isEmpty()&&SharedVideoNetwork.sent.isEmpty(),why);}
 public static void main(String[] args){
  reset();var p=projector(3);var s=speaker(1,p);speaker(2,p);tickOnce();
  check(WATCHES.size()==1&&WATCHES.containsKey(p.id),"audible projector acquires a WATCH without any rendered screen/GUI");
  check(SharedVideoNetwork.sent.size()==1&&SharedVideoNetwork.sent.getFirst().action()==SharedVideoNetwork.WATCH,"only existing WATCH, once for both speakers");
  check(VideoSessions.opens==0,"no playback before server grant");
  var watch=WATCHES.get(p.id);SharedPlayback.time=1500;tickOnce();check(watch.seen==1500&&SharedVideoNetwork.sent.size()==1,"same exact route renews observation without duplicate WATCH");
  Minecraft.instance.player.at=new BlockPos(50);SharedPlayback.time=11501;tickOnce();check(WATCHES.isEmpty(),"unheard speaker stops observation; normal TTL expires");
  denied((a,b)->b.mediaComputerId=UUID.randomUUID(),"mismatched UUID");
  denied((a,b)->b.mediaComputer=new BlockPos(99),"unloaded source position");
  denied((a,b)->b.mediaState="pending","unconnected route");
  denied((a,b)->Minecraft.instance.level.blocks.put(b.pos,new Object()),"stale indexed speaker");
  denied((a,b)->b.enabled=false,"disabled speaker");
  denied((a,b)->b.volumePercent=0,"muted speaker");
  denied((a,b)->b.equipment.emitting=false,"non-emitting device");
  denied((a,b)->b.soundRange=1,"speaker outside hearing");
  denied((a,b)->b.legacy=new Legacy(),"existing preferred legacy source");
  denied((a,b)->a.enabled=false,"disabled projector");
  denied((a,b)->a.shared=false,"no shared session");
  denied((a,b)->a.mirror=true,"mirror is not an audio source");
  denied((a,b)->a.view=false,"cannot view projector");
  denied((a,b)->a.route="pending","disconnected computer");
  denied((a,b)->{Minecraft.instance.level.blocks.remove(a.pos);a.pos=new BlockPos(140);Minecraft.instance.level.blocks.put(a.pos,a);b.mediaComputer=a.pos;},"outside existing 128-block watch range");
  denied((a,b)->Minecraft.instance.player.alive=false,"dead player");
  reset();p=projector(3);var duplicate=projector(4);duplicate.id=p.id;speaker(1,p);speaker(2,duplicate);tickOnce();check(WATCHES.isEmpty(),"ambiguous duplicate projector ID");
  reset();p=projector(3);s=speaker(1,p);s.preferred=true;s.legacy=new Legacy();tickOnce();check(WATCHES.containsKey(p.id),"explicit media preference allows watch");
 }
}
'''
class AudibleWatch(unittest.TestCase):
 def test_exact_live_wired_speaker_can_observe_projector_without_render(self):
  text=SRC.read_text();parts=[method(text,'private static boolean observeCurrent('),method(text,'public static boolean sourceAvailable('),method(text,'public static void tick(ClientTickEvent.Post')]
  if 'private static void observeAudibleProjectors(' in text:parts.append(method(text,'private static void observeAudibleProjectors('))
  with tempfile.TemporaryDirectory() as td:
   p=Path(td)/'Proof.java';p.write_text(STUBS+'\n'.join(parts)+MAIN)
   r=subprocess.run(['java',str(p)],cwd=td,capture_output=True,text=True)
   self.assertEqual(r.returncode,0,r.stderr)
if __name__=='__main__':unittest.main(verbosity=2)
