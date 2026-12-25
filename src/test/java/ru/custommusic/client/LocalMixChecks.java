package ru.custommusic.client;

import java.nio.file.*;
import java.util.*;

/** Silent numeric and serialization fixture; no Minecraft, decoder, network or audio samples. */
public final class LocalMixChecks {
 static int n;
 static void ok(boolean v){if(!v)throw new AssertionError("case "+(n+1));n++;}
 static void near(double a,double b){ok(Math.abs(a-b)<0.00001);}
 public static void main(String[] args)throws Exception{exercise(Files.createTempDirectory("localmix-check"));System.out.println(n+" checks passed");}
 static void exercise(Path dir)throws Exception{
  var m=new LocalMixState();String dim="minecraft:overworld",nether="minecraft:the_nether";
  near(m.room(dim,.5,.5,.5,false),1);ok(!m.add(dim,0,0,0,3));ok(!m.add(dim,0,0,0,65));
  ok(m.add(dim,0,0,0,4));ok(!m.add(dim,0,0,0,4));near(m.room(dim,4.5,.5,.5,false),0);
  near(m.room(dim,4.51,.5,.5,false),1);near(m.room(dim,.5,.5,.5,true),1);near(m.room(nether,.5,.5,.5,false),1);
  near(m.room(dim,.5,.5,.5,true),1);m.enabled=false;near(m.room(dim,.5,.5,.5,false),1);m.enabled=true;
  near(m.room(dim,Double.NaN,0,0,false),1);ok(!m.add("../bad",0,0,0,4));ok(!m.add(dim,Integer.MAX_VALUE,0,0,4));ok(!m.add(dim,0,Integer.MIN_VALUE,0,4));
  var many=new LocalMixState();for(int i=0;i<32;i++)ok(many.add("world:w"+i,1,2,3,4));
  ok(!many.add("world:overflow",1,2,3,4));ok(many.add("world:w0",2,3,4,4));
  for(int i=1;i<8;i++)ok(m.add(dim,i*10,8,2,4));ok(!m.add(dim,800,0,0,4));ok(m.remove(dim,7));ok(m.zones(dim).size()==7);
  var a=new LocalMixState.Key(UUID.randomUUID(),2,"t1");var b=new LocalMixState.Key(UUID.randomUUID(),2,"t2");
  var c=new LocalMixState.Key(a.source(),3,"t1");var live=Set.of(a,b);
  ok(!m.assign(0,a,Set.of()));ok(m.assign(0,a,live));ok(!m.assign(1,a,live));ok(m.assign(1,b,live));
  m.cross(0);near(m.gain(a),1);near(m.gain(b),0);near(m.gain(c),1);
  m.cross(50);near(m.gain(a)*m.gain(a)+m.gain(b)*m.gain(b),1);near(m.gain(a),m.gain(b));
  m.level(0,40);near(m.gain(a),.4*Math.sqrt(.5));m.cross(200);near(m.gain(a),0);near(m.gain(b),1);
  m.retain(Set.of(c,b));ok(m.selected(0)==null);near(m.gain(a),1);ok(m.selected(1).equals(b));
  ok(m.assign(1,null,live));near(m.gain(b),1);ok(m.assign(1,b,live));
  m.level(1,-200);m.cross(-40);near(m.gain(b),0);ok(m.level(1)==0&&m.cross()==0);
  m.cross(64);m.level(1,38);Path file=dir.resolve("mix.bin");m.save(file);
  // Existing files may contain the retired personal-audio bit; preserve it inert and don't change room behavior.
  byte[] old=Files.readAllBytes(file);old[4]|=2;Files.write(file,old);
  var copy=LocalMixState.load(file);ok(copy.enabled);near(copy.room(dim,.5,.5,.5,true),1);
  copy.save(file);ok((Files.readAllBytes(file)[4]&2)!=0);ok(copy.zones(dim).size()==7);near(copy.room(dim,.5,.5,.5,false),0);
  ok(copy.selected(1)==null);ok(copy.cross()==64&&copy.level(0)==40&&copy.level(1)==38);
  byte[] valid=Files.readAllBytes(file);
  ok(!new String(valid,java.nio.charset.StandardCharsets.ISO_8859_1).contains(b.source().toString()));Files.write(file,new byte[]{0,0,0,0},StandardOpenOption.APPEND);
  ok(LocalMixState.load(file).zones(dim).isEmpty());Files.write(file,Arrays.copyOf(valid,valid.length-2));ok(LocalMixState.load(file).zones(dim).isEmpty());
  Files.write(file,new byte[100_000]);ok(LocalMixState.load(file).zones(dim).isEmpty());
 }
}
