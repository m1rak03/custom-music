"""Actual Java gate regression, synthetic offsets and target IDs; no music or network."""
from pathlib import Path
import subprocess,tempfile,unittest
ROOT=Path(__file__).resolve().parents[1];SRC=ROOT/'src/main/java/ru/custommusic'
class RecordingGuard(unittest.TestCase):
 def test_storage_uses_existing_limit_and_reservation_through_verification(self):
  s=(SRC/'Storage.java').read_text()
  for marker in ('PublishedMediaStore.MAX_MP3_FILE','LegacyRecordingGate<MusicEntity>','gate.reserve(','gate.accept(','gate.beginVerification(','gate.live(','gate.release('):
   self.assertIn(marker,s)
 def test_competing_players_and_limits(self):
  with tempfile.TemporaryDirectory() as d:
   p=Path(d)/'Probe.java'
   p.write_text("""package ru.custommusic;
import java.util.UUID;
public class Probe {
 static void expect(boolean b,String why){if(!b)throw new AssertionError(why);}
 public static void main(String[] args){
  var gate=new LegacyRecordingGate<Object>(64L*1024*1024,30000,900000);
  var a=UUID.randomUUID();var b=UUID.randomUUID();var target=new Object();var other=new Object();
  var x=gate.reserve(a,target,0);expect(x!=null,"first player reserves");
  expect(gate.reserve(b,target,0)==null,"two players cannot write one slot");
  var y=gate.reserve(b,other,0);expect(y!=null,"independent target remains available");
  expect(gate.accept(x,0,24*1024,1),"first chunk");
  expect(!gate.accept(x,0,1,2),"replayed offset denied");
  long bound=64L*1024*1024;long n=x.bytes();
  while(n<bound){int len=(int)Math.min(24*1024,bound-n);expect(gate.accept(x,n,len,3),"boundary accepted");n+=len;}
  expect(!gate.accept(x,bound,1,4),"cumulative cap not exceeded");
  expect(gate.beginVerification(x,bound,5),"valid commit");
  expect(!gate.accept(x,bound,0,6),"verification is not data phase");
  gate.release(y);expect(gate.reserve(b,target,6)==null,"verification retains target lease");
  gate.release(x);var z=gate.reserve(a,target,7);expect(z!=null,"cleanup unlocks");
  expect(!gate.live(x,8),"stale completion rejected");gate.release(x);expect(gate.live(z,8),"stale completion cannot release replacement");
  expect(!gate.live(z,30008),"idle expired");gate.release(z);
  var t=gate.reserve(b,target,0);for(int i=1;i<=30;i++)expect(gate.accept(t,i-1,1,i*29000L),"progress renews idle timer");
  expect(gate.accept(t,30,1,899000),"recent progress");
  expect(!gate.live(t,900001),"total duration still expires despite recent progress");
  gate.release(t);expect(gate.reserve(a,target,900002)!=null,"timeout cleanup releases target");
 }
}""")
   p1=subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-d',d,str(p),str(SRC/'LegacyRecordingGate.java')],capture_output=True,text=True);self.assertEqual(p1.returncode,0,p1.stderr)
   p2=subprocess.run(['java','-cp',d,'ru.custommusic.Probe'],capture_output=True,text=True);self.assertEqual(p2.returncode,0,p2.stderr)
if __name__=='__main__':unittest.main(verbosity=2)
