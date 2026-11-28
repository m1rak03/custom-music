package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
public final class DisplayScreen extends AbstractContainerScreen<DisplayMenu> {
 private java.util.UUID initialized;
 public DisplayScreen(DisplayMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=250;imageHeight=240;}
 private Component tr(String key,Object...args){return Component.translatable("display.custommusic."+key,args);}
 private void action(int id){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
 protected void init(){super.init();initialized=menu.display()==null?null:menu.display().id;for(int i=0;i<6;i++){int command=i;String key=switch(i){case 0->"power";case 1->"dimmer";case 2->"brighter";case 3->"aspect";case 4->"refresh";default->"source";};addRenderableWidget(new StudioUi.ActionButton(leftPos+10,topPos+25+i*21,230,19,tr(key).getString(),()->action(command)));}extra();}
 protected void containerTick(){super.containerTick();var e=menu.display();if(e!=null&&!e.id.equals(initialized))init(minecraft,width,height);}
  private void extra(){addRenderableWidget(new StudioUi.ActionButton(leftPos+124,topPos+153,116,18,Component.translatable("shared.custommusic.open").getString(),()->{if(menu.display()!=null)minecraft.setScreen(new SharedVideoScreen(this,menu.display()));}));if(menu.display()!=null&&DisplayType.of(menu.display().getBlockState())==DisplayType.CHANNELS){addRenderableWidget(new StudioUi.ActionButton(leftPos+10,topPos+174,110,18,Component.translatable("channels.custommusic.title").getString(),()->minecraft.setScreen(new ChannelScreen(this,menu.display()))));addRenderableWidget(new StudioUi.ActionButton(leftPos+124,topPos+174,116,18,Component.translatable("channels.custommusic.play").getString(),()->{try{var s=VideoSessions.openChannels(menu.display(),()->minecraft.setScreen(this),width,height);minecraft.setScreen(s.browser);}catch(IllegalStateException ex){minecraft.player.displayClientMessage(Component.translatable("cinema.custommusic.decoder_limit"),true);}}));}}
 protected void renderBg(GuiGraphics g,float partial,int x,int y){StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);}
 protected void renderLabels(GuiGraphics g,int mx,int my){g.drawString(font,title,10,8,StudioUi.INK,false);var e=menu.display();if(e==null)return;String[] ratios={tr("auto").getString(),"16:9","21:9","4:3","9:16"};String text=Component.translatable("access.custommusic."+(e.enabled?"on":"off")).getString()+" · "+e.brightness+"% · "+ratios[e.aspect];g.drawString(font,text,10,211,StudioUi.GREEN,false);g.drawString(font,tr("route."+e.route),10,225,StudioUi.MUTED,false);}
 public void render(GuiGraphics g,int x,int y,float partial){super.render(g,x,y,partial);renderTooltip(g,x,y);}
}
