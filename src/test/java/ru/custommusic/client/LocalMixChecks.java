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
  Path file=dir.resolve("mix.bin");m.save(file);
  // Existing file header has old DJ crossfader/gain values; preserve them as inert bytes.
  byte[] old=Files.readAllBytes(file);old[4]|=2;old[5]=64;old[6]=40;old[7]=38;Files.write(file,old);
  var copy=LocalMixState.load(file);ok(copy.enabled);near(copy.room(dim,.5,.5,.5,true),1);
  copy.save(file);ok(Arrays.equals(Arrays.copyOf(old,8),Arrays.copyOf(Files.readAllBytes(file),8)));
  ok(copy.zones(dim).size()==7);near(copy.room(dim,.5,.5,.5,false),0);
  byte[] valid=Files.readAllBytes(file);
  Files.write(file,new byte[]{0,0,0,0},StandardOpenOption.APPEND);
  ok(LocalMixState.load(file).zones(dim).isEmpty());Files.write(file,Arrays.copyOf(valid,valid.length-2));ok(LocalMixState.load(file).zones(dim).isEmpty());
  Files.write(file,new byte[100_000]);ok(LocalMixState.load(file).zones(dim).isEmpty());
 }
}
