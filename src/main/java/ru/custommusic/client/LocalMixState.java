package ru.custommusic.client;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Listener preferences; deck identities are ephemeral and are never serialized. */
final class LocalMixState {
    static final int MAX_DIMS=32, MAX_ZONES=8, MIN_RADIUS=4, MAX_RADIUS=64;
    private static final int MAGIC=0x434d5831,MAX_BYTES=32768;
    private static final Pattern DIM=Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    record Key(UUID source,int revision,String track){}
    record Deck(Key key,String title){}
    record Zone(int x,int y,int z,int radius) {
        boolean contains(double px,double py,double pz){
            double dx=px-(x+.5),dy=py-(y+.5),dz=pz-(z+.5);
            return dx*dx+dy*dy+dz*dz<=(double)radius*radius;
        }
    }
    boolean enabled=true;
    // Retain the retired personal-audio flag in existing preference files only.
    private boolean legacyPersonalFlag;
    private int cross=50;
    private final int[] levels={100,100};
    private final Key[] selected=new Key[2];
    private final Map<String,List<Zone>> rooms=new LinkedHashMap<>();
    private static boolean validDim(String d){return d!=null&&d.length()<=128&&DIM.matcher(d).matches();}
    List<Zone> zones(String d){return List.copyOf(rooms.getOrDefault(d,List.of()));}
    boolean add(String dim,int x,int y,int z,int r){
        if(!validDim(dim)||Math.abs((long)x)>30_000_000||Math.abs((long)z)>30_000_000||Math.abs((long)y)>32768||
            r<MIN_RADIUS||r>MAX_RADIUS||rooms.size()>=MAX_DIMS&&!rooms.containsKey(dim))return false;
        var rows=rooms.computeIfAbsent(dim,k->new ArrayList<>());
        if(rows.size()>=MAX_ZONES||rows.stream().anyMatch(a->a.x==x&&a.y==y&&a.z==z))return false;
        return rows.add(new Zone(x,y,z,r));
    }
    boolean remove(String dim,int i){
        var rows=rooms.get(dim);if(rows==null||i<0||i>=rows.size())return false;
        rows.remove(i);if(rows.isEmpty())rooms.remove(dim);return true;
    }
    float room(String dim,double x,double y,double z,boolean personal){
        if(!enabled||personal)return 1;
        var rows=rooms.get(dim);if(rows!=null)for(var zone:rows)if(zone.contains(x,y,z))return 0;
        return 1;
    }
    boolean assign(int i,Key key,Set<Key> live){
        if(i<0||i>1||key!=null&&(!live.contains(key)||key.equals(selected[1-i])))return false;
        selected[i]=key;return true;
    }
    void retain(Set<Key> live){for(int i=0;i<2;i++)if(selected[i]!=null&&!live.contains(selected[i]))selected[i]=null;}
    Key selected(int i){return selected[i];}
    int cross(){return cross;}
    void cross(int v){cross=Math.clamp(v,0,100);}
    int level(int i){return levels[i];}
    void level(int i,int v){levels[i]=Math.clamp(v,0,100);}
    float gain(Key key){
        if(key==null)return 1;
        double angle=Math.PI*cross/200;
        if(key.equals(selected[0]))return cross==100?0:(float)(levels[0]/100d*Math.cos(angle));
        if(key.equals(selected[1]))return cross==0?0:(float)(levels[1]/100d*Math.sin(angle));
        return 1;
    }
    private static int percent(DataInputStream in)throws IOException{
        int x=in.readUnsignedByte();if(x>100)throw new IOException("value");return x;
    }
    static LocalMixState load(Path file){
        var m=new LocalMixState();if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))return m;
        try(InputStream f=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){
            byte[] data=f.readNBytes(MAX_BYTES+1);if(data.length>MAX_BYTES)return m;
            var in=new DataInputStream(new ByteArrayInputStream(data));
            if(in.readInt()!=MAGIC)return m;
            var loaded=new LocalMixState();int flags=in.readUnsignedByte();if(flags>3)return m;
            loaded.enabled=(flags&1)!=0;loaded.legacyPersonalFlag=(flags&2)!=0;loaded.cross=percent(in);loaded.levels[0]=percent(in);loaded.levels[1]=percent(in);
            int dims=in.readUnsignedByte();if(dims>MAX_DIMS)return m;
            for(int d=0;d<dims;d++){
                String name=in.readUTF();int count=in.readUnsignedByte();if(!validDim(name)||loaded.rooms.containsKey(name)||count<1||count>MAX_ZONES)return m;
                for(int i=0;i<count;i++)if(!loaded.add(name,in.readInt(),in.readInt(),in.readInt(),in.readUnsignedByte()))return m;
            }
            return in.read()==-1?loaded:m;
        }catch(IOException|SecurityException ex){return m;}
    }
    void save(Path file)throws IOException{
        Path parent=file.toAbsolutePath().getParent();Files.createDirectories(parent);Path tmp=Files.createTempFile(parent,"mix-",".tmp");
        try{
            try(var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))){
                out.writeInt(MAGIC);out.writeByte((enabled?1:0)|(legacyPersonalFlag?2:0));out.writeByte(cross);out.writeByte(levels[0]);out.writeByte(levels[1]);out.writeByte(rooms.size());
                for(var entry:rooms.entrySet()){out.writeUTF(entry.getKey());out.writeByte(entry.getValue().size());for(var z:entry.getValue()){out.writeInt(z.x);out.writeInt(z.y);out.writeInt(z.z);out.writeByte(z.radius);}}
            }
            try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException fallback){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(tmp);}
    }
}
