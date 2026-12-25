package ru.custommusic.client;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import ru.custommusic.PocketRemoteLink;
import ru.custommusic.PocketRemoteMenu;

/** Localized, bounded remote UI. Current state comes from authoritative menu data slots. */
public final class PocketRemoteScreen extends ScalableControlMenuScreen<PocketRemoteMenu> {
    private Button control,down,up,unbind;
    public PocketRemoteScreen(PocketRemoteMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);imageWidth=232;imageHeight=148;
    }

    private Component tr(String key,Object...args){return Component.translatable("pocketremote.custommusic."+key,args);}
    private Button button(int x,int y,int w,Component value,int action){
        return addRenderableWidget(StudioUi.button(value,b->{
            if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
        }).bounds(leftPos+x,topPos+y,w,20).build());
    }

    @Override protected void init(){
        super.init();control=button(12,65,208,tr("control"),PocketRemoteMenu.CONTROL);
        down=button(12,90,42,Component.literal("−10"),PocketRemoteMenu.VOLUME_DOWN);
        up=button(178,90,42,Component.literal("+10"),PocketRemoteMenu.VOLUME_UP);
        unbind=button(12,118,102,tr("unbind"),PocketRemoteMenu.UNPAIR);
        addRenderableWidget(StudioUi.button(Component.translatable("gui.done"),b->onClose()).bounds(leftPos+120,topPos+118,100,20).build());
        containerTick();
    }

    @Override protected void containerTick(){
        super.containerTick();if(control==null)return;
        var kind=menu.kind();boolean ready=menu.status()==PocketRemoteMenu.READY&&kind!=null;
        boolean source=kind==PocketRemoteLink.Kind.RADIO||kind==PocketRemoteLink.Kind.PLAYER;
        var label=tr(source?"pause":menu.active()?"turn_off":"turn_on");
        control.setMessage(label);control.setTooltip(Tooltip.create(label));
        control.active=ready&&(!source||menu.active());
        down.active=up.active=ready&&menu.volume()>=0;
        unbind.active=menu.status()!=PocketRemoteMenu.UNPAIRED;
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
        StudioUi.panel(g,leftPos+8,topPos+22,216,40);
        StudioUi.panel(g,leftPos+8,topPos+63,216,49);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        StudioUi.label(g,font,title,10,8,imageWidth-20,StudioUi.INK);
        var kind=menu.kind();var status=menu.status();boolean ready=status==PocketRemoteMenu.READY&&kind!=null;
        if(ready){
            StudioUi.label(g,font,tr(kind.name().toLowerCase(Locale.ROOT)),12,29,imageWidth-24,StudioUi.INK);
            StudioUi.label(g,font,tr(menu.active()?"active":"inactive"),12,43,imageWidth-24,menu.active()?StudioUi.GREEN:StudioUi.MUTED);
        }else{
            StudioUi.wrapLabel(g,font,tr(status==PocketRemoteMenu.UNPAIRED?"hint":"unavailable"),12,27,imageWidth-24,3,StudioUi.COPPER);
        }
        if(ready&&menu.volume()>=0)StudioUi.centeredLabel(g,font,tr("volume",menu.volume()),116,96,120,StudioUi.INK);
    }
    @Override protected void panelTooltips(GuiGraphics g,int mx,int my,int sx,int sy){
        super.panelTooltips(g,mx,my,sx,sy);
        var status=menu.status();
        if(status!=PocketRemoteMenu.READY||menu.kind()==null){
            var message=tr(status==PocketRemoteMenu.UNPAIRED?"hint":"unavailable");
            if(font.split(message,imageWidth-24).size()>3&&isHovering(12,27,imageWidth-24,30,mx,my))
                g.renderTooltip(font,message,sx,sy);
        }
    }

}
