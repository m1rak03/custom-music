package ru.custommusic.client;
import ru.custommusic.*;import net.minecraft.core.BlockPos;import net.minecraft.client.gui.*;import net.minecraft.client.gui.screens.Screen;import net.minecraft.client.gui.components.*;import net.minecraft.network.chat.Component;import com.mojang.blaze3d.systems.RenderSystem;import com.mojang.blaze3d.vertex.*;import net.minecraft.client.renderer.GameRenderer;
public final class WebControlScreen extends Screen {
 private BrowserNetworkScreen network;private MediaQualityScreen quality;private MediaQualityOptions.Toolbar toolbar;private float networkScale=1;private UiViewport ui=UiViewport.fit(360,270,360,270,100);private int uiW(){return ui.width();}private int uiH(){return ui.height();}private Button networkButton,qualityButton;private final BlockPos target;private final Runnable close;private EditBox address;private boolean initial;private long lastMove;private int vx,vy,vw,vh;private final java.util.Set<Integer> held=new java.util.HashSet<>(),pressedPointer=new java.util.HashSet<>();private double pointerX,pointerY;
 public WebControlScreen(BlockPos target,Runnable close){super(Component.translatable("webwall.custommusic.title"));this.target=target.immutable();this.close=close;}
 // A canceled init or rebuild has no live address widget. An old reference
 // may survive a canceled resize, so check the current children as well.
 private boolean hasControls(){return address!=null&&children().contains(address);}
 private WebDisplayEntity wall(){return minecraft.level!=null&&minecraft.level.hasChunkAt(target)&&minecraft.level.getBlockEntity(target) instanceof WebDisplayEntity e&&e.valid?e:null;}
 protected void init(){
  ui=UiViewport.fit(width,height,360,270,ClientUiConfig.scale());
  address=addRenderableWidget(new EditBox(font,8,32,Math.max(70,uiW()-80),18,Component.translatable("browser.custommusic.address")));address.setMaxLength(2048);address.setBordered(false);address.setTextColor(StudioUi.INK);
  var e=wall();if(e!=null)address.setValue(e.url);
  addRenderableWidget(StudioUi.button(Component.literal("→"),b->navigate()).bounds(uiW()-67,31,28,20).build());
  addRenderableWidget(StudioUi.button(Component.literal("×"),b->onClose()).bounds(uiW()-35,31,27,20).build());
  int x=8;for(int action:new int[]{WebWallNetwork.BACK,WebWallNetwork.FORWARD,WebWallNetwork.RELOAD,WebWallNetwork.HOME}){
   int command=action;String label=action==6?"←":action==7?"→":action==8?"↻":"Google";
   addRenderableWidget(StudioUi.button(Component.literal(label),b->send(command,0,0,0,0,0,0,"")).bounds(x,6,action==9?62:26,20).build());x+=action==9?66:30;
  }
  toolbar=MediaQualityOptions.Toolbar.fit(uiW(),x);
  Component networkTitle=Component.translatable("browser.net.title"),qualityTitle=MediaQualityScreen.tr("open");
  networkButton=addRenderableWidget(StudioUi.button(networkTitle,b->openNetwork()).tooltip(Tooltip.create(networkTitle)).bounds(toolbar.networkX(),toolbar.y(),toolbar.networkWidth(),20).build());
  qualityButton=addRenderableWidget(StudioUi.button(qualityTitle,b->openQuality()).tooltip(Tooltip.create(qualityTitle)).bounds(toolbar.qualityX(),toolbar.y(),toolbar.qualityWidth(),20).build());
  networkButton.active=e!=null&&WebWallClient.browser(e.surface)!=null;qualityButton.active=e!=null&&WebWallClient.canAdjustQuality(e.surface);
  layout();if(network!=null)initNetwork();if(quality!=null)quality.init(minecraft,width,height);
 }
 private MediaQualityOptions.Context qualityContext(){
  var e=wall();return new MediaQualityOptions.Context(minecraft.level,minecraft.getConnection(),minecraft.player,
   minecraft.player==null?null:minecraft.player.containerMenu,minecraft.screen,e,e==null?null:e.surface);
 }
 private void releaseHeld(){for(int key:held)send(WebWallNetwork.INPUT,5,0,0,key,0,0,"");held.clear();for(int button:pressedPointer)pointer(2,pointerX,pointerY,button,0,0);pressedPointer.clear();}
 private void openQuality(){
  var e=wall();if(quality!=null||network!=null||e==null||!WebWallClient.canAdjustQuality(e.surface))return;
  var origin=qualityContext();if(!origin.matches(origin))return;
  String draft=address.getValue();boolean hadDraft=!draft.equals(e.url);releaseHeld();
  quality=new MediaQualityScreen(()->quality!=null&&origin.matches(qualityContext()),
   ()->WebWallClient.canAdjustQuality(origin.surface()),()->WebWallClient.effectiveQuality(origin.surface()),()->WebWallClient.localTraffic(origin.surface()),()->{
    if(quality!=null){quality.removed();quality=null;}
    if(origin.matches(qualityContext())&&hadDraft){address.setValue(draft);setFocused(address);address.setFocused(true);}
    else if(qualityButton!=null&&qualityButton.active)setFocused(qualityButton);
   });
  quality.init(minecraft,width,height);
 }
 private void initNetwork(){var v=UiViewport.fit(width,height,360,364,ClientUiConfig.scale());networkScale=v.scale();network.init(minecraft,v.width(),v.height());}
 private void openNetwork(){var e=wall();if(e==null||quality!=null||WebWallClient.browser(e.surface)==null)return;releaseHeld();network=new BrowserNetworkScreen(()->network=null,e.url);initNetwork();}
 private void layout(){var e=wall();double aspect=e==null?16d/9:e.width/(double)e.height;int top=toolbar==null?59:toolbar.videoTop();int maxW=Math.max(1,uiW()-16),maxH=Math.max(1,uiH()-top-44);vw=Math.max(1,(int)Math.min(maxW,maxH*aspect));vh=Math.max(1,(int)Math.min(maxH,maxW/aspect));vx=(uiW()-vw)/2;vy=top+(maxH-vh)/2;}
 private void navigate(){try{String url=BrowserScreenBridge.omnibox(address.getValue());send(WebWallNetwork.NAVIGATE,0,0,0,0,0,0,url);address.setFocused(false);setFocused(null);}catch(IllegalArgumentException ignored){}}
 private void send(int action,int kind,double x,double y,int key,int scan,int mods,String text){var e=wall();if(e!=null)WebWallClient.command(e,action,kind,x,y,key,scan,mods,text);}
 public void tick(){if(!hasControls())return;var e=wall();if(network!=null)network.tick();if(quality!=null)quality.tick();if(networkButton!=null)networkButton.active=e!=null&&WebWallClient.browser(e.surface)!=null;if(qualityButton!=null)qualityButton.active=e!=null&&WebWallClient.canAdjustQuality(e.surface);if(e!=null){WebWallClient.observe(e,true);if(quality==null&&(!initial||!address.isFocused())){address.setValue(e.url);initial=true;}layout();}}
 public void render(GuiGraphics g,int mx,int my,float partial){
  if(!hasControls()){StudioUi.unavailablePanel(g,font,width,height,Component.translatable("wallcontrol.custommusic.unavailable"));return;}
  if(quality!=null){quality.render(g,mx,my,partial);return;}
  if(network!=null){
   g.pose().pushPose();try{g.pose().scale(networkScale,networkScale,1);network.render(g,(int)(mx/networkScale),(int)(my/networkScale),partial);}finally{g.pose().popPose();}
   StudioUi.renderClippedTooltip(g,font,network.children(),(int)(mx/networkScale),(int)(my/networkScale),mx,my,networkScale);return;
  }
  g.pose().pushPose();try{g.pose().scale(ui.scale(),ui.scale(),1);renderPanel(g,(int)ui.logical(mx),(int)ui.logical(my),partial);}finally{g.pose().popPose();}
  StudioUi.renderClippedTooltip(g,font,children(),(int)ui.logical(mx),(int)ui.logical(my),mx,my,ui.scale());
 }
 private void renderPanel(GuiGraphics g,int mx,int my,float partial){
  StudioUi.background(g,uiW(),uiH());
  g.fill(6,30,uiW()-69,52,address.isFocused()?StudioUi.FOCUS:StudioUi.OUTLINE);
  g.fill(7,31,uiW()-70,51,StudioUi.INSET);
  for(var widget:renderables)widget.render(g,mx,my,partial);
  var e=wall();int texture=e==null?0:WebWallClient.texture(e.surface);
  // The trim surrounds the actual pointer-mapped video rectangle. No controls cover its pixels.
  g.fill(vx-2,vy-2,vx+vw+2,vy+vh+2,StudioUi.OUTLINE);
  g.fill(vx-1,vy-1,vx+vw+1,vy+vh+1,StudioUi.DARK);
  g.fill(vx,vy,vx+vw,vy+vh,StudioUi.INSET);
  if(texture>0){
   g.flush();int old=RenderSystem.getShaderTexture(0);var shader=RenderSystem.getShader();
   RenderSystem.setShader(GameRenderer::getPositionTexColorShader);RenderSystem.setShaderTexture(0,texture);
   var m=g.pose().last().pose();var q=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
   q.addVertex(m,vx,vy+vh,0).setUv(0,1).setColor(-1);q.addVertex(m,vx+vw,vy+vh,0).setUv(1,1).setColor(-1);
   q.addVertex(m,vx+vw,vy,0).setUv(1,0).setColor(-1);q.addVertex(m,vx,vy,0).setUv(0,0).setColor(-1);
   BufferUploader.drawWithShader(q.buildOrThrow());RenderSystem.setShaderTexture(0,old);if(shader!=null)RenderSystem.setShader(()->shader);
  }
  String status=e==null?"invalid":!WebWallClient.error(e.surface).isBlank()?WebWallClient.error(e.surface):WebWallClient.controls(e.surface)?"control":"connecting";
  var host=e==null?null:WebWallClient.browser(e.surface);
  StudioUi.panel(g,6,uiH()-39,uiW()-12,33);
  if(host!=null&&!host.pageError().isBlank()){
   StudioUi.lamp(g,11,uiH()-31,StudioUi.RED);
   StudioUi.label(g,font,Component.literal(host.pageError()),20,uiH()-34,uiW()-32,StudioUi.RED);
   StudioUi.label(g,font,Component.translatable("browser.net.network_hint"),20,uiH()-20,uiW()-32,StudioUi.COPPER);
   if(mx>=6&&mx<uiW()-6&&my>=uiH()-39&&my<uiH()-6)g.renderTooltip(font,Component.literal(host.pageError()),mx,my);
  }else{
   int tone=status.equals("control")?StudioUi.GREEN:status.equals("invalid")?StudioUi.RED:StudioUi.AMBER;
   StudioUi.lamp(g,12,uiH()-25,tone);
   StudioUi.label(g,font,Component.translatable("webwall.custommusic."+status),22,uiH()-28,uiW()-36,tone);
  }
  if(networkButton!=null&&!networkButton.active&&mx>=networkButton.getX()&&mx<networkButton.getX()+networkButton.getWidth()&&my>=networkButton.getY()&&my<networkButton.getY()+20)g.renderTooltip(font,Component.translatable("browser.net.host_only"),mx,my);
  if(qualityButton!=null&&!qualityButton.active&&mx>=qualityButton.getX()&&mx<qualityButton.getX()+qualityButton.getWidth()&&my>=qualityButton.getY()&&my<qualityButton.getY()+20)g.renderTooltip(font,MediaQualityScreen.tr("host_only"),mx,my);
 }
 private boolean inside(double x,double y){return x>=vx&&x<vx+vw&&y>=vy&&y<vy+vh;}private void pointer(int kind,double x,double y,int button,int scan,int mods){pointerX=x;pointerY=y;send(WebWallNetwork.INPUT,kind,Math.clamp((x-vx)/vw,0,1),Math.clamp((y-vy)/vh,0,1),button,scan,mods,"");}
 public boolean mouseClicked(double x,double y,int b){if(!hasControls())return false;if(quality!=null)return quality.mouseClicked(x,y,b);if(network!=null)return network.mouseClicked(x/networkScale,y/networkScale,b);x=ui.logical(x);y=ui.logical(y);if(inside(x,y)){address.setFocused(false);setFocused(null);pressedPointer.add(b);pointer(1,x,y,b,0,0);return true;}return super.mouseClicked(x,y,b);}public boolean mouseReleased(double x,double y,int b){if(!hasControls())return false;if(quality!=null)return quality.mouseReleased(x,y,b);if(network!=null)return network.mouseReleased(x/networkScale,y/networkScale,b);x=ui.logical(x);y=ui.logical(y);if(pressedPointer.remove(b)){pointer(2,x,y,b,0,0);return true;}return super.mouseReleased(x,y,b);}public void mouseMoved(double x,double y){if(!hasControls())return;if(quality!=null){quality.mouseMoved(x,y);return;}if(network!=null){network.mouseMoved(x/networkScale,y/networkScale);return;}x=ui.logical(x);y=ui.logical(y);if(inside(x,y)&&System.currentTimeMillis()-lastMove>30){lastMove=System.currentTimeMillis();pointer(0,x,y,0,0,0);}super.mouseMoved(x,y);}public boolean mouseDragged(double x,double y,int b,double dx,double dy){if(!hasControls())return false;if(quality!=null)return quality.mouseDragged(x,y,b,dx,dy);if(network!=null)return network.mouseDragged(x/networkScale,y/networkScale,b,dx/networkScale,dy/networkScale);x=ui.logical(x);y=ui.logical(y);if(pressedPointer.contains(b)){pointer(0,x,y,0,0,0);return true;}return super.mouseDragged(x,y,b,ui.logical(dx),ui.logical(dy));}public boolean mouseScrolled(double x,double y,double dx,double dy){if(!hasControls())return false;if(quality!=null)return quality.mouseScrolled(x,y,dx,dy);if(network!=null)return network.mouseScrolled(x/networkScale,y/networkScale,dx,dy);x=ui.logical(x);y=ui.logical(y);if(inside(x,y)){pointer(3,x,y,0,(int)Math.clamp(32768+dy*120,0,65535),0);return true;}return super.mouseScrolled(x,y,dx,dy);}
 public boolean keyPressed(int key,int scan,int mods){if(!hasControls()){if(key==256){onClose();return true;}return false;}if(quality!=null)return quality.keyPressed(key,scan,mods);if(network!=null)return network.keyPressed(key,scan,mods);if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_F6){releaseHeld();setFocused(address);address.setFocused(true);return true;}if(key==256){onClose();return true;}if(address.isFocused()){if(key==257){navigate();return true;}return super.keyPressed(key,scan,mods);}if(getFocused() instanceof Button&&(key==258||key==257||key==335||key==32))return super.keyPressed(key,scan,mods);held.add(key);send(WebWallNetwork.INPUT,4,0,0,key,Math.max(0,scan),mods,"");return true;}public boolean keyReleased(int key,int scan,int mods){if(!hasControls())return false;if(quality!=null)return quality.keyReleased(key,scan,mods);if(network!=null)return network.keyReleased(key,scan,mods);if(held.remove(key))send(WebWallNetwork.INPUT,5,0,0,key,Math.max(0,scan),mods,"");return super.keyReleased(key,scan,mods);}public boolean charTyped(char c,int mods){if(!hasControls())return false;if(quality!=null)return quality.charTyped(c,mods);if(network!=null)return network.charTyped(c,mods);if(address.isFocused())return super.charTyped(c,mods);send(WebWallNetwork.INPUT,6,0,0,0,0,mods,String.valueOf(c));return true;}
 public void onClose(){if(hasControls()){if(quality!=null){quality.onClose();return;}if(network!=null){network.onClose();return;}}var e=wall();if(e!=null)WebWallClient.release(e);held.clear();pressedPointer.clear();close.run();}public boolean isPauseScreen(){return false;}
}
