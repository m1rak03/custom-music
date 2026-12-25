package ru.custommusic.client;

import ru.custommusic.*;
import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/** Bundled searchable handbook; chapter selection and both paginations are native keyboard controls. */
public final class GuideScreen extends ScalableMenuScreen {
    private record Chapter(String id,String title,String text){}
    private final List<Chapter> chapters=new ArrayList<>();
    private List<Integer> filtered=new ArrayList<>();
    private List<FormattedCharSequence> lines=List.of();
    private final Map<String,AbstractWidget> controls=new LinkedHashMap<>();
    private EditBox search;
    private String query="";
    private int chapter,page,listPage,left,top,bookWidth,bookHeight,toc,bodyX,bodyWidth,rows,pageLines,tocStart;
    private boolean settingsEntry,researchEntry;
    private final Runnable close;
    public GuideScreen(){this(null);}
    public GuideScreen(Runnable close){super(Component.translatable("item.custommusic.guide_book"));this.close=close;}
    @Override public void onClose(){if(close!=null)close.run();else super.onClose();}
    @Override protected void init(){
        String focus=focusKey();
        int cursor=search==null?0:search.getCursorPosition();
        if(search!=null)query=search.getValue();
        fitViewport(320,235);
        if(chapters.isEmpty()){
            String lang=minecraft.options.languageCode.startsWith("ru")?"ru_ru":"en_us";
            try(var in=GuideScreen.class.getResourceAsStream("/assets/custommusic/guide/"+lang+".json")){
                if(in==null)throw new IllegalStateException("Missing handbook");
                var data=JsonParser.parseString(new String(in.readAllBytes(),StandardCharsets.UTF_8)).getAsJsonArray();
                for(var e:data){var j=e.getAsJsonObject();chapters.add(new Chapter(j.has("id")?j.get("id").getAsString():"",j.get("title").getAsString(),j.get("text").getAsString()));}
                if(chapters.isEmpty())throw new IllegalStateException("Empty handbook");
            }catch(Exception ex){chapters.add(new Chapter("",title.getString(),ex.getClass().getSimpleName()));}
        }
        bookWidth=Math.min(650,viewWidth()-12);bookHeight=viewHeight()-18;left=(viewWidth()-bookWidth)/2;top=9;
        toc=Math.min(160,bookWidth/3);bodyX=left+toc+24;bodyWidth=bookWidth-toc-40;
        settingsEntry=close==null&&minecraft.screen==this;
        researchEntry=settingsEntry&&minecraft.player!=null;
        tocStart=researchEntry?100:settingsEntry?80:60;
        rows=Math.max(1,(bookHeight-54-tocStart)/20);
        pageLines=Math.max(1,(bookHeight-87)/font.lineHeight);
        filter(query);layout();
        search=new EditBox(font,left+12,top+29,toc-6,18,Component.translatable("guide.custommusic.search"));
        search.setHint(Component.translatable("guide.custommusic.search"));search.setValue(query);
        search.setCursorPosition(Math.min(cursor,query.length()));
        search.setResponder(q->{query=q;listPage=0;filter(q);rebuild("search");});
        rebuild(focus);
    }
    private String focusKey(){
        for(var row:controls.entrySet())if(row.getValue()==getFocused())return row.getKey();
        return null;
    }
    private void add(String key,AbstractWidget widget){controls.put(key,addRenderableWidget(widget));}
    private Button button(String key,Component label,int x,int y,int w,Runnable callback){
        Button result=StudioUi.button(label,b->callback.run()).bounds(x,y,w,18).build();
        result.setTooltip(Tooltip.create(label));add(key,result);return result;
    }
    private Button pageButton(String key,boolean next,int x,int y,int w,Runnable action){
        Button b=button(key,Component.literal(next?"→":"←"),x,y,w,action);
        var meaning=UiAccessibilityScreen.tr(next?"next":"previous");
        b.setTooltip(Tooltip.create(meaning,meaning));return b;
    }
    private void rebuild(String focus){
        int cursor=search.getCursorPosition();
        clearWidgets();controls.clear();add("search",search);
        if(researchEntry)button("research",ResearchLabels.tr("open"),left+12,top+51,toc-6,this::openResearch);
        if(settingsEntry)button("access",UiAccessibilityScreen.tr("title"),left+12,top+(researchEntry?73:51),toc-6,this::openAccessibility);
        int last=Math.max(0,(filtered.size()-1)/rows);listPage=Math.clamp(listPage,0,last);
        for(int i=0;i<rows&&listPage*rows+i<filtered.size();i++){
            int n=filtered.get(listPage*rows+i);
            var label=chapters.get(n).title;
            var b=new StudioUi.ActionButton(left+12,top+tocStart+i*20,toc-6,18,label,
                ()->selectChapter(n),false,true,()->chapter==n);
            b.setTooltip(Tooltip.create(Component.literal(label)));
            add("chapter:"+n,b);
        }
        pageButton("chapPrev",false,left+12,top+bookHeight-54,35,()->{listPage--;rebuild("chapPrev");}).active=listPage>0;
        pageButton("chapNext",true,left+toc-29,top+bookHeight-54,35,()->{listPage++;rebuild("chapNext");}).active=listPage<last;
        pageButton("bodyPrev",false,bodyX,top+bookHeight-30,38,()->movePage(-1)).active=page>0||chapter>0;
        pageButton("bodyNext",true,left+bookWidth-54,top+bookHeight-30,38,()->movePage(1)).active=(page+1)*pageLines<lines.size()||chapter+1<chapters.size();
        button("done",Component.translatable("gui.done"),left+12,top+bookHeight-30,toc-6,this::onClose);
        var restored=controls.get(focus);
        if(restored!=null&&restored.active){setFocused(restored);if(restored==search)search.setCursorPosition(cursor);}
        else if(focus!=null&&focus.startsWith("chap")&&controls.get("chapter:"+chapter)!=null&&controls.get("chapter:"+chapter).active)setFocused(controls.get("chapter:"+chapter));
        else if(focus!=null&&controls.get("done")!=null)setFocused(controls.get("done"));
    }
    private void movePage(int direction){
        if(direction<0){
            if(page>0)page--;else if(chapter>0){chapter--;layout();page=Math.max(0,(lines.size()-1)/pageLines);}
        }else if((page+1)*pageLines<lines.size())page++;
        else if(chapter+1<chapters.size()){chapter++;page=0;layout();}
        revealChapter();rebuild(direction<0?"bodyPrev":"bodyNext");
    }
    private void openAccessibility(){
        if(settingsEntry&&minecraft.screen==this)minecraft.setScreen(new UiAccessibilityScreen(()->minecraft.setScreen(this),minecraft::setScreen));
    }
    private void openResearch(){
        if(researchEntry&&minecraft.screen==this&&minecraft.player!=null)minecraft.setScreen(new ResearchTreeScreen(this,minecraft.player.containerMenu,-1,null));
    }
    private void filter(String q){
        String needle=q.toLowerCase(Locale.ROOT);filtered=new ArrayList<>();
        for(int i=0;i<chapters.size();i++){var c=chapters.get(i);if((c.title+" "+c.text).toLowerCase(Locale.ROOT).contains(needle))filtered.add(i);}
    }
    private void layout(){
        chapter=Math.clamp(chapter,0,chapters.size()-1);
        lines=font.split(Component.literal(chapters.get(chapter).text),Math.max(20,bodyWidth));
        page=Math.clamp(page,0,Math.max(0,(lines.size()-1)/Math.max(1,pageLines)));
    }
    private void revealChapter(){int at=filtered.indexOf(chapter);if(at>=0)listPage=at/Math.max(1,rows);}
    public void openComputer(){for(int i=0;i<chapters.size();i++)if("computer".equals(chapters.get(i).id())){selectChapter(i);return;}}
    public int chapterCount(){return chapters.size();}
    public void selectChapter(int index){
        if(chapters.isEmpty())return;
        chapter=Math.clamp(index,0,chapters.size()-1);page=0;layout();revealChapter();rebuild("chapter:"+chapter);
    }
    @Override public boolean mouseScrolled(double x,double y,double h,double v){
        if(v!=0)movePage(v>0?-1:1);return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(settingsEntry&&key==GLFW.GLFW_KEY_F10&&(mods&GLFW.GLFW_MOD_CONTROL)!=0){openAccessibility();return true;}
        if(key==GLFW.GLFW_KEY_PAGE_UP||key==GLFW.GLFW_KEY_PAGE_DOWN){movePage(key==GLFW.GLFW_KEY_PAGE_UP?-1:1);return true;}
        return super.keyPressed(key,scan,mods);
    }
    @Override protected void renderScaled(GuiGraphics g,int mx,int my,float p){
        g.fill(left,top,left+bookWidth,top+bookHeight,0xff553927);g.fill(left+6,top+6,left+bookWidth-6,top+bookHeight-6,0xffe2d3ac);
        g.fill(left+toc+14,top+10,left+toc+16,top+bookHeight-10,0xff927750);
        g.renderItem(new net.minecraft.world.item.ItemStack(CustomMusic.GUIDE_BOOK.get()),left+12,top+9);
        g.drawString(font,font.plainSubstrByWidth(title.getString(),toc-22),left+32,top+13,0xff513523,false);
        g.drawString(font,font.plainSubstrByWidth(chapters.get(chapter).title,bodyWidth),bodyX,top+16,0xff3e2c20,false);
        for(int i=0;i<pageLines&&page*pageLines+i<lines.size();i++)g.drawString(font,lines.get(page*pageLines+i),bodyX,top+40+i*font.lineHeight,0xff44372a,false);
        g.drawCenteredString(font,(page+1)+" / "+Math.max(1,(lines.size()+pageLines-1)/pageLines),bodyX+bodyWidth/2,top+bookHeight-25,0xff55422b);
        for(var widget:renderables)widget.render(g,mx,my,p);
    }
    @Override public boolean isPauseScreen(){return false;}
}
