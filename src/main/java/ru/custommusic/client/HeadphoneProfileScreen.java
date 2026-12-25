package ru.custommusic.client;

import java.io.IOException;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Save/apply settings only; no playback, file chooser, headset pairing or server actions. */
final class HeadphoneProfileScreen extends ScalableMenuScreen {
    enum Action { NONE, REPLACE, DELETE }
    private final Screen parent;
    private final HeadphoneSleepTimer.Scope expected;
    private HeadphoneProfiles book;
    private EditBox name;
    private Button prev,next,create,apply,replace,delete;
    private int row;
    private Action pending=Action.NONE;
    private String message="";
    HeadphoneProfileScreen(Screen parent){
        super(tr("title"));this.parent=parent;expected=HeadphonesClient.scope();
    }
    static Component tr(String k,Object... args){return Component.translatable("soundprofile.custommusic."+k,args);}
    private boolean current(){return expected!=null&&expected.equals(HeadphonesClient.scope());}
    private List<HeadphoneProfiles.Entry> rows(){return book==null?List.of():book.rows();}
    private HeadphoneProfiles.Entry selected(){return row>=0&&row<rows().size()?rows().get(row):null;}
    private int w(){return Math.min(320,viewWidth()-16);}
    private int y(){return Math.max(24,(viewHeight()-132)/2);}
    private Button button(Component label,int x,int y,int w,Runnable action){return addRenderableWidget(StudioUi.button(label,b->{if(current())action.run();}).bounds(x,y,w,18).build());}
    @Override protected void init(){fitViewport(336,190);
        book=current()?HeadphonesClient.profiles():null;
        int w=w(),x=(viewWidth()-w)/2,y=y(),half=(w-4)/2,third=(w-8)/3;
        String text=name==null?"":name.getValue();
        name=addRenderableWidget(new EditBox(font,x,y+17,w-half-4,18,tr("name")));
        name.setMaxLength(64);name.setHint(tr("name"));name.setValue(text);
        create=button(Component.translatable("groups.custommusic.create"),x+w-half,y+17,half,this::saveNew);
        prev=button(Component.literal("◀"),x,y+42,24,()->move(-1));
        next=button(Component.literal("▶"),x+w-24,y+42,24,()->move(1));
        apply=button(Component.translatable("browser.net.apply"),x,y+66,third,this::apply);
        replace=button(tr("replace"),x+third+4,y+66,third,()->confirm(Action.REPLACE));
        delete=button(Component.translatable("groups.custommusic.delete"),x+2*(third+4),y+66,w-2*(third+4),()->confirm(Action.DELETE));
        button(Component.translatable("gui.back"),x,y+111,w,this::onClose);
        update();
    }
    private void update() {
        boolean ok=current()&&book!=null&&book.writable(),any=selected()!=null;
        boolean choosing=pending==Action.NONE;
        String key=HeadphoneProfiles.cleanName(name.getValue());
        create.active=ok&&choosing&&rows().size()<HeadphoneProfiles.LIMIT&&!key.isEmpty()&&rows().stream().noneMatch(e->e.name().equalsIgnoreCase(key));
        prev.active=choosing&&row>0;next.active=choosing&&row+1<rows().size();apply.active=ok&&choosing&&any;
        replace.active=ok&&any;delete.active=ok&&any;
        replace.setMessage(choosing?tr("replace"):Component.translatable("groups.custommusic.confirm"));
        delete.setMessage(Component.translatable(choosing?"groups.custommusic.delete":"gui.cancel"));
    }
    private void move(int delta){row=Math.clamp(row+delta,0,Math.max(0,rows().size()-1));message="";}
    private void saveNew(){try{book.save(name.getValue(),HeadphonesClient.volume,HeadphonesClient.bass,false);row=rows().size()-1;name.setValue("");message="ok";}catch(IOException ex){message="error";}update();}
    private void apply(){if(selected()==null)return;try{var e=book.select(selected().name());HeadphonesClient.applyProfile(e);message="ok";}catch(IOException ex){message="error";}update();}
    private void confirm(Action action){
        if(selected()==null)return;
        if(pending==Action.NONE){pending=action;message="";update();return;}
        if(action==Action.DELETE){pending=Action.NONE;update();return;}
        try{
            if(pending==Action.REPLACE)book.save(selected().name(),HeadphonesClient.volume,HeadphonesClient.bass,true);
            else{book.delete(selected().name());move(0);}
            message="ok";
        }catch(IOException ex){message="error";}
        pending=Action.NONE;update();
    }
    @Override public void tick(){if(!current()){minecraft.setScreen(null);return;}update();}
    private void centered(GuiGraphics g,String text,int y,int maxWidth,int color){g.drawCenteredString(font,Component.literal(font.plainSubstrByWidth(text,maxWidth)),viewWidth()/2,y,color);}
    @Override protected void renderScaled(GuiGraphics g,int mx,int my,float pt){
        StudioUi.background(g,viewWidth(),viewHeight());int y=y(),w=w();
        centered(g,title.getString(),6,w,StudioUi.INK);
        centered(g,tr("current",HeadphonesClient.volume,HeadphonesClient.bass).getString(),y+2,w,StudioUi.MUTED);
        var e=selected();
        centered(g,e==null?tr("empty").getString():(row+1)+"/"+rows().size()+"  "+e.name()+" · "+e.volume()+"% · "+e.bass()+" dB",y+47,w-56,StudioUi.INK);
        String info=book==null||!book.writable()||message.equals("error")?tr("error").getString():pending!=Action.NONE?tr(pending==Action.DELETE?"confirm_delete":"confirm_replace").getString():message.equals("ok")?Component.translatable("groups.custommusic.ok").getString():"";
        centered(g,info,y+93,w,StudioUi.GREEN);
        update(); for(var widget:renderables)widget.render(g,mx,my,pt);
    }
    @Override public void onClose(){if(pending!=Action.NONE&&current()){pending=Action.NONE;update();}else minecraft.setScreen(current()?parent:null);}
    @Override public boolean isPauseScreen(){return false;}
}
