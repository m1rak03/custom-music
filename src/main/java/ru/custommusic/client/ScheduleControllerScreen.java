package ru.custommusic.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import ru.custommusic.ScheduleControllerMenu;

public final class ScheduleControllerScreen extends AbstractContainerScreen<ScheduleControllerMenu> {
    private final Button[] buttons=new Button[13];
    public ScheduleControllerScreen(ScheduleControllerMenu m,Inventory inv,Component t){super(m,inv,t);imageWidth=262;imageHeight=208;}
    private static Component tr(String id){return Component.translatable(id);}
    private void add(int id,int x,int y,int width,Component label){
        var b=StudioUi.button(label,button->{if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);})
              .bounds(leftPos+x,topPos+y,width,18).tooltip(Tooltip.create(label)).build();buttons[id]=addRenderableWidget(b);
    }
    @Override protected void init(){
        super.init();add(0,10,26,164,tr("schedule.custommusic.bind"));add(1,177,26,75,tr("pocketremote.custommusic.unbind"));
        for(int i=0;i<6;i++)add(4+i,10+i*41,72,39,Component.literal(new String[]{"−1000","+1000","−100","+100","−1","+1"}[i]));
        add(10,10,98,164,tr("pocketremote.custommusic.turn_off"));add(11,177,98,36,Component.literal("−10"));add(12,216,98,36,Component.literal("+10"));
        add(2,10,147,118,tr("schedule.custommusic.arm"));add(3,134,147,118,tr("schedule.custommusic.disarm"));containerTick();
    }
    @Override protected void containerTick(){
        super.containerTick();if(buttons[0]==null)return;
        boolean armed=menu.value(1)!=0,cap=menu.value(2)!=0,paired=menu.value(4)!=0;
        buttons[1].active=paired;buttons[2].active=paired&&!armed;buttons[3].active=armed;
        buttons[10].setMessage(tr(cap?"schedule.custommusic.cap":"schedule.custommusic.stop"));buttons[10].setTooltip(Tooltip.create(buttons[10].getMessage()));
        buttons[11].active=cap&&menu.value(3)>0;buttons[12].active=cap&&menu.value(3)<100;
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);}
    private void row(GuiGraphics g,Component c,int y,int color){g.drawString(font,font.plainSubstrByWidth(c.getString(),imageWidth-20),10,y,color,false);}
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        row(g,title,8,StudioUi.INK);
        int tick=menu.value(0),minutes=(360+tick*60/1000)%1440;
        row(g,Component.translatable("schedule.custommusic.time",String.format(java.util.Locale.ROOT,"%02d:%02d",minutes/60,minutes%60),tick),57,StudioUi.INK);
        if(menu.value(2)!=0)row(g,Component.translatable("pocketremote.custommusic.volume",menu.value(3)),122,StudioUi.INK);
        row(g,tr(menu.value(4)==0?"schedule.custommusic.unpaired":"pocketremote.custommusic.paired"),134,StudioUi.MUTED);
        row(g,tr(menu.value(1)!=0?"pocketremote.custommusic.active":"pocketremote.custommusic.inactive"),172,menu.value(1)!=0?StudioUi.GREEN:StudioUi.MUTED);
        int result=menu.value(5);
        if(result!=0)row(g,tr(result==2?"pocketremote.custommusic.unavailable":"schedule.custommusic.applied"),187,result==2?StudioUi.COPPER:StudioUi.GREEN);
    }
    @Override public void render(GuiGraphics g,int x,int y,float p){super.render(g,x,y,p);renderTooltip(g,x,y);}
}
