package ru.custommusic.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.Locale;

/** Local themes and a real pinned-taskbar editor, with live color sample and explicit reset. */
final class DesktopAppearanceScreen extends ScalableMenuScreen {
    private final DesktopAppearance appearance;
    private final int computerTheme;
    private final Runnable close;
    private int page,left,top,panelWidth,panelHeight,pageSize;
    private List<RecentApplications.App> rows=List.of();

    DesktopAppearanceScreen(DesktopAppearance appearance,int computerTheme,Runnable close){
        super(tr("title"));this.appearance=appearance;this.computerTheme=computerTheme;this.close=close;
    }

    static Component tr(String key){return Component.translatable("desktoplook.custommusic."+key);}
    private Button button(int x,int y,int w,Component text,Runnable action){
        var b=addRenderableWidget(StudioUi.button(text,ignored->action.run()).bounds(x,y,w,20).build());
        b.setTooltip(Tooltip.create(text));
        return b;
    }

    private void themeStep(int step){
        var values=DesktopAppearance.Theme.values();
        appearance.theme(values[Math.floorMod(appearance.theme().ordinal()+step,values.length)]);
        rebuildKeepingFocus();
    }

    private void reveal(RecentApplications.App app){
        page=Math.max(0,appearance.choices().indexOf(app)/Math.max(1,pageSize));rebuildKeepingFocus();
    }

    @Override protected void init(){fitViewport(390,284);
        panelWidth=Math.min(390,viewWidth()-16);panelHeight=Math.min(284,viewHeight()-12);
        left=(viewWidth()-panelWidth)/2;top=(viewHeight()-panelHeight)/2;
        int content=panelWidth-24;
        button(left+12,top+30,20,Component.literal("‹"),()->themeStep(-1));
        int themeWidth=content-76;
        button(left+36,top+30,themeWidth,tr(appearance.theme().name().toLowerCase(Locale.ROOT)),()->themeStep(1));
        button(left+40+themeWidth,top+30,20,Component.literal("›"),()->themeStep(1));
        rows=appearance.choices();
        pageSize=Math.max(1,(panelHeight-122)/24);
        int last=Math.max(0,(rows.size()-1)/pageSize);page=Math.clamp(page,0,last);
        int toggleWidth=Math.max(58,Math.min(100,content/3)),controlsX=left+panelWidth-12-toggleWidth-48;
        for(int i=0;i<pageSize&&page*pageSize+i<rows.size();i++){
            var app=rows.get(page*pageSize+i);int y=top+68+i*24;
            int pinned=appearance.pins().indexOf(app);
            var toggle=button(controlsX,y,toggleWidth,tr(pinned>=0?"unpin":"pin"),()->{appearance.toggle(app);reveal(app);});
            toggle.setTooltip(Tooltip.create(RecentAppsScreen.label(app).copy().append(": ").append(tr(pinned>=0?"unpin":"pin"))));
            button(controlsX+toggleWidth+4,y,20,Component.literal("↑"),()->{appearance.move(app,-1);reveal(app);}).active=pinned>0;
            button(controlsX+toggleWidth+28,y,20,Component.literal("↓"),()->{appearance.move(app,1);reveal(app);}).active=pinned>=0&&pinned<appearance.pins().size()-1;
        }
        int half=(content-4)/2;
        button(left+12,top+panelHeight-50,half,Component.literal("←"),()->{page--;rebuildKeepingFocus();}).active=page>0;
        button(left+16+half,top+panelHeight-50,content-half-4,Component.literal("→"),()->{page++;rebuildKeepingFocus();}).active=page<last;
        button(left+12,top+panelHeight-26,half,tr("reset"),()->{appearance.reset();page=0;rebuildKeepingFocus();});
        button(left+16+half,top+panelHeight-26,content-half-4,Component.translatable("gui.done"),this::onClose);
    }

    @Override protected void renderScaled(GuiGraphics g,int mx,int my,float partial){
        StudioUi.background(g,viewWidth(),viewHeight());DesktopUi.panel(g,left,top,panelWidth,panelHeight,DesktopUi.SURFACE);
        Component header=appearance.hasError()?tr("storage_error"):appearance.sessionOnly()?tr("session_only"):title;
        g.fill(left+4,top+4,left+panelWidth-4,top+20,0xffe5d5c1);
        g.fill(left+4,top+19,left+panelWidth-4,top+20,DesktopUi.COPPER);
        StudioUi.label(g,font,header,left+12,top+9,panelWidth-24,appearance.hasError()?0xff974042:DesktopUi.INK);
        StudioUi.label(g,font,tr("theme"),left+12,top+21,panelWidth-24,DesktopUi.COPPER);
        var palette=appearance.palette(computerTheme);
        int swatch=left+panelWidth-36;
        g.fill(swatch,top+30,swatch+24,top+50,palette.bar());
        g.fill(swatch+2,top+32,swatch+22,top+45,palette.background());
        g.fill(swatch+11,top+40,swatch+22,top+45,palette.stripes());
        StudioUi.label(g,font,tr("taskbar"),left+12,top+57,panelWidth-24,DesktopUi.COPPER);
        int available=panelWidth-24-Math.max(58,Math.min(100,(panelWidth-24)/3))-52;
        for(int i=0;i<pageSize&&page*pageSize+i<rows.size();i++){
            var app=rows.get(page*pageSize+i);
            boolean pinned=appearance.pins().contains(app);int y=top+68+i*24;
            g.fill(left+8,y,left+panelWidth-8,y+20,pinned?0xffe5cdb1:(i%2==0?0xffefe5d8:DesktopUi.SURFACE));
            if(pinned)g.fill(left+8,y+2,left+10,y+18,DesktopUi.COPPER);
            Component label=RecentAppsScreen.label(app);
            StudioUi.label(g,font,label,left+12,y+6,Math.max(1,available),DesktopUi.INK);
        }
        for(var widget:renderables)widget.render(g,mx,my,partial);
    }
    @Override public void onClose(){close.run();}
    @Override public boolean isPauseScreen(){return false;}
}
