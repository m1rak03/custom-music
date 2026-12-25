package ru.custommusic.client;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;
import ru.custommusic.UnifiedMediaSearch.*;

/** Local timestamp labels on one freshly authorized video, with no decoder access or playback command. */
final class VideoBookmarkPanel extends PrivateMediaOverlay{
    private static final long FRESH=8_000_000_000L,RATE=300_000_000L;
    private static final int ROWS=8;
    private final Ref video;
    private PersonalMediaCollections profile;private Row row;private UUID selected;private long pending,sent,received;
    private boolean initialized,queued,hasSent;private int page;
    private EditBox label,time;private Button create,delete,copy,previous,next;
    private final Button[] marks=new Button[ROWS];
    private Component status;
    VideoBookmarkPanel(ComputerScreen d,ComputerMenu m,ComputerEntity c,Ref video){super(tr("title"),d,m,c);if(video.kind()!=Kind.VIDEO)throw new IllegalArgumentException("Video only");this.video=video;}
    private static Component tr(String k,Object... args){return Component.translatable("videobookmark.custommusic."+k,args);}
    private static Component g(String k){return Component.translatable("groups.custommusic."+k);}
    private boolean allowed(){return current()&&row!=null&&System.nanoTime()-received<FRESH;}
    private boolean editable(){return allowed()&&row.durationMs()>0&&profile!=null&&MediaCollectionProfile.current()==profile;}
    private List<PersonalMediaCollections.Bookmark> entries(){return editable()?profile.bookmarks(video,row.durationMs()):List.of();}
    private PersonalMediaCollections.Bookmark chosen(){return entries().stream().filter(v->v.id().equals(selected)).findFirst().orElse(null);}
    private void clear(){row=null;selected=null;pending=0;page=0;}
    private void request(){if(!current()||pending!=0)return;clear();queued=true;status=g("loading");refresh();}
    private void dispatch(){
        long now=System.nanoTime();if(!queued||!current()||hasSent&&now-sent<RATE)return;
        long nonce=MediaSearchScreen.nextRequestNonce(now);if(nonce==0)return;queued=false;pending=nonce;sent=now;hasSent=true;
        try{UnifiedMediaSearchNetwork.send(new UnifiedMediaSearchNetwork.Request(menu.pos,device,menu.containerId,pending,0,new Query("",List.of(video),Kind.VIDEO)));}
        catch(RuntimeException invalid){clear();status=g("timeout");}
    }
    void accept(UnifiedMediaSearchNetwork.Result r){
        if(!current()||pending==0||r.nonce()!=pending||!r.device().equals(device)||!r.pos().equals(menu.pos)||r.menuId()!=menu.containerId)return;
        boolean timely=System.nanoTime()-sent<FRESH;clear();
        if(!timely||!r.available()||r.page().rows().size()!=1||!r.page().rows().getFirst().ref().equals(video)){status=tr("unavailable");refresh();return;}
        row=r.page().rows().getFirst();received=System.nanoTime();status=row.durationMs()==0?tr("unknown"):null;refresh();
    }
    private void save(){
        if(!editable())return;long ms=VideoBookmarkTime.parse(time.getValue());
        UUID id=profile.createBookmark(video,label.getValue(),ms,row.durationMs());
        if(id==null){status=tr("invalid");return;}
        selected=id;var all=entries();for(int i=0;i<all.size();i++)if(id.equals(all.get(i).id()))page=i/ROWS;
        status=profile.save()?g("ok"):Component.translatable("collections.custommusic.save_failed");refresh();
    }
    private void delete(){
        if(!editable()||chosen()==null)return;
        if(profile.deleteBookmark(video,selected)){selected=null;status=profile.save()?g("ok"):Component.translatable("collections.custommusic.save_failed");}
        page=Math.min(page,Math.max(0,(entries().size()-1)/ROWS));refresh();
    }
    private void copy(){
        var mark=chosen();if(mark!=null&&editable())minecraft.keyboardHandler.setClipboard(VideoBookmarkTime.format(mark.positionMs()));
    }
    @Override protected void init(){
        fit(520,330);String n=label==null?"":label.getValue(),t=time==null?"":time.getValue();
        button(g("refresh"),w-105,9,95,this::request);
        for(int i=0;i<ROWS;i++){int at=i;marks[i]=button(Component.empty(),10,56+17*i,w-20,()->{var entries=entries();int pos=page*ROWS+at;if(pos<entries.size())selected=entries.get(pos).id();refresh();});marks[i].setHeight(16);}
        previous=button(Component.literal("‹"),10,195,36,()->{page=Math.max(0,page-1);refresh();});
        next=button(Component.literal("›"),w-46,195,36,()->{if((page+1)*ROWS<entries().size())page++;refresh();});
        label=field(tr("label"),10,225,w-244,64,n);time=field(tr("time"),w-224,225,100,20,t);
        create=button(g("create"),w-114,225,104,this::save);
        copy=button(tr("copy"),10,250,(w-30)/2,this::copy);
        delete=button(g("delete"),15+(w-30)/2,250,(w-30)/2,this::delete);
        button(Component.translatable("gui.back"),w-104,h-28,94,this::onClose);
        if(!initialized){initialized=true;profile=MediaCollectionProfile.current();request();}
        refresh();
    }
    @Override public void tick(){
        if(!current()){onClose();return;}var next=MediaCollectionProfile.current();if(next!=profile){profile=next;clear();request();}
        long now=System.nanoTime();if(pending!=0&&now-sent>=FRESH){clear();status=g("timeout");}
        if(row!=null&&now-received>=FRESH)request();
        dispatch();refresh();
    }
    private void refresh(){
        if(create==null)return;var list=entries();boolean edit=editable();
        create.active=edit;delete.active=copy.active=edit&&chosen()!=null;
        previous.active=edit&&page>0;next.active=edit&&(page+1)*ROWS<list.size();
        for(int i=0;i<marks.length;i++){int pos=page*ROWS+i;boolean visible=edit&&pos<list.size();marks[i].active=marks[i].visible=visible;
            if(visible){var mark=list.get(pos);String text=(mark.id().equals(selected)?"● ":"")+VideoBookmarkTime.format(mark.positionMs())+" · "+mark.label();marks[i].setMessage(Component.literal(text));marks[i].setTooltip(Tooltip.create(Component.literal(mark.label())));}}
    }
    private void readout(GuiGraphics g,MediaReadoutTips tips,Component c,int x,int y,int width,int color){StudioUi.label(g,font,c,x,y,width,color);tips.line(c,x,y,width);}
    @Override public void render(GuiGraphics g2,int mx,int my,float dt){
        refresh();int lx=(int)(mx/scale),ly=(int)(my/scale);var tips=new MediaReadoutTips(font,lx,ly);
        StudioUi.background(g2,width,height);g2.pose().pushPose();try{
            g2.pose().scale(scale,scale,1);StudioUi.frame(g2,4,5,w-8,h-10);
            StudioUi.panel(g2,6,25,w-12,28);StudioUi.panel(g2,6,54,w-12,138);StudioUi.panel(g2,6,222,w-12,49);
            readout(g2,tips,title,10,14,w-122,StudioUi.INK);
            if(allowed()){readout(g2,tips,Component.literal(row.title()),10,28,w-20,StudioUi.INK);
                readout(g2,tips,row.durationMs()>0?tr("duration",VideoBookmarkTime.format(row.durationMs())):tr("unknown"),10,42,w-20,StudioUi.MUTED);}
            if(editable())readout(g2,tips,tr("count",entries().size()),50,200,w-100,StudioUi.MUTED);
            readout(g2,tips,status!=null?status:profile==null?Component.translatable("collections.custommusic.profile_unavailable"):tr("hint"),10,h-23,w-122,StudioUi.COPPER);
            paintWidgets(g2,mx,my,dt);
        }finally{g2.pose().popPose();}
        if(!tips.render(g2,mx,my))StudioUi.renderClippedTooltip(g2,font,children(),lx,ly,mx,my,scale);
    }
}
