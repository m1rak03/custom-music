package ru.custommusic.client;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Local-only settings for the headset worn when opened. No packets or item edits. */
final class HeadphoneTimerScreen extends ScalableMenuScreen {
    private final Screen parent;
    private final HeadphoneSleepTimer.Scope expected;
    private EditBox minutes;
    private Button start,cancel,wake;
    private final Button[] presets=new Button[3];
    HeadphoneTimerScreen(Screen parent) {
        super(tr("title")); this.parent=parent; expected=HeadphonesClient.scope();
    }
    static Component tr(String key,Object... args){return Component.translatable("sleeptimer.custommusic."+key,args);}
    static Component status() {
        if(HeadphonesClient.asleep())return tr("asleep");
        long seconds=HeadphonesClient.secondsLeft();
        return seconds==0?tr("off"):tr("remaining",String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60));
    }
    private int w(){return Math.min(300,viewWidth()-16);}
    private int y(){return Math.max(34,(viewHeight()-130)/2+7);}
    @Override protected void init() {fitViewport(320,190);
        int w=w(),x=(viewWidth()-w)/2,y=y(),gap=4,s=(w-2*gap)/3;
        int[] values={15,30,60};
        for(int i=0;i<values.length;i++){
            int n=values[i];
            presets[i]=addRenderableWidget(StudioUi.button(tr("preset",n),b->HeadphonesClient.arm(expected,n)).bounds(x+i*(s+gap),y+15,s,18).build());
        }
        minutes=addRenderableWidget(new EditBox(font,x,y+49,Math.min(80,w/3),18,tr("custom")));
        minutes.setMaxLength(3); minutes.setFilter(v->v.matches("[0-9]{0,3}")); minutes.setValue("45");
        int dx=Math.min(80,w/3)+gap;
        start=addRenderableWidget(StudioUi.button(tr("start"),b->HeadphonesClient.arm(expected,value())).bounds(x+dx,y+49,w-dx,18).build());
        cancel=addRenderableWidget(StudioUi.button(Component.translatable("gui.cancel"),b->HeadphonesClient.cancel(expected)).bounds(x,y+71,(w-gap)/2,18).build());
        wake=addRenderableWidget(StudioUi.button(tr("wake"),b->HeadphonesClient.wake(expected)).bounds(x+(w-gap)/2+gap,y+71,(w-gap)/2,18).build());
        addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(x,y+94,w,18).build());
        update();
    }
    private int value(){try{return Integer.parseInt(minutes.getValue());}catch(NumberFormatException e){return 0;}}
    private boolean current(){return expected!=null && expected.equals(HeadphonesClient.scope());}
    private void update(){
        boolean current=current(),available=current&&HeadphonesClient.outputAllowed();
        for(var b:presets)b.active=available;
        int v=value();start.active=available&&v>=1&&v<=HeadphoneSleepTimer.MAX_MINUTES;
        cancel.active=current&&HeadphonesClient.secondsLeft()>0; wake.active=current&&HeadphonesClient.asleep();
    }
    @Override public void tick(){if(!current()){minecraft.setScreen(null);return;}update();}
    @Override protected void renderScaled(GuiGraphics g,int mx,int my,float pt){
        StudioUi.background(g,viewWidth(),viewHeight());
        g.drawCenteredString(font,title,viewWidth()/2,9,StudioUi.INK);
        g.drawCenteredString(font,status(),viewWidth()/2,y(),StudioUi.GREEN);
        g.drawCenteredString(font,tr("custom"),viewWidth()/2,y()+38,StudioUi.MUTED);update();
        for(var widget:renderables)widget.render(g,mx,my,pt);
    }
    @Override public void onClose(){minecraft.setScreen(current()?parent:null);}
    @Override public boolean isPauseScreen(){return false;}
}
