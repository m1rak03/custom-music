package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import java.util.function.Supplier;
public final class DeviceAccessScreen extends ScalableMenuScreen {
 private final Screen parent;private final int menu;private final Supplier<DeviceAccess> policy;
 public DeviceAccessScreen(Screen parent,int menu,Supplier<DeviceAccess> policy){super(Component.translatable("access.custommusic.title"));this.parent=parent;this.menu=menu;this.policy=policy;}
 protected void init(){fitViewport(360,210);for(int i=0;i<3;i++){int right=i;addRenderableWidget(StudioUi.button(Component.translatable("access.custommusic."+i),b->{if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu,20+right);}).bounds(viewWidth()/2-120,45+i*35,240,20).build());}addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(viewWidth()/2-120,160,240,20).build());}
 protected void renderScaled(GuiGraphics g,int x,int y,float p){StudioUi.background(g,viewWidth(),viewHeight());g.drawCenteredString(font,title,viewWidth()/2,20,0xffffffff);for(var w:renderables)w.render(g,x,y,p);for(int i=0;i<3;i++)g.drawString(font,Component.translatable("access.custommusic."+(policy.get().shared(DeviceAccess.Right.values()[i])?"on":"off")),viewWidth()/2+124,51+i*35,StudioUi.GREEN,false);}
 public void onClose(){minecraft.setScreen(parent);}public boolean isPauseScreen(){return false;}
}
