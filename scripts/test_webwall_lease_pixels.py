"""Execute the actual WebWallClient lease and texture bodies using tiny deterministic lifecycle stubs."""
from pathlib import Path
import tempfile, subprocess, unittest
SRC=Path(__file__).resolve().parents[1]/'src/main/java/ru/custommusic/client/WebWallClient.java'
def method(src,sig):
 i=src.index(sig);a=src.index('{',i);d=1
 for j in range(a+1,len(src)):
  d+=(src[j]=='{')-(src[j]=='}')
  if not d:return src[i:j+1]
class LeasePixels(unittest.TestCase):
 def test_old_receiver_pixels_are_invalidated_on_new_token(self):
  s=SRC.read_text()
  methods=[method(s,'public static void lease(WebWallNetwork.Lease'),method(s,'public static int texture(UUID')]
  if 'void clearTexture()' in s: clear=method(s,'void clearTexture()')
  else: clear=''
  with tempfile.TemporaryDirectory() as td:
   p=Path(td)/'Proof.java'
   p.write_text('''
import java.util.*;
class Proof {
 static class Minecraft { static final Minecraft instance=new Minecraft(); Object level=new Object(),player=new Object(); Object getConnection(){return this;} static Minecraft getInstance(){return instance;} }
 static class Scope{boolean accepts(Object... args){return true;}} static final Scope SCOPE=new Scope();
 static final Map<UUID,Wall> WALLS=new HashMap<>();
 static boolean ready(Minecraft mc){return true;}static boolean currentWall(Minecraft mc,Wall w){return w.live;}
 static long now(){return 10000L;}
 static class WebWallNetwork { static final UUID ZERO=new UUID(0,0);record Lease(UUID surface,Object pos,UUID token,boolean hosting,boolean control,String error){} }
 static class Stream {UUID token;boolean hosting;java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean();Stream(UUID id,UUID token,boolean hosting){this.token=token;this.hosting=hosting;}void close(){closed.set(true);}}
 static class Browser {boolean removed;int browserTextureId(){return 99;}void removed(){removed=true;}}
 static class StreamTexture {boolean closed;int id;StreamTexture(int id){this.id=id;}int getId(){return closed?0:id;}void close(){closed=true;}}
 static class PCM{void reset(){}}
 static class DesktopAudio{static void close(UUID id){}}
 static class Wall {boolean live=true;final UUID id;final Object pos=new Object();long requested=1,leaseAt=10000,seen=10000;boolean control;String error;Browser browser;Stream stream;StreamTexture texture;int receivedWidth,receivedHeight;final PCM pcm=new PCM();Wall(UUID id){this.id=id;}void release(){}
 '''+clear+'''
 }
 '''+'\n'.join(methods)+'''
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 public static void main(String[] args){
  var id=UUID.randomUUID();var w=new Wall(id);WALLS.put(id,w);
  var first=UUID.randomUUID();w.stream=new Stream(id,first,false);w.texture=new StreamTexture(42);w.receivedWidth=1280;w.receivedHeight=720;var old=w.texture;
  check(texture(id)==42,"valid original frame");
  lease(new WebWallNetwork.Lease(id,w.pos,first,false,false,""));
  check(texture(id)==42&&!old.closed,"same-token renewal must not flicker");
  var next=UUID.randomUUID();var prev=w.stream;
  lease(new WebWallNetwork.Lease(id,w.pos,next,false,false,""));
  check(old.closed&&texture(id)==0&&prev.closed.get(),"old receiver pixels must disappear immediately at replacement token");
  check(w.receivedWidth==0&&w.receivedHeight==0,"old texture dimensions must not be reported");
  w.texture=new StreamTexture(43);
  check(texture(id)==43,"new frame becomes visible");
  w.leaseAt=2999;check(texture(id)==0,"expired lease may not draw even before tick cleanup");w.leaseAt=10000;
  var last=w.texture;w.live=false;
  check(texture(id)==0,"removed or replaced controller may not display previous frame");
  w.live=true;
  lease(new WebWallNetwork.Lease(id,w.pos,WebWallNetwork.ZERO,false,false,"permission"));
  check(last.closed&&texture(id)==0,"lease denial clears remaining pixels");
 }
}
''')
   result=subprocess.run(['java',str(p)],cwd=td,capture_output=True,text=True)
   self.assertEqual(result.returncode,0,result.stderr)
if __name__=='__main__':unittest.main(verbosity=2)
