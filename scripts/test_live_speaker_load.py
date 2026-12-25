"""Execute the production legacy-source NBT loading tail against small API stubs.
Native LiveSpeakerRouteGameTests checks actual NBT, speaker, source and graph.
"""
from pathlib import Path
import tempfile, subprocess, unittest
SRC=Path(__file__).resolve().parents[1]/'src/main/java/ru/custommusic/SpeakerEntity.java'
def method(src,sig):
 i=src.index(sig);a=src.index('{',i);d=1
 for j in range(a+1,len(src)):
  d+=(src[j]=='{')-(src[j]=='}')
  if not d:return src[i:j+1]
class LiveLoad(unittest.TestCase):
 def test_live_server_nbt_must_clear_and_revalidate_but_client_keeps_its_proxy(self):
  src=SRC.read_text();tail=method(src,'protected void loadAdditional(').split('source=tag.contains("Source")?',1)[1]
  helper=method(src,'private void clearActiveSource(') if 'private void clearActiveSource(' in src else ''
  with tempfile.TemporaryDirectory() as td:
   file=Path(td)/'Proof.java'
   file.write_text('''
import java.util.*;
class Proof {
 static class HolderLookup { static class Provider{} }
 record BlockPos(long id){static BlockPos of(long i){return new BlockPos(i);} int getX(){return (int)id;}int getZ(){return 0;}}
 static class CompoundTag extends HashMap<String,Object>{
  boolean contains(String k){return containsKey(k);}long getLong(String k){return (long)get(k);}
  String getString(String k){return (String)get(k);}CompoundTag getCompound(String k){return (CompoundTag)get(k);}
  boolean getBoolean(String k){return Boolean.TRUE.equals(get(k));}CompoundTag copy(){var c=new CompoundTag();c.putAll(this);return c;}
 }
 static class MusicEntity{BlockPos p;boolean radio;int updates;MusicEntity(BlockPos p,boolean radio){this.p=p;this.radio=radio;}
 BlockPos getBlockPos(){return p;}boolean radio(){return radio;}void loadWithComponents(CompoundTag data,HolderLookup.Provider lookup){updates++;}}
 static class Level{}
 static class LevelChunk{enum EntityCreationType{CHECK} Proof entity;Proof getBlockEntity(BlockPos pos,EntityCreationType check){return entity;}}
 static class ChunkSource{LevelChunk chunk;LevelChunk getChunkNow(int x,int z){return chunk;}}
 static class ServerLevel extends Level{ChunkSource chunks=new ChunkSource();ChunkSource getChunkSource(){return chunks;}}
 static class AudioNetworks{static int changed;static void changed(Level l,BlockPos p){changed++;}}
 Level level;BlockPos worldPosition=new BlockPos(4),source,preferredSource;String networkState;CompoundTag sourceData;boolean sourceRadio;MusicEntity remote;
 boolean retired,clearedMedia; record Eq(boolean retired){} Eq equipment(){return new Eq(retired);} void clearActiveMediaRoute(){check(retired,"ordinary speaker unexpectedly cleared retired media path");clearedMedia=true;}
 boolean isRemoved(){return false;}
 '''+helper+'''
 void load(CompoundTag tag,HolderLookup.Provider lookup){source=tag.contains("Source")?'''+tail+'''
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 public static void main(String[] args){
  var p=new Proof();var l=new ServerLevel();p.level=l;l.chunks.chunk=new LevelChunk();l.chunks.chunk.entity=p;
  var tag=new CompoundTag();tag.put("Source",8L);tag.put("PreferredSource",5L);tag.put("NetworkState","connected");tag.put("SourceData",new CompoundTag());tag.put("SourceRadio",true);
  p.remote=new MusicEntity(new BlockPos(8),true);p.load(tag,new HolderLookup.Provider());
  check(p.source==null&&p.sourceData==null&&"pending".equals(p.networkState)&&p.remote==null&&!p.sourceRadio,"live server accepted stale audible source NBT");
  check(p.preferredSource.equals(new BlockPos(5))&&AudioNetworks.changed==1,"preference not retained or existing entity not scheduled");
  l.chunks.chunk=null;p.load(tag,new HolderLookup.Provider());check(AudioNetworks.changed==1&&p.source==null,"unloaded chunk was forced or not cleared");
  p.level=new Level();var proxy=new MusicEntity(new BlockPos(8),true);p.remote=proxy;p.load(tag,new HolderLookup.Provider());
  check(p.remote==proxy&&proxy.updates==1&&p.source.equals(new BlockPos(8))&&"connected".equals(p.networkState),"client tracking semantics were changed");
  check(AudioNetworks.changed==1,"client attempted server graph update");
  p.retired=true;p.level=l;p.remote=new MusicEntity(new BlockPos(8),true);p.load(tag,new HolderLookup.Provider());
  check(p.remote==null&&p.source==null&&p.clearedMedia&&AudioNetworks.changed==1,"retired DJ accepted saved active route");

 }
}
''')
   result=subprocess.run(['java',str(file)],cwd=td,capture_output=True,text=True)
   self.assertEqual(result.returncode,0,result.stderr)
if __name__=='__main__':unittest.main(verbosity=2)
