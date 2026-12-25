package ru.custommusic.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import ru.custommusic.AudioEquipment;
import ru.custommusic.SpeakerEntity;

/** Deterministic preview of the output profile at a stated sample rate, not observed audio. */
final class SpeakerResponseView {
    private static final int COUNT=65, RATE=44100;
    private static final int X=18,Y=24,W=254,H=61;
    private final double[] db=new double[COUNT];
    private int bass=-100,mid,high,cutoff; private boolean sub;

    private void update(SpeakerEntity e) {
        boolean isSub=e.equipment()==AudioEquipment.SUB;
        if(bass==e.bassDb&&mid==e.midDb&&high==e.trebleDb&&cutoff==e.cutoff&&sub==isSub)return;
        bass=e.bassDb;mid=e.midDb;high=e.trebleDb;cutoff=e.cutoff;sub=isSub;
        var filter=new OutputEqualizer(RATE);
        filter.configure(bass,mid,high,sub,cutoff);
        for(int i=0;i<COUNT;i++)db[i]=filter.responseDb(20*Math.pow(1000,i/(COUNT-1.0)));
    }
    void render(GuiGraphics g,Font f,SpeakerEntity e) {
        update(e);
        g.fill(X,Y,X+W+1,Y+H+1,StudioUi.INSET);
        for(int i=0;i<=3;i++)g.fill(X+W*i/3,Y,X+W*i/3+1,Y+H+1,StudioUi.OUTLINE);
        for(int gain:new int[]{-36,-24,-12,0,12})g.fill(X,Y+toY(gain),X+W+1,Y+toY(gain)+1,gain==0?StudioUi.MUTED:StudioUi.OUTLINE);
        int last=toY(db[0]);
        for(int x=1;x<=W;x++){
            double t=x*(COUNT-1.)/W;int i=(int)t;double v=db[i]+(db[Math.min(i+1,COUNT-1)]-db[i])*(t-i);
            int next=toY(v);g.fill(X+x,Y+Math.min(last,next),X+x+1,Y+Math.max(last,next)+1,StudioUi.GREEN);last=next;
        }
        g.drawString(f,"+12 dB",X+3,Y+1,StudioUi.INK,false);g.drawString(f,"−36 dB",X+3,Y+H-9,StudioUi.INK,false);
        g.drawString(f,"20 Hz",X,Y+H+3,StudioUi.MUTED,false);g.drawString(f,"200",X+W/3-6,Y+H+3,StudioUi.MUTED,false);
        g.drawString(f,"2 k",X+W*2/3-6,Y+H+3,StudioUi.MUTED,false);g.drawString(f,"20 kHz",X+W-32,Y+H+3,StudioUi.MUTED,false);
        g.drawString(f,Component.translatable("pocketremote.custommusic.volume",e.volumePercent),X,101,StudioUi.INK,false);
        g.fill(156,101,270,108,StudioUi.OUTLINE);g.fill(156,101,156+114*Math.clamp(e.volumePercent,0,100)/100,108,e.enabled?StudioUi.GREEN:StudioUi.MUTED);
        g.drawString(f,Component.translatable(e.enabled?"speaker.custommusic.on":"speaker.custommusic.off"),X,114,StudioUi.MUTED,false);
        var note=Component.translatable("eq.custommusic.scope");
        var rows=f.split(note,252);for(int i=0;i<Math.min(3,rows.size());i++)g.drawString(f,rows.get(i),X,129+i*9,StudioUi.MUTED,false);
    }
    private static int toY(double gain){return (int)Math.round((12-Math.clamp(gain,-36.,12.))*H/48.);}
}
