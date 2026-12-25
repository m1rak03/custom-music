package ru.custommusic.client;

import ru.custommusic.DeviceAccess;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import java.util.function.Supplier;

public final class DeviceAccessScreen extends ScalableMenuScreen {
    private final Screen parent;
    private final int menu;
    private final Supplier<DeviceAccess> policy;
    private int left,content;
    public DeviceAccessScreen(Screen parent,int menu,Supplier<DeviceAccess> policy){
        super(Component.translatable("access.custommusic.title"));this.parent=parent;this.menu=menu;this.policy=policy;
    }
    @Override protected void init(){
        fitViewport(360,210);
        content=Math.min(380,viewWidth()-24);left=(viewWidth()-content)/2;
        for(int i=0;i<3;i++){
            int right=i;var label=Component.translatable("access.custommusic."+i);
            addRenderableWidget(StudioUi.button(label,b->{if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu,20+right);})
                .bounds(left+8,45+i*35,content-110,20).tooltip(Tooltip.create(label)).build());
        }
        addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(left,160,content,20).build());
    }
    @Override protected void renderScaled(GuiGraphics g,int x,int y,float p){
        StudioUi.centeredLabel(g,font,title,viewWidth()/2,12,content,StudioUi.INK);
        StudioUi.panel(g,left,36,content,116);
        for(int i=0;i<3;i++){
            boolean shared=policy.get().shared(DeviceAccess.Right.values()[i]);
            int yRow=45+i*35,statusLeft=left+content-92,color=shared?StudioUi.GREEN:StudioUi.MUTED;
            StudioUi.panel(g,statusLeft,yRow,84,20);
            StudioUi.lamp(g,statusLeft+7,yRow+8,color);
            StudioUi.label(g,font,Component.translatable("access.custommusic."+(shared?"on":"off")),statusLeft+16,yRow+6,64,color);
        }
        for(var widget:renderables)widget.render(g,x,y,p);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
    @Override public boolean isPauseScreen(){return false;}
}
