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

/** Bundled, searchable, paginated handbook. No browser or network is needed. */
public final class GuideScreen extends Screen {
 private record Chapter(String id,String title,String text){}
 private final List<Chapter> chapters=new ArrayList<>();private List<Integer> filtered=new ArrayList<>();private List<FormattedCharSequence> lines=List.of();
 private EditBox search;private String query="";private int chapter,page,listPage,left,top,bookWidth,bookHeight,bodyX,bodyWidth,rows,pageLines,tocStart,compactResearchWidth;
 private final Runnable close;public GuideScreen(){this(null);}public GuideScreen(Runnable close){super(Component.translatable("item.custommusic.guide_book"));this.close=close;}public void onClose(){if(close!=null)close.run();else super.onClose();}
 protected void init(){
  if(search!=null)query=search.getValue();
  if(chapters.isEmpty()){String lang=minecraft.options.languageCode.startsWith("ru")?"ru_ru":"en_us";try(var in=GuideScreen.class.getResourceAsStream("/assets/custommusic/guide/"+lang+".json")){if(in==null)throw new IllegalStateException("Missing handbook");var data=JsonParser.parseString(new String(in.readAllBytes(),StandardCharsets.UTF_8)).getAsJsonArray();for(var e:data){var j=e.getAsJsonObject();chapters.add(new Chapter(j.has("id")?j.get("id").getAsString():"",j.get("title").getAsString(),j.get("text").getAsString()));}}catch(Exception ex){chapters.add(new Chapter("",title.getString(),ex.getClass().getSimpleName()));}}
  bookWidth=Math.min(650,width-12);bookHeight=height-18;left=(width-bookWidth)/2;top=9;int toc=Math.min(160,bookWidth/3);bodyX=left+toc+24;bodyWidth=bookWidth-toc-40;boolean researchEntry=close==null&&minecraft.screen==this&&minecraft.player!=null;boolean compactResearch=researchEntry&&bookHeight<174;compactResearchWidth=compactResearch?Math.max(28,Math.min(86,bodyWidth)):0;tocStart=researchEntry&&!compactResearch?80:60;rows=Math.max(1,(bookHeight-(tocStart+59))/20);pageLines=Math.max(1,(bookHeight-87)/font.lineHeight);
  search=addRenderableWidget(new EditBox(font,left+12,top+29,toc-6,18,Component.translatable("guide.custommusic.search")));search.setHint(Component.translatable("guide.custommusic.search"));search.setValue(query);search.setResponder(q->{query=q;listPage=0;filter(q);});filter(query);listPage=Math.clamp(listPage,0,Math.max(0,(filtered.size()-1)/rows));
  if(researchEntry){var b=addRenderableWidget(new StudioUi.ActionButton(compactResearch?bodyX+bodyWidth-compactResearchWidth:left+12,compactResearch?top+9:top+51,compactResearch?compactResearchWidth:toc-6,18,ResearchLabels.tr("open"),this::openResearch));b.setTooltip(Tooltip.create(ResearchLabels.tr("title")));}
  addRenderableWidget(StudioUi.button(Component.literal("<").copy(),b->{listPage=Math.max(0,listPage-1);}).bounds(left+12,top+bookHeight-54,35,18).build());addRenderableWidget(StudioUi.button(Component.literal(">"),b->{if((listPage+1)*rows<filtered.size())listPage++;}).bounds(left+toc-29,top+bookHeight-54,35,18).build());
  addRenderableWidget(StudioUi.button(Component.literal("←"),b->{if(page>0)page--;else if(chapter>0){chapter--;layout();page=Math.max(0,(lines.size()-1)/pageLines);}}).bounds(bodyX,top+bookHeight-30,38,18).build());addRenderableWidget(StudioUi.button(Component.literal("→"),b->{if((page+1)*pageLines<lines.size())page++;else if(chapter+1<chapters.size()){chapter++;page=0;layout();}}).bounds(left+bookWidth-54,top+bookHeight-30,38,18).build());
  addRenderableWidget(StudioUi.button(Component.translatable("gui.done"),b->onClose()).bounds(left+12,top+bookHeight-30,toc-6,18).build());layout();
 }
 private void openResearch(){if(close==null&&minecraft.screen==this&&minecraft.player!=null)minecraft.setScreen(new ResearchTreeScreen(this,minecraft.player.containerMenu,-1,null));}
 private void filter(String q){String needle=q.toLowerCase(Locale.ROOT);filtered=new ArrayList<>();for(int i=0;i<chapters.size();i++){var c=chapters.get(i);if((c.title+" "+c.text).toLowerCase(Locale.ROOT).contains(needle))filtered.add(i);}}
 private void layout(){chapter=Math.clamp(chapter,0,chapters.size()-1);lines=font.split(Component.literal(chapters.get(chapter).text),Math.max(20,bodyWidth));page=Math.clamp(page,0,Math.max(0,(lines.size()-1)/Math.max(1,pageLines)));}
 public void openComputer(){
  for(int i=0;i<chapters.size();i++)if("computer".equals(chapters.get(i).id())){
   selectChapter(i);
   return;
  }
 }
 public int chapterCount(){return chapters.size();}
 public void selectChapter(int index){chapter=Math.clamp(index,0,chapters.size()-1);page=0;layout();int at=filtered.indexOf(chapter);if(at>=0)listPage=at/Math.max(1,rows);}
 public boolean mouseClicked(double x,double y,int b){int toc=Math.min(160,bookWidth/3);if(b==0&&x>=left+12&&x<=left+toc+6&&y>=top+tocStart&&y<top+tocStart+rows*20){int at=listPage*rows+(int)(y-top-tocStart)/20;if(at<filtered.size()){selectChapter(filtered.get(at));return true;}}return super.mouseClicked(x,y,b);}
 public boolean mouseScrolled(double x,double y,double h,double v){if(v>0&&page>0)page--;else if(v<0&&(page+1)*pageLines<lines.size())page++;return true;}
 public void render(GuiGraphics g,int mx,int my,float p){StudioUi.background(g,width,height);g.fill(left,top,left+bookWidth,top+bookHeight,0xff553927);g.fill(left+6,top+6,left+bookWidth-6,top+bookHeight-6,0xffe2d3ac);int toc=Math.min(160,bookWidth/3);g.fill(left+toc+14,top+10,left+toc+16,top+bookHeight-10,0xff927750);g.renderItem(new net.minecraft.world.item.ItemStack(CustomMusic.GUIDE_BOOK.get()),left+12,top+9);g.drawString(font,font.plainSubstrByWidth(title.getString(),toc-22),left+32,top+13,0xff513523,false);for(int i=0;i<rows&&listPage*rows+i<filtered.size();i++){int n=filtered.get(listPage*rows+i),y=top+tocStart+i*20;if(n==chapter)g.fill(left+10,y-2,left+toc+8,y+15,0xffc7b58b);g.drawString(font,font.plainSubstrByWidth(chapters.get(n).title,toc-14),left+14,y+2,0xff493523,false);}g.drawString(font,font.plainSubstrByWidth(chapters.get(chapter).title,Math.max(1,bodyWidth-compactResearchWidth-(compactResearchWidth>0?4:0))),bodyX,top+16,0xff3e2c20,false);for(int i=0;i<pageLines&&page*pageLines+i<lines.size();i++)g.drawString(font,lines.get(page*pageLines+i),bodyX,top+40+i*font.lineHeight,0xff44372a,false);g.drawCenteredString(font,Component.literal((page+1)+" / "+Math.max(1,(lines.size()+pageLines-1)/pageLines)),bodyX+bodyWidth/2,top+bookHeight-25,0xff55422b);for(var widget:renderables)widget.render(g,mx,my,p);}
 public boolean isPauseScreen(){return false;}
}
