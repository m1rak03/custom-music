package ru.custommusic.client;
import java.util.*;
import net.minecraft.client.Minecraft;import net.minecraft.client.gui.GuiGraphics;import net.minecraft.client.gui.components.*;import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;import net.minecraft.world.entity.player.*;
import ru.custommusic.*;import ru.custommusic.StructureLocatorNetwork.*;import static ru.custommusic.StructureLocatorNetwork.ROWS;
/** Paged server catalogue; opaque per-menu session, no world/chunk lookup on the client. */
public final class StructureLocatorScreen extends ScalableControlMenuScreen<StructureLocatorMenu>{
 private EditBox search;private Reply state;private String dim="",query="";private int dimPage,page,ticks,due=-1,sentAt;private long seq;private boolean waiting,wasInit;private Op pending;
 public StructureLocatorScreen(StructureLocatorMenu m,Inventory inv,Component title){super(m,inv,title);}
 private static Component tr(String k,Object...v){return Component.translatable("locator.custommusic."+k,v);}
 public static void receive(Player who,Reply r){var mc=Minecraft.getInstance();if(mc.player==who&&mc.screen instanceof StructureLocatorScreen s&&who.containerMenu==s.menu)s.accept(r);}
 private void accept(Reply r){if(r.menu()!=menu.containerId||!r.token().equals(menu.token)||r.seq()!=seq)return;
  state=r;dim=r.dim();dimPage=r.dimPage();page=r.page();waiting=false;rebuild();}
 private void send(Op op,String key){if(minecraft==null||minecraft.player==null||minecraft.player.containerMenu!=menu)return;
  seq++;sentAt=ticks;waiting=true;pending=op;due=-1;
  StructureLocatorNetwork.send(new Request(menu.containerId,menu.token,seq,op,dim,query,dimPage,page,key));rebuild();}
 @Override protected void init(){var v=UiViewport.fit(width,height,300,252,ru.custommusic.ClientUiConfig.scale());imageWidth=Math.max(300,Math.min(410,v.width()-8));imageHeight=Math.max(240,Math.min(252,v.height()-6));super.init();rebuild();if(!wasInit){wasInit=true;send(Op.BROWSE,"");}}
 private int rowH(){return Math.clamp((imageHeight-128)/ROWS,12,22);}
 private Button button(Component text,int x,int y,int w,int h,boolean enabled,Runnable run){var b=StudioUi.button(text,v->run.run()).bounds(leftPos+x,topPos+y,w,h).tooltip(Tooltip.create(text)).build();b.active=enabled;return addRenderableWidget(b);}
 private void rebuild(){
  boolean focused=search!=null&&getFocused()==search;int cursor=search==null?query.length():search.getCursorPosition();
  clearWidgets();int w=imageWidth,h=imageHeight;boolean live=state!=null&&!waiting&&due<0;boolean busy=state!=null&&state.status()==Status.SCANNING;
  button(Component.literal("×"),w-23,3,18,15,true,this::onClose);
  button(Component.literal("‹"),6,22,18,17,live&&dimPage>0,()->{dimPage--;send(Op.BROWSE,"");});
  int tab=(w-58)/3;
  if(state!=null){for(int i=0;i<state.dims().size();i++){String k=state.dims().get(i);var name=StructureLocatorService.dimName(k);var b=button(Component.literal((dim.equals(k)?"● ":"")+font.plainSubstrByWidth(name.getString(),tab-13)),26+tab*i,22,tab-2,17,live&&!k.equals(dim),()->{dim=k;page=0;send(Op.BROWSE,"");});b.setTooltip(Tooltip.create(Component.literal(name.getString()+" · "+k)));}}
  button(Component.literal("›"),w-24,22,18,17,live&&dimPage+1<state.dimPages(),()->{dimPage++;send(Op.BROWSE,"");});
  search=addRenderableWidget(new EditBox(font,leftPos+8,topPos+44,w-16,16,tr("filter")));search.setMaxLength(64);search.setHint(tr("filter"));search.setValue(query);
  if(focused){setFocused(search);search.setCursorPosition(Math.min(query.length(),cursor));}
  search.setResponder(v->{query=v;page=0;due=ticks+6;});
  int y=66,rh=rowH();if(state!=null)for(int i=0;i<state.rows().size();i++){String k=state.rows().get(i);
   var row=button(Component.literal(font.plainSubstrByWidth(k,w-26)),7,y+i*rh,w-14,rh-1,live&&!busy,()->{if(due<0&&!waiting)send(Op.SCAN,k);});row.setTooltip(Tooltip.create(Component.literal(k)));}
  int py=y+rh*ROWS+2;
  button(Component.literal("‹"),7,py,22,16,live&&!busy&&page>0,()->{page--;send(Op.BROWSE,"");});
  button(Component.literal("›"),70,py,22,16,live&&!busy&&page+1<state.pages(),()->{page++;send(Op.BROWSE,"");});
  button(tr("clear"),w-122,py,115,16,live&&(state.target()!=null||busy),()->send(Op.CLEAR,""));
 }
 @Override protected void containerTick(){super.containerTick();ticks++;if(due>=0&&ticks>=due)send(Op.BROWSE,"");else if(waiting&&LocatorScan.replyExpired(pending==Op.BROWSE,ticks-sentAt))send(Op.BROWSE,"");}
 @Override public boolean keyPressed(int key,int scan,int mods){if(search!=null&&search.isFocused()&&key!=org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE&&search.keyPressed(key,scan,mods))return true;if(search!=null&&search.isFocused()&&minecraft.options.keyInventory.matches(key,scan))return true;return super.keyPressed(key,scan,mods);}
 @Override protected void renderBg(GuiGraphics g,float delta,int x,int y){
  StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
  StudioUi.panel(g,leftPos+4,topPos+20,imageWidth-8,42);
  int footer=68+rowH()*ROWS;
  StudioUi.panel(g,leftPos+4,topPos+64,imageWidth-8,footer-64);
  StudioUi.panel(g,leftPos+4,topPos+footer,imageWidth-8,imageHeight-footer-4);
 }
 @Override protected void renderLabels(GuiGraphics g,int mx,int my){
  StudioUi.label(g,font,title,8,6,imageWidth-40,StudioUi.INK);
  if(state==null)return;int py=68+rowH()*ROWS;
  StudioUi.centeredLabel(g,font,Component.literal((page+1)+"/"+state.pages()),49,py+4,38,StudioUi.MUTED);
  String key=switch(state.status()){case SCANNING->"scanning";case WAIT->"wait";case MISS->"miss";default->null;};
  if(key==null&&state.rows().isEmpty())key="empty";int y=py+20;
  if(key!=null){var mark=tr(key);StudioUi.label(g,font,mark,8,y,imageWidth-16,StudioUi.COPPER);y+=11;}
  var t=state.target();if(t==null)return;var pos=t.pos();String prefix;
  if(minecraft.player.level().dimension().location().toString().equals(t.dim())){
   double dx=pos.getX()+.5-minecraft.player.getX(),dz=pos.getZ()+.5-minecraft.player.getZ();
   prefix=LocatorScan.arrow(dx,dz,minecraft.player.getYRot())+" "+Math.round(Math.hypot(dx,dz))+" m";
  }else prefix=tr("travel",StructureLocatorService.dimName(t.dim())).getString();
  if(state.status()==Status.MISS||state.status()==Status.WAIT||state.status()==Status.SCANNING)return; // do not present a previous waypoint as a result of a new scan
  StudioUi.label(g,font,Component.literal(prefix+" · XYZ "+pos.getX()+" "+pos.getY()+" "+pos.getZ()),8,y,imageWidth-16,StudioUi.GREEN);
  if(y+18<imageHeight)StudioUi.label(g,font,Component.literal(t.structure()),8,y+10,imageWidth-16,StudioUi.MUTED);
 }
}
