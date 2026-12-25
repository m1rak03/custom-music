"""Exercise the production routeSpeaker method with prevalidated, in-memory topology.
The complementary native GameTest builds actual computers/cables/projector/speaker.
"""
from pathlib import Path
import tempfile, subprocess, unittest
from test_projector_field_regressions import method, SRC

class ProjectorRoute(unittest.TestCase):
 def test_play_pause_ambiguous_and_explicit(self):
  src=(SRC/'network/MediaNetworks.java').read_text()
  code=method(src,'private static void routeSpeaker')+'\n'+method(src,'private static MediaRouteBinding reconcilePreference')+'\n'+method(src,'private static <T extends MultimediaEndpoint>T choose')
  with tempfile.TemporaryDirectory() as td:
   p=Path(td)/'RouteProbe.java'
   p.write_text('''import java.util.*;import java.util.function.*;
public class RouteProbe {
 static class ServerLevel{}
 interface MultimediaEndpoint{UUID deviceId();int devicePosition();}
 static class ComputerEntity implements MultimediaEndpoint{UUID id=UUID.randomUUID();public UUID deviceId(){return id;}public int devicePosition(){return 1;}boolean isPowered(){return true;}}
 static class DisplayEntity implements MultimediaEndpoint{UUID id=UUID.randomUUID();public UUID deviceId(){return id;}public int devicePosition(){return 2;}}
 static class ProjectorEntity extends DisplayEntity{boolean playing=true;ComputerEntity parent;boolean playingFor(ComputerEntity c){return playing&&parent==c;}}
 static class WebDisplayEntity extends DisplayEntity{}
 static class BlockPos{}
 static class State{void schedule(Object pos,int at){}}
 static class CableGraph{static class Component<T>{boolean overflow(){return false;}}}
 record MediaRouteBinding(UUID id,UUID author,boolean explicit){boolean valid(){return true;}static boolean permits(MultimediaEndpoint e,UUID a){return true;}
 static MediaRouteBinding of(ServerLevel l,MultimediaEndpoint e,UUID a,boolean forced){return new MediaRouteBinding(e.deviceId(),a,forced);}
 boolean matches(ServerLevel l,MultimediaEndpoint e,UUID a){return id.equals(e.deviceId());}}
 static class SpeakerEntity{MediaRouteBinding rememberedRoute,backupRoute;UUID preferredMedia,mediaComputerId;boolean mediaPreferred,usingPriority,usingBackup;
 List<MediaRouteBinding> priorities=List.of();List<Object> fallback=new ArrayList<>();Object getBlockPos(){return this;}void sync(){}void setChanged(){}}
 static List<MultimediaEndpoint> allowed=List.of();static MultimediaEndpoint active;static List<MultimediaEndpoint> endpoints(ServerLevel l,CableGraph.Component<BlockPos> c){return allowed;}
 static MultimediaEndpoint ranked(ServerLevel l,List<MultimediaEndpoint>a,List<MediaRouteBinding>b,Predicate<MultimediaEndpoint>f){return null;}
 static boolean usablePair(MediaRouteBinding a,MediaRouteBinding b){return false;}static MultimediaEndpoint backup(ServerLevel l,List<MultimediaEndpoint>a,MediaRouteBinding b,UUID actor){return null;}
 static MultimediaEndpoint fallback(ServerLevel l,State s,Object p,Object fallback,UUID id,MediaRouteBinding a,MediaRouteBinding b,MultimediaEndpoint main,MultimediaEndpoint alt){return main;}
 static void applySpeakerRoute(SpeakerEntity s,MultimediaEndpoint e,String message,boolean b){active=e;}
 '''+code+'''
 static void check(String name,SpeakerEntity s,MultimediaEndpoint want){routeSpeaker(new ServerLevel(),new State(),s,new CableGraph.Component<>());if(active!=want)throw new AssertionError(name);}
 public static void main(String[]a){
 var c=new ComputerEntity();var p=new ProjectorEntity();p.parent=c;var s=new SpeakerEntity();allowed=List.of(c);check("wired idle computer",s,c);var remembered=s.rememberedRoute;
 allowed=List.of(c,p);check("speaker still bound to idle PC while its projector is playing",s,p);
 if(!s.rememberedRoute.equals(remembered))throw new AssertionError("automatic cinema stole saved PC identity");
 p.playing=false;check("pause did not restore PC",s,c);p.playing=true;
 var p2=new ProjectorEntity();p2.parent=c;allowed=List.of(c,p,p2);check("ambiguous projectors picked arbitrarily",s,c);
 allowed=List.of(c,p);p.parent=new ComputerEntity();check("followed another PC's session",s,c);p.parent=c;
 s.backupRoute=new MediaRouteBinding(UUID.randomUUID(),null,true);check("overrode configured backup",s,c);s.backupRoute=null;
 s.preferredMedia=c.id;s.mediaPreferred=true;check("overrode explicit choice",s,c);
 }
}''')
   result=subprocess.run(['java',str(p)],cwd=td,capture_output=True,text=True)
   self.assertEqual(result.returncode,0,result.stderr)
if __name__=='__main__':unittest.main(verbosity=2)
