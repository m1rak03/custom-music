package ru.custommusic;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Seek anchors for the *actual* published MP3 including VBR. Metadata-only index, built off the game thread. */
final class PortableTrackIndex {
    record Cue(int offset,long timeMs){}
    private final Cue[] cues;
    private final int bytes;
    private final long duration;
    private PortableTrackIndex(List<Cue> cues,int bytes,long duration){this.cues=cues.toArray(Cue[]::new);this.bytes=bytes;this.duration=duration;}
    int bytes(){return bytes;}
    long durationMs(){return duration;}
    Cue cue(long millis){
        long target=Math.max(0,millis-150); // warm up the layer-III bit reservoir before emitting the desired position
        int lo=0,hi=cues.length;
        while(lo+1<hi){int mid=(lo+hi)>>>1;if(cues[mid].timeMs<=target)lo=mid;else hi=mid;}
        return cues[lo];
    }
    /** Exclusive decoder prefetch boundary in actual media time, not a bitrate-dependent byte allowance. */
    int readHorizon(long playingMs){
        long target=Math.min(duration,Math.max(0,playingMs)+2200);int lo=0,hi=cues.length;
        while(lo<hi){int mid=(lo+hi)>>>1;if(cues[mid].timeMs<target)lo=mid+1;else hi=mid;}
        return lo<cues.length?cues[lo].offset:bytes;
    }
    private static final int[] MPEG1_BR={0,32,40,48,56,64,80,96,112,128,160,192,224,256,320};
    private static final int[] MPEG2_BR={0,8,16,24,32,40,48,56,64,80,96,112,128,144,160};
    private static final int[] SAMPLE={44100,48000,32000};
    static PortableTrackIndex open(Path path,long expectedSize)throws IOException{
        if(expectedSize<8||expectedSize>64L*1024*1024||Files.isSymbolicLink(path)||!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)!=expectedSize)
            throw new IOException("Unavailable publication");
        try(var in=new BufferedInputStream(Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS),32768)){
            int pos=0;in.mark(10);byte[] tag=in.readNBytes(10);
            if(tag.length==10&&tag[0]=='I'&&tag[1]=='D'&&tag[2]=='3'){
                int n=0;for(int i=6;i<10;i++){if((tag[i]&128)!=0)throw new IOException("Invalid ID3");n=(n<<7)|(tag[i]&127);}
                pos=10+n+(tag[3]==4&&(tag[5]&16)!=0?10:0);
                if(pos>expectedSize-8)throw new IOException("No audio frames");
                in.skipNBytes(pos-10);
            }else in.reset();
            var marks=new ArrayList<Cue>();double elapsed=0,nextAnchor=0;int frames=0;
            while(expectedSize-pos>=4){
                if((frames&2047)==0&&Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                int a=in.read(),b=in.read(),c=in.read(),d=in.read();
                int version=(b>>>3)&3,bb=c>>>4,sr=(c>>>2)&3;
                if(a!=255||(b&224)!=224||version==1||((b>>>1)&3)!=1||bb==0||bb>=15||sr==3||d<0){
                    if(frames>=2)break;
                    throw new IOException("Invalid MP3 framing");
                }
                int rate=SAMPLE[sr]/(version==3?1:version==2?2:4);
                int kb=(version==3?MPEG1_BR:MPEG2_BR)[bb];
                int frame=(version==3?144000:72000)*kb/rate+((c>>>1)&1);
                if(frame<4||expectedSize-pos<frame)throw new IOException("Truncated MP3");
                if(elapsed>=nextAnchor){marks.add(new Cue(pos,(long)elapsed));nextAnchor=elapsed+500;}
                in.skipNBytes(frame-4);pos+=frame;elapsed+=1000d*(version==3?1152:576)/rate;frames++;
            }
            if(frames<2||elapsed<1||marks.isEmpty())throw new IOException("No playable frames");
            return new PortableTrackIndex(marks,pos,(long)elapsed);
        }
    }
}
