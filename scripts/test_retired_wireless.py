"""Offline regression of the retired wireless path. No Minecraft client/media/network.
The native WirelessGameTests complement this with real registry, NBT and cable/chunk tests.
"""
from pathlib import Path
import json,re,subprocess,tempfile,unittest
ROOT=Path(__file__).resolve().parents[1]
SRC=ROOT/'src/main/java/ru/custommusic'
def read(name):return (SRC/name).read_text()
def method(source,signature):
 begin=source.index(signature);i=source.index('{',begin);d=1
 for j in range(i+1,len(source)):
  d+=(source[j]=='{')-(source[j]=='}')
  if not d:return source[begin:j+1]
 raise AssertionError(signature)
class RetiredWireless(unittest.TestCase):
 def test_real_graph_kind_rejects_retired_nodes_but_preserves_wire_sources(self):
  src=read('network/AudioNetworks.java');kind=method(src,'public static CableGraph.Kind kind(')
  neighbor=re.search(r'graph=new CableGraph<>\(p->(\{[^\n]*?\}),AudioNetworkConfig',src)[1]
  with tempfile.TemporaryDirectory() as tmp:
   java=Path(tmp)/'Probe.java'
   java.write_text('''
import ru.custommusic.network.CableGraph;
import java.util.*;
public class Probe{
 record BlockPos(int x,int y,int z){BlockPos relative(Direction d){return new BlockPos(x+d.x,y+d.y,z+d.z);}}
 enum Direction{EAST(1,0,0),WEST(-1,0,0),UP(0,1,0),DOWN(0,-1,0),NORTH(0,0,-1),SOUTH(0,0,1);
 final int x,y,z;Direction(int a,int b,int c){x=a;y=b;z=c;}}
 static class ComputerBlock{} static class SpeakerBlock{} static class DjBlock extends SpeakerBlock{} static class WirelessBlock{}
 static class BlockState{final Object o;BlockState(Object o){this.o=o;}Object getBlock(){return o;}boolean is(Object b){return b==o;}}
 static class Holder{final Object b;Holder(Object b){this.b=b;}Object get(){return b;}}
 static class CustomMusic{static final Holder TRANSMITTER=new Holder(new WirelessBlock()),RECEIVER_BLOCK=new Holder(new WirelessBlock()),
 AUDIO_CABLE=new Holder(new Object()),PLAYER=new Holder(new Object()),RADIO=new Holder(new Object()),
 COMPUTER=new Holder(new ComputerBlock()),COMPUTER_TOWER=new Holder(new ComputerBlock()),DJ_BLOCK=new Holder(new DjBlock());}
 enum AudioEquipment{SPEAKER,CONTROLLER,DJ;static AudioEquipment of(BlockState s){return s.getBlock() instanceof DjBlock?DJ:SPEAKER;}boolean emits(){return this==SPEAKER;}boolean retired(){return this==DJ;}}
 '''+kind+'''
 static void expect(boolean good,String msg){if(!good)throw new AssertionError(msg);}
 public static void main(String[] a){
 var radio=new BlockPos(0,0,0);var tx=new BlockPos(1,0,0);var rx=new BlockPos(8,0,0);var speaker=new BlockPos(9,0,0);
 // Models pre-existing paired coordinates, formerly added as extra edges.
 var wireless=Map.of(tx,Set.of(rx),rx,Set.of(tx));
 var graph=new CableGraph<BlockPos>(p->'''+neighbor+''',256,64);
 graph.update(radio,kind(new BlockState(CustomMusic.RADIO.get())));
 graph.update(tx,kind(new BlockState(CustomMusic.TRANSMITTER.get())));
 graph.update(rx,kind(new BlockState(CustomMusic.RECEIVER_BLOCK.get())));
 graph.update(speaker,kind(new BlockState(new SpeakerBlock())));
 expect(!graph.component(speaker).nodes().contains(radio),"Saved wireless network still bridges to speaker");
 expect(graph.kind(tx)==null&&graph.kind(rx)==null,"Retired blocks still act as adjacent relays");
 for(int x=1;x<9;x++)graph.update(new BlockPos(x,0,0),kind(new BlockState(CustomMusic.AUDIO_CABLE.get())));
 expect(graph.component(speaker).nodes().contains(radio),"Actual copper cable did not connect");
 graph.update(new BlockPos(5,0,0),null);
 expect(!graph.component(speaker).nodes().contains(radio),"Broken wire retained old route");
 graph.update(new BlockPos(5,0,0),kind(new BlockState(CustomMusic.DJ_BLOCK.get())));
 expect(graph.kind(new BlockPos(5,0,0))==null&&!graph.component(speaker).nodes().contains(radio),"Old DJ rejoined disconnected graph");
 expect(kind(new BlockState(CustomMusic.COMPUTER.get()))==CableGraph.Kind.RELAY,"Ordinary PC unexpectedly retired");
 }
}''')
   p=subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-d',tmp,str(java),str(SRC/'network/CableGraph.java')],capture_output=True,text=True);self.assertEqual(p.returncode,0,p.stderr)
   p=subprocess.run(['java','-cp',tmp,'Probe'],capture_output=True,text=True);self.assertEqual(p.returncode,0,p.stderr)
 def test_no_wireless_scan_or_relay_even_with_old_state(self):
  graph=read('network/AudioNetworks.java')
  for symbol in ['refreshWireless','transmitters(','hasWirelessLink','WirelessTransmitterIndex','headphonesSource','wireless.getOrDefault']:
   self.assertNotIn(symbol,graph)
  self.assertNotIn('instanceof WirelessBlock',method(read('AudioCableBlock.java'),'private boolean connects('))
  entity=read('WirelessEntity.java')
  self.assertNotIn('MenuProvider',entity)
  self.assertNotIn('setHeadphonesSource',entity)
  self.assertIn('legacy',entity.lower())
  for key in ['Network','Owner','Bound','HeadphonesId','HeadphonesIds','HeadphonesSource','Name','Range']:
   self.assertIn('"'+key+'"',entity)
  block=read('WirelessBlock.java')
  self.assertNotIn('openMenu(',block);self.assertNotIn('getTicker(',block)
  self.assertNotIn('openPairing(',block)
  for prop in ['"panel_state"','"range_step"','HORIZONTAL_FACING']:self.assertIn(prop,block)
 def test_old_cable_visual_links_are_cleaned_in_both_chunk_load_orders(self):
  cable=read('AudioCableBlock.java')
  self.assertIn('public static void removeRetiredArms(',cable)
  cleanup=method(cable,'public static void removeRetiredArms(')
  self.assertIn('hasChunkAt(',cleanup)
  self.assertIn('TRANSMITTER.get()',cleanup);self.assertIn('RECEIVER_BLOCK.get()',cleanup)
  self.assertIn('setValue(',cleanup);self.assertIn('false',cleanup)
  self.assertIn('removeRetiredArms(',method(read('WirelessBlock.java'),'protected void tick('))
  self.assertIn('removeRetiredArms(',method(read('network/AudioNetworks.java'),'public static void flush('))
  self.assertNotIn('PANEL_STATE)!=0',method(read('WirelessEntity.java'),'public void onLoad('))
 def test_wireless_routes_cannot_gain_download_access_or_mutate_menu(self):
  storage=read('Storage.java');access=method(storage,'private static MusicEntity accessible')
  self.assertNotIn('wirelessHeadphonesAuthorized',storage)
  self.assertIn('distance>(menu?64:1024)',access);self.assertIn('m.entity != e',access)
  self.assertRegex(storage,r'if\(p.kind\(\)==7\)\s*\{?\s*return;')
  desktop=storage.split('if(p.kind()==17)',1)[1].split('if(p.kind()==16)',1)[0]
  self.assertIn('setDesktopLayout',desktop);self.assertIn('menu.stillValid(player)',desktop)
 def test_device_registry_retained_but_no_wireless_menu_or_discovery(self):
  custom=read('CustomMusic.java')
  for key in ['"wireless_transmitter"','"wireless_receiver"','ENTITIES.register("wireless"']:
   self.assertIn(key,custom)
  self.assertNotIn('MENUS.register("wireless"',custom);self.assertNotIn('WirelessDiscoveryNetwork::register',custom)
  for path in ['WirelessDiscoveryNetwork.java','WirelessMenu.java','client/WirelessScreen.java','client/LegacyWirelessScreen.java']:
   self.assertFalse((SRC/path).exists(),path)
  for name in ['wireless_receiver','wireless_transmitter']:
   for path in [f'data/custommusic/recipe/{name}.json',f'assets/custommusic/models/block/{name}.json',f'assets/custommusic/blockstates/{name}.json',f'data/custommusic/loot_table/blocks/{name}.json']:
    self.assertTrue((ROOT/'src/main/resources'/path).is_file(),path)
if __name__=='__main__':unittest.main(verbosity=2)
