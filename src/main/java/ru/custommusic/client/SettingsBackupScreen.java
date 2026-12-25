package ru.custommusic.client;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import ru.custommusic.client.SettingsBackupController.Action;
import ru.custommusic.client.SettingsBackupController.Result;
import ru.custommusic.client.SettingsBackupStore.Slot;

/** Review actual values before a single explicit, local backup or restore action. Never changes world data. */
final class SettingsBackupScreen extends ScalableMenuScreen {
    private static final String[] ROWS={"scale","video","audio","outputs","browsers","texture_width","texture_height"};
    private final Runnable close;
    private SettingsBackupController controller;
    private SettingsBackupLayout layout;
    private ClientSettingsSnapshot current;
    private SettingsBackupStore.ReadResult backup,previous;
    private Result notice;
    private boolean closed;
    SettingsBackupScreen(Runnable close){super(tr("title"));this.close=close;}
    static Component tr(String k,Object...args){return Component.translatable("backup.custommusic."+k,args);}
    @Override protected void init(){
        if(controller==null){
            var folder=minecraft.gameDirectory.toPath().resolve("config/custommusic/settings-backup");
            controller=new SettingsBackupController(new SettingsBackupStore(folder),new NeoForgeClientSettings());
        }
        rebuild(false);
    }
    private Button button(Component label,int x,int y,int w,Runnable action){
        return addRenderableWidget(StudioUi.button(label,b->action.run()).bounds(x,y,w,22).tooltip(Tooltip.create(label)).build());
    }
    private void rebuild(boolean focusCancel){
        fitViewport(SettingsBackupLayout.MIN_WIDTH,SettingsBackupLayout.MIN_HEIGHT);
        layout=SettingsBackupLayout.of(viewport());
        clearWidgets();
        current=controller.current();
        backup=controller.read(Slot.BACKUP);previous=controller.read(Slot.PREVIOUS);
        boolean pending=controller.preview()!=null;
        int x=layout.x(),w=layout.width(),quarter=(w-12)/4;
        button(tr("backup"),x,111,quarter,()->prepare(Action.BACKUP)).active=!pending&&current!=null;
        button(tr("restore"),x+quarter+4,111,quarter,()->prepare(Action.RESTORE)).active=!pending&&current!=null;
        button(tr("undo"),x+2*(quarter+4),111,quarter,()->prepare(Action.UNDO)).active=!pending&&current!=null;
        button(tr("refresh"),x+3*(quarter+4),111,w-3*(quarter+4),()->{notice=null;rebuild(false);}).active=!pending;
        if(pending){
            var ticket=controller.preview();
            button(tr("confirm"),x,layout.confirmY(),(w-4)/2,()->confirm(ticket));
            Button cancel=button(Component.translatable("gui.cancel"),x+(w+4)/2,layout.confirmY(),(w-4)/2,this::cancelPreview);
            // A second Enter on the newly opened preview cancels rather than confirming accidentally.
            if(focusCancel)setFocused(cancel);
        }else{
            Button back=button(Component.translatable("gui.back"),x+(w+4)/2,layout.confirmY(),(w-4)/2,this::onClose);
            if(focusCancel)setFocused(back);
        }
    }
    private void prepare(Action action){notice=controller.prepare(action);rebuild(true);}
    private void confirm(SettingsBackupController.Preview ticket){notice=controller.confirm(ticket);rebuild(true);}
    private void cancelPreview(){controller.cancel();notice=null;rebuild(false);}
    private void lines(GuiGraphics g,Component message,int y,int max,int color){
        var rows=font.split(message,layout.width());
        for(int n=0;n<Math.min(max,rows.size());n++)g.drawString(font,rows.get(n),layout.x(),y+n*font.lineHeight,color,false);
    }
    private void field(GuiGraphics g,Component message,int x,int y,int w,int color){
        g.drawString(font,font.plainSubstrByWidth(message.getString(),w),x,y,color,false);
    }
    private static Component status(SettingsBackupStore.ReadResult file){
        return tr("file_"+file.state().name().toLowerCase(Locale.ROOT));
    }
    @Override protected void renderScaled(GuiGraphics g,int mx,int my,float p){
        int x=layout.x(),w=layout.width();
        g.drawCenteredString(font,title,viewWidth()/2,10,StudioUi.INK);
        lines(g,tr("scope"),28,3,StudioUi.MUTED);
        lines(g,tr("location"),62,2,StudioUi.MUTED);
        field(g,tr("backup_state",status(backup).getString()),x,86,w,StudioUi.INK);
        field(g,tr("previous_state",status(previous).getString()),x,98,w,StudioUi.INK);
        var ticket=controller.preview();
        var before=ticket==null?current:ticket.current();
        var target=ticket==null?null:ticket.target();
        field(g,tr("stored_values"),x,145,layout.labelWidth(),StudioUi.MUTED);
        g.drawCenteredString(font,tr("current"),layout.currentX(),145,StudioUi.MUTED);
        g.drawCenteredString(font,tr("target"),layout.targetX(),145,StudioUi.MUTED);
        int[] old=before==null?null:before.values(),next=target==null?null:target.values();
        for(int i=0;i<ROWS.length;i++){
            int y=layout.row(i);
            if((i&1)==0)g.fill(x-2,y-3,x+w+2,y+12,StudioUi.PANEL);
            field(g,tr(ROWS[i]),x,y,layout.labelWidth(),StudioUi.INK);
            String currentValue=old==null?"—":Integer.toString(old[i])+(i==0?"%":"");
            String targetValue=next==null?"—":Integer.toString(next[i])+(i==0?"%":"");
            g.drawCenteredString(font,currentValue,layout.currentX(),y,StudioUi.INK);
            g.drawCenteredString(font,targetValue,layout.targetX(),y,next!=null&&old[i]!=next[i]?StudioUi.COPPER:StudioUi.MUTED);
        }
        if(ticket!=null){
            Component question=switch(ticket.action()){
                case BACKUP->tr(ticket.overwrite()?"confirm_replace":"confirm_create");
                case RESTORE->tr("confirm_restore");
                case UNDO->tr("confirm_undo");
            };
            lines(g,question,259,4,StudioUi.COPPER);
        }else if(current==null)lines(g,tr("result_unavailable"),259,4,StudioUi.RED);
        else if(notice!=null&&notice!=Result.PREVIEW)
            lines(g,tr("result_"+notice.name().toLowerCase(Locale.ROOT)),259,5,
                notice==Result.BACKED_UP||notice==Result.RESTORED||notice==Result.NO_CHANGE?StudioUi.GREEN:StudioUi.RED);
        for(var widget:renderables)widget.render(g,mx,my,p);
    }
    @Override public void onClose(){
        if(controller!=null&&controller.preview()!=null){cancelPreview();return;}
        if(!closed){closed=true;close.run();}
    }
    @Override public boolean isPauseScreen(){return false;}
}
