package ru.custommusic;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import ru.custommusic.MediaNetworkDiagnostics.*;

/** Personal teaching cursor only. No network identifiers or live evidence are written to disk. */
public final class SetupLesson {
    public static final int FINISHED=4;
    private int step,cable=-1,output=-1;
    private Input input;
    private List<Integer> examples=List.of();
    public SetupLesson(int cursor){step=cursor>=0&&cursor<=FINISHED?cursor:0;}
    public int step(){return step;}
    public void restart(){step=0;}
    public boolean back(){if(step==0)return false;step--;return true;}
    public void clear(){input=null;examples=List.of();cable=output=-1;}
    public void bind(Input data){
        clear();if(data==null)return;
        input=data;
        for(var e:data.edges()){
            if(e.from()==0&&data.nodes().get(e.to()).kind()==Kind.CABLE){cable=e.to();break;}
        }
        for(int i=1;i<data.nodes().size();i++){
            var kind=data.nodes().get(i).kind();
            if(kind==Kind.SPEAKER||kind==Kind.DISPLAY||kind==Kind.PROJECTOR){output=i;break;}
        }
        var next=new ArrayList<Integer>();next.add(0);if(cable>=0)next.add(cable);if(output>=0)next.add(output);
        examples=List.copyOf(next);
    }
    private boolean current(Input source){return source!=null&&input==source;}
    public List<Integer> examples(Input source){return current(source)?examples:List.of();}
    public int target(Input source){
        if(!current(source)||source.nodes().getFirst().status()!=Status.READY)return -1;
        return switch(step){case 0 -> 0;case 1 -> cable;case 2,3 -> cable<0?-1:output;default -> -1;};
    }
    public boolean choose(Input source,int index){
        if(step>=3||index<0||target(source)!=index)return false;
        step++;return true;
    }
    public boolean answer(Input source,boolean routeReported){
        int i=target(source);
        if(step!=3||i<0||routeReported!=(source.nodes().get(i).status()==Status.CONNECTED))return false;
        step++;return true;
    }
    public static int read(Path file){
        try{
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>8)return 0;
            var s=Files.readString(file);
            return s.matches("1:[0-4]")?s.charAt(2)-'0':0;
        }catch(IOException|SecurityException unavailable){return 0;}
    }
    public static boolean save(Path file,int step){
        if(step<0||step>FINISHED)return false;
        Path tmp=null;
        try{
            Files.createDirectories(file.getParent());
            tmp=Files.createTempFile(file.getParent(),"lesson-",".tmp");
            Files.writeString(tmp,"1:"+step);
            try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException ignored){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
            return true;
        }catch(IOException|SecurityException unavailable){return false;}
        finally{if(tmp!=null)try{Files.deleteIfExists(tmp);}catch(IOException|SecurityException ignored){}}
    }
}
