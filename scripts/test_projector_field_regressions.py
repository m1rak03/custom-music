"""Offline field regressions for the beam, its black bars and the local PCM feed.
No network, client, media file or audio hardware. The Java check runs the production
audio entry point against the real PCM ring, with fake queue/transport only.
"""
import json, re, subprocess, tempfile, unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
SRC=ROOT/'src/main/java/ru/custommusic'; CLIENT=SRC/'client'

def method(source, signature):
 start=source.index(signature)
 b=source.index('{',start); level=1
 for i in range(b+1,len(source)):
  level+=(source[i]=='{')-(source[i]=='}')
  if not level: return source[start:i+1]
 raise AssertionError('unclosed method: '+signature)

def scalar(expr, source):
 value=expr.strip()
 while re.fullmatch(r'\w+_Z',value):
  value=re.search(r'float\s+'+value+r'\s*=\s*([^;]+);',source)[1]
 return float(value.rstrip('f'))

class ProjectorFieldRegressions(unittest.TestCase):
 def test_opaque_canvas_and_frame_cover_all_registration_hardware(self):
  render=(CLIENT/'ProjectionScreenRenderer.java').read_text()
  elements=json.loads((ROOT/'src/main/resources/assets/custommusic/models/block/projection_screen.json').read_text())['elements']
  hardware=[e for e in elements if e.get('name','').startswith('registration_')]
  self.assertTrue(hardware,'still have a real physical control')
  front=min(e['from'][2] for e in hardware)
  black=method(render,'private static void blackCanvas')
  canvas=[scalar(z,render)*16+8 for z in re.findall(r'addVertex\(m,.*?,([^,()]+)\)\.setColor',black)]
  self.assertEqual(4,len(canvas))
  # Even the black letterbox pixels of a portrait video cover every front cap.
  self.assertLess(max(canvas),front-.05, f'panel tab at {front:g} protrudes through black canvas at {max(canvas):g}')
  frame=[scalar(z,render)*16+8 for z in re.findall(r'quad\(pose,r\.x0\(\).*?,bright,([^,)]+)\);',render)]
  self.assertEqual(2,len(frame))
  self.assertLess(max(frame),min(canvas))
  grid=(CLIENT/'WallMarksRenderer.java').read_text()
  depths=[float(v) for v in re.findall(r'quad\(pose,v,[^;]+?,([\d.]+)f,false,color',grid)]
  self.assertEqual(2,len(depths))
  self.assertLess(max(depths),min(frame),'intentionally enabled calibration must remain visible')
 def test_web_wall_live_browser_covers_info_plate_and_idle_still_shows_it(self):
  render=(CLIENT/'WebDisplayRenderer.java').read_text()
  elements=json.loads((ROOT/'src/main/resources/assets/custommusic/models/block/web_display_panel.json').read_text())['elements']
  front=min(e['from'][2] for e in elements if e.get('name','').startswith('information_'))
  fmt=lambda v: scalar(v,render)*16+8
  active=fmt(re.search(r'z=([-.\d]+f|[A-Z_]+_Z);q.addVertex',render)[1])
  idle=fmt(re.search(r'q.addVertex\(m,\.5f-e.width,-\.5f,([-.\d]+f|[A-Z_]+_Z)\)\.setColor',render)[1])
  self.assertLess(active,front-.05,f'web panel info key at {front} occludes live browser at {active}')
  self.assertLess(front,idle,'info key remains visible when no live content is shown')
  self.assertIn('left=.5f-e.width,bottom=-.5f,right=.5f,top=e.height-.5f',render)
 def test_shield_in_passive_hand_does_not_disable_main_hand_controls(self):
  checks=[('DisplayBlock.java','protected InteractionResult useWithoutItem'),
          ('WallPhysicalControls.java','public static boolean use('),
          ('WallPhysicalControls.java','public static Result interact('),
          ('CinemaPhysicalUse.java','public static Result lens(')]
  for file,signature in checks:
   with self.subTest(file=file,signature=signature):
    body=method((SRC/file).read_text(),signature)
    if file=='WallPhysicalControls.java':
     self.assertIn('canOperate(p,captured)',body)
     guard=method((SRC/file).read_text(),'private static boolean canOperate(')
     self.assertIn('instanceof ProjectionScreenBlock?p.getMainHandItem().isEmpty():ExteriorControlHand.canOperate(p,state)',guard)
     helper=method((SRC/'ExteriorControlHand.java').read_text(),'public static boolean canOperate(')
     self.assertIn('player.getMainHandItem()',helper)
     self.assertIn('held.isEmpty()',helper)
     self.assertIn('!player.isShiftKeyDown() && held.is(device.getBlock().asItem())',helper)
     self.assertNotIn('getOffhandItem()',guard+helper)
    else:
     self.assertIn('getMainHandItem().isEmpty()',body)
    self.assertNotIn('getOffhandItem()',body)
 def test_display_uses_real_uploaded_aspect(self):
  src=(CLIENT/'DisplayRenderer.java').read_text()
  actual=re.search(r'if\(relay>0.*?new VideoSessions.Frame\(0,0,1,1,(.*?)\);',src)[1]
  self.assertIn('DesktopRelayClient.textureAspect(e,relay)',actual,'non-16:9 receiver image stretched')
  self.assertIn('DesktopLocalCapture.textureAspect(localPreview)',src)
 def test_disconnected_relay_does_not_swallow_local_samples(self):
  source=(CLIENT/'DesktopRelayClient.java').read_text()
  entry=method(source,'public static void audio(int rate,byte[] pcm)')
  with tempfile.TemporaryDirectory() as td:
   tmp=Path(td); a=tmp/'AudioStream.java'; a.write_text('package net.minecraft.client.sounds; public interface AudioStream { javax.sound.sampled.AudioFormat getFormat(); java.nio.ByteBuffer read(int n); void close(); }')
   harness=tmp/'Harness.java';harness.write_text('''package ru.custommusic.client;
import java.nio.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
public class Harness {
 static final UUID identity=UUID.randomUUID();static UUID publishing=identity;static VideoPcm publisherPcm=new VideoPcm();
 static Stream publisher;static long clock(){return 1;}
 static class RelayPacket{static int AUDIO=1;RelayPacket(int a,long b,byte[] data){}}
 static class Stream{final UUID id=identity;AtomicBoolean closed=new AtomicBoolean();ArrayBlockingQueue<RelayPacket> audio=new ArrayBlockingQueue<>(16);void schedule(){}}
 '''+entry+'''
 public static void main(String[] args){
  byte[] pcm={0x11,0x11,0x22,0x22}; // one distinct left/right diagnostic sample, not music
  audio(48000,pcm);if(!publisherPcm.active()||publisherPcm.peak()!=0x2222)throw new AssertionError("Disconnected relay swallowed local PCM");
  if(publisherPcm.reader(()->ru.custommusic.AudioChannelRole.RIGHT).read(2).order(ByteOrder.LITTLE_ENDIAN).getShort()!=0x2222)throw new AssertionError("Local sample mismatch");
  publisher=new Stream();audio(48000,pcm);if(publisher.audio.size()!=1)throw new AssertionError("Authorized stream did not get PCM");
  publisher.closed.set(true);audio(48000,pcm);if(publisher.audio.size()!=1)throw new AssertionError("Closed stream received PCM");
  long packets=publisherPcm.packets;audio(48000,new byte[3]);audio(0,pcm);if(packets!=publisherPcm.packets)throw new AssertionError("Invalid PCM accepted");
  publishing=null;publisher=null;audio(48000,pcm);if(packets!=publisherPcm.packets)throw new AssertionError("Closed presentation got PCM");
 }
}
''')
   subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-d',td,str(a),str(harness),str(CLIENT/'VideoPcm.java'),str(SRC/'AudioChannelLayout.java'),str(SRC/'AudioChannelRole.java')],check=True)
   p=subprocess.run(['java','-cp',td,'ru.custommusic.client.Harness'],capture_output=True,text=True)
   self.assertEqual(p.returncode,0,p.stderr)
if __name__=='__main__':unittest.main(verbosity=2)
