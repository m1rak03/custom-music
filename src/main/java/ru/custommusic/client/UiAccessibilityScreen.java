package ru.custommusic.client;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import ru.custommusic.ClientUiConfig;

/** Native settings preview: only Apply persists, no change to global Minecraft GUI or server settings. */
final class UiAccessibilityScreen extends ScalableMenuScreen {
    private static final int MIN_WIDTH=360,MIN_HEIGHT=300;
    private final UiScaleDraft draft=new UiScaleDraft(ClientUiConfig.scale());
    private final Runnable close;
    private final Map<String,Button> buttons=new LinkedHashMap<>();
    private boolean closed,failed;
    private final Consumer<Screen> show;
    UiAccessibilityScreen(Runnable close,Consumer<Screen> show){super(tr("title"));this.close=close;this.show=show;}
    private void openBackups(){
        if(closed||draft.dirty())return;
        closed=true;
        show.accept(new SettingsBackupScreen(()->show.accept(new UiAccessibilityScreen(close,show))));
    }
    static Component tr(String key,Object...args){return Component.translatable("accessibility.custommusic."+key,args);}
    @Override protected void init(){rebuild(focusKey());}
    private String focusKey(){for(var b:buttons.entrySet())if(b.getValue()==getFocused())return b.getKey();return null;}
    private Button button(String key,Component label,int x,int y,int w,Runnable action){
        Button b=addRenderableWidget(StudioUi.button(label,v->action.run()).bounds(x,y,w,22).tooltip(Tooltip.create(label)).build());
        buttons.put(key,b);return b;
    }
    private void step(int direction){draft.step(direction);failed=false;rebuild(direction<0?"less":"more");}
    private void rebuild(String focus){
        fitViewport(MIN_WIDTH,MIN_HEIGHT,draft.requested());
        clearWidgets();buttons.clear();
        int w=Math.min(460,viewWidth()-24),x=(viewWidth()-w)/2;
        int third=(w-8)/3;
        button("less",tr("less"),x,82,third,()->step(-1)).active=draft.requested()>UiScaleDraft.DEFAULT;
        button("reset",tr("reset"),x+third+4,82,third,()->{draft.reset();failed=false;rebuild("reset");});
        button("more",tr("more"),x+2*(third+4),82,w-2*(third+4),()->step(1)).active=draft.requested()<UiScaleDraft.MAX;
        Button backups=button("backups",SettingsBackupScreen.tr("title"),x,viewHeight()-59,w,this::openBackups);
        backups.active=!draft.dirty();
        if(draft.dirty())backups.setTooltip(Tooltip.create(SettingsBackupScreen.tr("pending_scale")));
        button("apply",tr("apply"),x,viewHeight()-32,(w-4)/2,this::apply).active=ClientUiConfig.SPEC.isLoaded();
        button("cancel",Component.translatable("gui.cancel"),x+(w+4)/2,viewHeight()-32,(w-4)/2,this::onClose);
        Button restore=buttons.get(focus);
        if(restore!=null&&restore.active)setFocused(restore);
        else if(focus!=null)setFocused(buttons.get("reset"));
    }
    private void apply(){
        if(closed)return;
        if(!ClientUiConfig.apply(draft.requested())){failed=true;return;}
        draft.applied();closed=true;close.run();
    }
    private void lines(GuiGraphics g,Component text,int x,int y,int w,int max,int color){
        StudioUi.wrapLabel(g,font,text,x,y,w,max,color);
    }
    @Override protected void renderScaled(GuiGraphics g,int mx,int my,float p){
        int w=Math.min(460,viewWidth()-24),x=(viewWidth()-w)/2;
        StudioUi.frame(g,x-8,5,w+16,viewHeight()-10);
        StudioUi.centeredLabel(g,font,title,viewWidth()/2,12,w,StudioUi.INK);
        lines(g,tr("description"),x,29,w,3,StudioUi.MUTED);
        StudioUi.label(g,font,tr("requested",draft.requested()),x,59,w,StudioUi.INK);
        StudioUi.label(g,font,tr("effective",viewport().percent()),x,70,w,StudioUi.COPPER);
        StudioUi.panel(g,x,113,w,34);
        StudioUi.label(g,font,tr("sample"),x+6,120,w-12,StudioUi.INK);
        StudioUi.label(g,font,tr("keyboard"),x+6,132,w-12,StudioUi.MUTED);
        lines(g,tr("fit_hint"),x,157,w,3,StudioUi.INK);
        lines(g,tr("coverage"),x,188,w,4,StudioUi.MUTED);
        if(failed||!ClientUiConfig.SPEC.isLoaded())lines(g,tr("save_error"),x,225,w,1,StudioUi.RED);
        for(var widget:renderables)widget.render(g,mx,my,p);
    }
    @Override public void onClose(){if(!closed){draft.cancel();closed=true;close.run();}}
    @Override public boolean isPauseScreen(){return false;}
}
