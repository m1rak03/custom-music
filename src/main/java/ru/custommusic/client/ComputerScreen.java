package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.*;

/** Windowed desktop; Chromium is the existing BrowserScreen, composed as a child surface. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CustomMusic.ID,value=net.neoforged.api.distmarker.Dist.CLIENT)
public final class ComputerScreen extends AbstractContainerScreen<ComputerMenu> {
 public enum App { BROWSER,MUSIC,DEVICES,VIDEO,SETTINGS,FILES,SYSTEM,WEB_DISPLAY }
 private final List<DesktopWindow> windows=new ArrayList<>();
 private final List<Hit> hits=new ArrayList<>();
 // Decorative copper chrome is independent of the user-selected wallpaper and taskbar palette.
 private static final int BUTTON_RIM=0xff392d26,BUTTON_BODY=0xff68503e,BUTTON_EDGE=0xffb28a64;
 private static final int WINDOW_HEADER=0xffe4d5c2,WINDOW_HEADER_RIM=0xffba9068;
 private static final int ROW_SELECTED=0xffdfc4a8,ROW_LIGHT=0xfff4efe8,ROW_DARK=0xffeae0d4;
 private record ClippedCaption(DesktopWindow window,int x,int y,int w,int h,Component label){
  boolean contains(int mx,int my){return mx>=x&&mx<x+w&&my>=y&&my<y+h;}
 }
 private final List<ClippedCaption> clippedCaptions=new ArrayList<>();
 private EditBox home, fileName, fileUrl;
 private VirtualDrive drive;
 private String fileFolder="", fileSelection="", fileStatus="";
 private List<VirtualDrive.Entry> fileRows=List.of();
 private int filePage;
 private boolean fileBusy;
 private long uploadNonce,uploadRequestedAt;
 private java.nio.file.Path uploadFile;
 private PublishedMediaUpload.Transfer uploading;
 private boolean publicationUiAttached;
 // Client game-thread ownership keeps an accepted upload alive after a window closes,
 // but cancels it when the original connection or level actually changes.
 private record PublicationOrigin(net.minecraft.client.multiplayer.ClientPacketListener connection,
                                  net.minecraft.client.multiplayer.ClientLevel level,net.minecraft.client.player.LocalPlayer player){}
 private static final Map<PublishedMediaUpload.Transfer,PublicationOrigin> ACTIVE_PUBLICATIONS=new HashMap<>();
 private net.minecraft.client.multiplayer.ClientPacketListener uploadConnection;
 private net.minecraft.client.multiplayer.ClientLevel uploadLevel;
 private net.minecraft.client.player.LocalPlayer uploadPlayer;
 private boolean uploadPlay;
 private net.minecraft.core.BlockPos uploadTarget;
 private String confirmDelete="";
 private boolean publishedView;
 private java.util.List<PublishedLibraryNetwork.Item> publishedItems=java.util.List.of();
 private int publishedOffset,publishedTotal,targetIndex;
 private java.util.UUID selectedPublished;
 private java.util.UUID confirmUnpublish;
 private long publishedNonce;
 private String notice="";
 private DesktopWindow dragging,resizing;
 private double grabX,grabY;
 private int devicePage;
 private boolean wasPowered,pendingCast;private DesktopProfile desktop;private UUID desktopComputer;private int desktopPage;private net.minecraft.client.gui.screens.Screen overlay;
 private boolean layoutDirty;private String lastLayout="";private long lastLayoutMs;
 private RecentApplications recent;private DesktopAppearance appearance;private UUID recentComputer,recentPlayer;
 private net.minecraft.client.multiplayer.ClientLevel recentLevel;
 private net.minecraft.client.multiplayer.ClientPacketListener recentConnection;
 private int taskbarPage;
 private int lastContentDrawn,lastContentSkipped;
 private UiViewport desktopViewport=DesktopViewportPolicy.fit(500,400,100);
 private final DesktopKeyboardFocus desktopFocus=new DesktopKeyboardFocus();
 private boolean desktopKeyboardMode;
 private int dw(){return desktopViewport.width();}
 private int dh(){return desktopViewport.height();}
 private record Hit(DesktopWindow window,int x,int y,int width,int height,String identity,String label,Runnable action){
  boolean contains(double px,double py){return px>=x&&px<x+width&&py>=y&&py<y+height;}
  DesktopKeyboardFocus.Key focusKey(){return new DesktopKeyboardFocus.Key(window,x,y,width,height,identity);}
 }
 private static final class DesktopWindow {
  final App app;int x,y,w,h;boolean minimized,recentPending;BrowserScreen browser;
  DesktopWindow(App app,int x,int y,int w,int h){this.app=app;this.x=x;this.y=y;this.w=w;this.h=h;}
  boolean contains(double px,double py){return !minimized&&px>=x&&px<x+w&&py>=y&&py<y+h;}
 }
 public ComputerScreen(ComputerMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=0;imageHeight=0;}
 private Component tr(String k,Object...args){return Component.translatable("computer.custommusic."+k,args);}
  /** Only app type and geometry are shared. No private tab URL or actual browser pixels. */
 private String publicLayout(){
  var rows=new ArrayList<DesktopLayout.Window>();
  int screenW=dw(),screenH=dh();
  for(var w:windows){
   int x=Math.clamp((int)(1000L*w.x/screenW),0,999),y=Math.clamp((int)(1000L*w.y/screenH),0,999);
   int right=Math.clamp((int)(1000L*(w.x+w.w)/screenW),x+1,1000);
   int bottom=Math.clamp((int)(1000L*(w.y+w.h)/screenH),y+1,1000);
   rows.add(new DesktopLayout.Window(w.app.ordinal(),x,y,right-x,bottom-y,w.minimized));
  }
  return DesktopLayout.encode(rows);
 }
 private void sendLayout(){sendLayout(false);}
 private void sendLayout(boolean force){
  var c=menu.computer();if(!layoutDirty||c==null||!c.powered||!c.presenting||minecraft.gameMode==null)return;
  long now=System.currentTimeMillis();if(!force&&now-lastLayoutMs<250)return;
  String layout=publicLayout();layoutDirty=false;lastLayoutMs=now;
  if(!layout.equals(lastLayout)){lastLayout=layout;Network.send(Network.packet(17,menu.pos,"",layout,0,new byte[0]));}
 }
 private void selectPresentation(App app){if(app!=App.VIDEO)return;if(menu.computer()!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,28+app.ordinal());}
 private void command(int id){var c=menu.computer();if(c==null||!(id==23||id==2?c.canSettings(minecraft.player):id>=20&&id<=22?c.managesAccess(minecraft.player):c.allowed(minecraft.player))){notice=tr("permission").getString();return;}if(id==0){DesktopLocalCapture.clear();closeAll();if(c.powered)BrowserSessionCache.discard(c.id);}if(id==27&&VideoSessions.autoVideo(c.id)){VideoSessions.browserMode(c.id);launch(App.BROWSER);var w=windows.stream().filter(a->a.app==App.BROWSER).findFirst().orElse(null);if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,28);if(w!=null)DesktopLocalCapture.source(c,w.browser);return;}if(id==27){var b=windows.stream().filter(w->w.app==App.BROWSER).findFirst().orElse(null);if(b==null){launch(App.BROWSER);b=windows.stream().filter(w->w.app==App.BROWSER).findFirst().orElse(null);}if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,28);if(b!=null&&b.browser!=null)DesktopLocalCapture.source(c,b.browser);}if(id==27&&c.presenting&&!DesktopRelayClient.isPublishing(c.id)){DesktopLocalCapture.toggleBroadcast(c);layoutDirty=true;lastLayout="~";return;}if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);if(id==27){if(c.presenting){DesktopLocalCapture.clear();pendingCast=false;}else pendingCast=true;layoutDirty=true;lastLayout="~";}}
 @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){}
 @Override protected void init(){super.init();desktopViewport=DesktopViewportPolicy.fit(width,height,ClientUiConfig.scale());desktopFocus.clear();hits.clear();home=new EditBox(font,0,0,180,18,tr("home"));home.setMaxLength(256);var c=menu.computer();if(c!=null)home.setValue(c.home);
  ensureDesktopProfile(c);ensureRecent(c);if(overlay!=null)overlay.init(minecraft,width,height);
  String oldName=fileName==null?"":fileName.getValue(), oldUrl=fileUrl==null?"":fileUrl.getValue();
  fileName=new EditBox(font,0,0,160,16,Component.translatable("files.custommusic.name"));fileName.setMaxLength(80);fileName.setValue(oldName);
  fileUrl=new EditBox(font,0,0,160,16,Component.translatable("files.custommusic.url"));fileUrl.setMaxLength(2048);fileUrl.setValue(oldUrl);
  for(var w:windows){clamp(w);if(w.browser!=null)w.browser.init(minecraft,w.w-8,w.h-26);}}
 private void clamp(DesktopWindow w){
  var kind=switch(w.app){case FILES->DesktopViewportPolicy.Kind.FILES;case SYSTEM->DesktopViewportPolicy.Kind.SYSTEM;case SETTINGS->DesktopViewportPolicy.Kind.SETTINGS;default->DesktopViewportPolicy.Kind.STANDARD;};
  var b=DesktopViewportPolicy.clamp(desktopViewport,kind,w.x,w.y,w.w,w.h);w.x=b.x();w.y=b.y();w.w=b.width();w.h=b.height();
 }
 public void launch(App app){
  var c=menu.computer();
  if(!personalContext(c)||!c.powered)return;
  ensureRecent(c);
  if(app==App.WEB_DISPLAY){command(1);showOverlay(new WebDevicesScreen(this,menu.pos,()->overlay=null));rememberRecent(RecentApplications.App.WEB_DISPLAY);return;}
  DesktopWindow existing=windows.stream().filter(w->w.app==app).findFirst().orElse(null);
  if(existing!=null){layoutDirty=true;existing.minimized=false;windows.remove(existing);windows.add(existing);selectPresentation(app);rememberWindow(existing);return;}
  int offset=windows.size()*9;
  DesktopWindow w=new DesktopWindow(app,70+offset,18+offset,Math.min(dw()-80,370),Math.min(dh()-48,238));
  if(app==App.BROWSER||app==App.MUSIC||app==App.VIDEO||app==App.FILES){w.w=dw()-16;w.h=dh()-60;w.x=8;w.y=32;}
  clamp(w);windows.add(w);layoutDirty=true;
  if(app==App.BROWSER){String initial;try{initial=BrowserScreenBridge.normalize(c.home);}catch(IllegalArgumentException e){initial=BrowserScreenBridge.HOME;}w.browser=BrowserSessionCache.take(c.id);if(w.browser!=null){w.browser.rebindClose(()->close(w));w.browser.init(minecraft,w.w-8,w.h-26);w.browser.setBrowserVisible(true);}else {createBrowser(w,initial);BrowserSessionCache.restore(c.id,w.browser);}}
  if(app==App.MUSIC){try{w.browser=VideoSessions.openMusic(c,()->close(w),w.w-8,w.h-26).browser;}catch(IllegalStateException ex){notice=Component.translatable("cinema.custommusic.decoder_limit").getString();windows.remove(w);}}
  if(app==App.VIDEO){try{w.browser=VideoSessions.open(c,()->close(w),w.w-8,w.h-26).browser;}catch(IllegalStateException ex){notice=Component.translatable("cinema.custommusic.decoder_limit").getString();minecraft.player.displayClientMessage(Component.literal(notice),true);windows.remove(w);}}
  if(app==App.FILES){openDrive();if((uploadFile!=null||uploading!=null)&&publicationContext())publicationUiAttached=true;if(publishedView)fetchPublished();}
  if(app==App.SETTINGS)home.setValue(c.home);
  if(app==App.DEVICES||app==App.SYSTEM)command(1);
  if(windows.contains(w)){selectPresentation(app);rememberWindow(w);}
 }
 public void launchBrowser(String url){var c=menu.computer();if(!personalContext(c)||!c.powered)return;launch(App.BROWSER);DesktopWindow w=windows.stream().filter(a->a.app==App.BROWSER).findFirst().orElse(null);if(w!=null){if(w.browser!=null)w.browser.openTab(url);else createBrowser(w,url);}}
 private void createBrowser(DesktopWindow w,String url){w.browser=new BrowserScreen(this,url,()->close(w));w.browser.init(minecraft,w.w-8,w.h-26);}
 public BrowserScreen embeddedBrowser(){return windows.stream().filter(w->w.app==App.BROWSER&&w.browser!=null).map(w->w.browser).findFirst().orElse(null);}
 /** The drive is deliberately local and private. Server presentations receive only the FILES app ID. */
 private void openDrive(){
  if(drive!=null){refreshFiles();return;}
  try{
   var c=menu.computer();if(c==null||minecraft.player==null)return;
   var connected=minecraft.getCurrentServer();String server=connected==null?"singleplayer":connected.ip;
   var directory=minecraft.gameDirectory.toPath().resolve("config/custommusic/virtual-files")
      .resolve(VirtualDrive.scope(server,minecraft.player.getUUID().toString(),c.id.toString()));
   drive=new VirtualDrive(directory);refreshFiles();
  }catch(Exception ex){fileStatus=ex.getMessage()==null?"Drive unavailable":ex.getMessage();}
 }
 private int filePageSize(){
  return windows.stream().filter(w->w.app==App.FILES).findFirst()
   .map(w->DesktopViewportPolicy.fileRows(w.h)).orElse(6);
 }
 private void refreshFiles(){
  if(drive==null)return;
  try{fileRows=drive.list(fileFolder);if(fileRows.stream().noneMatch(e->e.name().equals(fileSelection)))fileSelection="";filePage=Math.clamp(filePage,0,Math.max(0,(fileRows.size()-1)/filePageSize()));}
  catch(Exception ex){fileRows=List.of();fileStatus="I/O: "+ex.getMessage();}
 }
 private void fileTask(java.util.concurrent.Callable<?> action){
  if(drive==null||fileBusy)return;
  fileBusy=true;fileStatus=Component.translatable("files.custommusic.working").getString();
  java.util.concurrent.CompletableFuture.supplyAsync(()->{
   try{action.call();return "";}catch(Exception ex){return ex.getMessage()==null?"I/O failed":ex.getMessage();}
  },net.minecraft.Util.nonCriticalIoPool()).whenComplete((message,ex)->minecraft.execute(()->{
   fileBusy=false;fileStatus=ex==null?(message.isEmpty()?Component.translatable("files.custommusic.done").getString():message):"I/O failed";
   refreshFiles();
  }));
 }
 /** Explicit publication only: personal drive contents never become shared by browsing folders. */
 private void publishSelected(){publishSelected(false);}
 private void publishSelected(boolean play){
  if(fileBusy||drive==null||fileSelection.isBlank()||menu.computer()==null||minecraft.getConnection()==null)return;
  try{
   String name=fileSelection;
   if(ru.custommusic.media.PublishedMediaStore.extension(name).isEmpty()){fileStatus=Component.translatable("files.custommusic.publish_format").getString();return;}
   var file=drive.file(fileFolder,name);long bytes=java.nio.file.Files.size(file);
   if(bytes<=0||bytes>(name.toLowerCase(java.util.Locale.ROOT).endsWith(".mp3")?ru.custommusic.media.PublishedMediaStore.MAX_MP3_FILE:ru.custommusic.media.PublishedMediaStore.MAX_FILE)){fileStatus=Component.translatable("files.custommusic.publish_format").getString();return;}
   var targets=displayTargets();
   boolean audio=name.toLowerCase(java.util.Locale.ROOT).endsWith(".mp3");
   if(play&&!(audio?menu.computer().selectedSource!=null:!targets.isEmpty())){fileStatus=Component.translatable(audio?"files.custommusic.no_audio_source":"files.custommusic.no_display").getString();return;}
   uploadPlay=play;uploadTarget=play?(audio?menu.computer().selectedSource:targets.get(Math.floorMod(targetIndex,targets.size()))):null;
   uploadNonce=System.nanoTime();uploadRequestedAt=uploadNonce;uploadFile=file;
   uploadConnection=minecraft.getConnection();uploadLevel=minecraft.level;uploadPlayer=minecraft.player;publicationUiAttached=true;
   fileBusy=true;fileStatus=Component.translatable("files.custommusic.publishing").getString();
   MediaPublicationNetwork.send(new MediaPublicationNetwork.Request(menu.computer().id,menu.pos,name,bytes,uploadNonce));
  }catch(Exception e){cancelPublication();fileStatus=Component.translatable("files.custommusic.publish_error").getString();}
 }
 public static void publicationLease(MediaPublicationNetwork.Lease lease){
  if(net.minecraft.client.Minecraft.getInstance().screen instanceof ComputerScreen s)s.acceptPublication(lease);
 }
 private boolean publicationOrigin(){
  return minecraft.getConnection()==uploadConnection&&minecraft.level==uploadLevel&&minecraft.player==uploadPlayer;
 }
 private boolean publicationContext(){return minecraft.screen==this&&publicationOrigin();}
 private void clearPublication(){
  uploadFile=null;uploading=null;uploadPlay=false;uploadTarget=null;uploadConnection=null;uploadLevel=null;uploadPlayer=null;publicationUiAttached=false;fileBusy=false;
 }
 private void stopPublication(){
  if(!publicationContext())return;
  if(uploading!=null){uploading.cancel();return;} // Result callback adjudicates races with server confirmation.
  if(uploadFile!=null){cancelPublication();UploadNotices.record(UploadNoticeState.Outcome.STOPPED);}
 }
 private void cancelPublication(){
  if(uploadFile==null&&uploading==null)return;
  var transfer=uploading;clearPublication();fileStatus="";
  if(transfer!=null){ACTIVE_PUBLICATIONS.remove(transfer);transfer.cancel();}
 }
 @net.neoforged.bus.api.SubscribeEvent public static void publicationTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event){
  var mc=net.minecraft.client.Minecraft.getInstance();
  for(var entry:List.copyOf(ACTIVE_PUBLICATIONS.entrySet())){
   var origin=entry.getValue();
   if(mc.getConnection()!=origin.connection()||mc.level!=origin.level()||mc.player!=origin.player()){
    ACTIVE_PUBLICATIONS.remove(entry.getKey());entry.getKey().cancel();
   }
  }
 }
 @net.neoforged.bus.api.SubscribeEvent public static void publicationLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event){
  var transfers=List.copyOf(ACTIVE_PUBLICATIONS.keySet());ACTIVE_PUBLICATIONS.clear();
  for(var transfer:transfers)transfer.cancel();
 }
 private void acceptPublication(MediaPublicationNetwork.Lease lease){
  var c=menu.computer();if(!fileBusy||uploadFile==null||c==null||!publicationContext()||!c.id.equals(lease.computer())||lease.nonce()!=uploadNonce)return;
  java.nio.file.Path file=uploadFile;
  boolean autoPlay=uploadPlay;var target=uploadTarget;
  if(!lease.error().isEmpty()){UploadNotices.record(UploadNoticeState.Outcome.UNCONFIRMED);clearPublication();fileStatus=Component.translatable("files.custommusic.publish_error").getString()+" ("+lease.error()+")";return;}
  try{
   var transfer=PublishedMediaUpload.start(file,lease.uploadUrl(),net.minecraft.Util.nonCriticalIoPool());
   uploading=transfer;uploadFile=null;uploadPlay=false;uploadTarget=null;
   ACTIVE_PUBLICATIONS.put(transfer,new PublicationOrigin(uploadConnection,uploadLevel,uploadPlayer));
   transfer.result().whenComplete((result,exception)->minecraft.execute(()->{
    // Detached same-world transfers may finish, but cannot update stale UI/clipboard/network.
    var origin=ACTIVE_PUBLICATIONS.remove(transfer);
    if(uploading!=transfer)return;
    boolean samePlayer=origin!=null&&origin.player()==minecraft.player&&origin.level()==minecraft.level&&origin.connection()==minecraft.getConnection();
    if(samePlayer)UploadNotices.record(exception==null?UploadNoticeState.Outcome.CONFIRMED:
       transfer.result().isCancelled()?UploadNoticeState.Outcome.STOPPED:UploadNoticeState.Outcome.UNCONFIRMED);
    boolean current=samePlayer&&publicationUiAttached&&publicationContext();
    var computer=current?menu.computer():null;
    current=current&&computer!=null&&computer.id.equals(lease.computer());
    clearPublication();
    if(!current){fileStatus="";return;}
    if(transfer.result().isCancelled()){fileStatus="";return;}
    if(exception!=null){
     Throwable failure=exception;
     while(failure instanceof java.util.concurrent.CompletionException&&failure.getCause()!=null)failure=failure.getCause();
     boolean timeout=failure instanceof java.util.concurrent.TimeoutException||failure instanceof java.net.http.HttpTimeoutException;
     fileStatus=Component.translatable(timeout?"files.custommusic.publish_timeout":"files.custommusic.publish_error").getString();
     // Only known status codes are safe to display; a transport exception may contain the lease URL.
     String message=failure.getMessage();
     if(!timeout&&message!=null&&message.matches("Upload HTTP [0-9]{3}"))fileStatus+=" "+message;
     return;
    }
    fileStatus=Component.translatable("files.custommusic.published").getString();minecraft.keyboardHandler.setClipboard(result);
    publishedOffset=0;
    if(autoPlay&&target!=null){
     var asset=ru.custommusic.media.MediaCatalog.asset(result);
     if(asset!=null){publishedNonce=System.nanoTime();
      PublishedLibraryNetwork.send(new PublishedLibraryNetwork.Request(computer.id,menu.pos,
       (file.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".mp3")?PublishedLibraryNetwork.PLAY_AUDIO:PublishedLibraryNetwork.PLAY),0,asset,target,publishedNonce));}
    }
    if(publishedView)fetchPublished();
   }));
  }catch(RuntimeException ex){UploadNotices.record(UploadNoticeState.Outcome.UNCONFIRMED);cancelPublication();fileStatus=Component.translatable("files.custommusic.publish_error").getString();}
 }
 private void fetchPublished(){
  var computer=menu.computer();if(computer==null)return;
  publishedNonce=System.nanoTime();
  PublishedLibraryNetwork.send(new PublishedLibraryNetwork.Request(computer.id,menu.pos,
   PublishedLibraryNetwork.LIST,publishedOffset,new java.util.UUID(0,0),menu.pos,publishedNonce));
 }
 public static void publishedResult(PublishedLibraryNetwork.Result result){
  if(net.minecraft.client.Minecraft.getInstance().screen instanceof ComputerScreen s)s.acceptPublished(result);
 }
 private void acceptPublished(PublishedLibraryNetwork.Result result){
  var computer=menu.computer();if(computer==null||!result.computer().equals(computer.id)||result.nonce()!=publishedNonce)return;
  if(!result.error().isEmpty()){
   String key="files.custommusic.manage_reason."+result.error();
   var fallback=Component.translatable("files.custommusic.manage_error").getString()+" ("+result.error()+")";
   fileStatus=net.minecraft.client.resources.language.I18n.exists(key)?Component.translatable(key).getString():fallback;
   return;
  }
  if(result.action()==PublishedLibraryNetwork.LIST||result.action()==PublishedLibraryNetwork.DELETE){
   publishedItems=result.entries();publishedTotal=result.total();publishedOffset=result.offset();
   if(publishedItems.stream().noneMatch(i->i.id().equals(selectedPublished)))selectedPublished=null;
   if(result.action()==PublishedLibraryNetwork.DELETE)fileStatus=Component.translatable("files.custommusic.unpublished").getString();
  }else if(result.action()==PublishedLibraryNetwork.PLAY||result.action()==PublishedLibraryNetwork.PLAY_AUDIO)fileStatus=Component.translatable("files.custommusic.play_started").getString();
 }
 private java.util.List<net.minecraft.core.BlockPos> displayTargets(){
  var c=menu.computer();if(c==null||minecraft.level==null)return java.util.List.of();
  // The media cable network is distinct from the AUDIO cable network used by c.devices.
  // Reuse the loaded-only client display index, never scan whole chunks on every UI frame.
  return MediaClientIndex.displays().stream()
   .filter(d->!d.isRemoved()&&c.id.equals(d.computerId)&&c.getBlockPos().equals(d.computer)
      &&"connected".equals(d.route)&&d.enabled)
   .map(DisplayEntity::getBlockPos).sorted(java.util.Comparator.comparingLong(net.minecraft.core.BlockPos::asLong)).toList();
 }
 private void managePublished(int action){
  var c=menu.computer();if(c==null||selectedPublished==null)return;
  var targets=displayTargets();
  if(action==PublishedLibraryNetwork.PLAY&&targets.isEmpty()){
   fileStatus=Component.translatable("files.custommusic.no_display").getString();return;
  }
  if(action==PublishedLibraryNetwork.DELETE&&!selectedPublished.equals(confirmUnpublish)){
   confirmUnpublish=selectedPublished;fileStatus=Component.translatable("files.custommusic.confirm_unpublish").getString();return;
  }
  confirmUnpublish=null;publishedNonce=System.nanoTime();
  var target=action==PublishedLibraryNetwork.PLAY?targets.get(Math.floorMod(targetIndex,targets.size())):action==PublishedLibraryNetwork.PLAY_AUDIO?c.selectedSource:menu.pos;
  if(target==null){fileStatus=Component.translatable("files.custommusic.no_audio_source").getString();return;}
  PublishedLibraryNetwork.send(new PublishedLibraryNetwork.Request(c.id,menu.pos,action,publishedOffset,selectedPublished,target,publishedNonce));
 }
 private void renderPublished(GuiGraphics g,DesktopWindow w){
  int x=w.x+10,y=w.y+27,usable=w.w-20;
  button(g,w,x,y,Math.min(120,usable/2),Component.translatable("files.custommusic.back_files").getString(),()->publishedView=false);
  button(g,w,x+usable/2+2,y,usable/2-2,Component.translatable("space.custommusic.title").getString(),()->{var c=menu.computer();if(c!=null&&c.powered&&c.allowed(minecraft.player))showOverlay(new PublicationSpaceScreen(this,menu,c));});
  int searchW=Math.min(135,usable/2);
  g.drawString(font,font.plainSubstrByWidth(Component.translatable("files.custommusic.my_publications",publishedTotal).getString(),usable-searchW-4),x,y+23,DesktopUi.ACCENT,false);
  button(g,w,x+usable-searchW,y+19,searchW,Component.translatable("mediasearch.custommusic.title").getString(),()->{var c=menu.computer();if(c!=null&&c.powered&&c.allowed(minecraft.player))showOverlay(new MediaSearchScreen(this,menu,c));});
  int rows=DesktopViewportPolicy.publishedRows(w.h);int listY=y+38;
  for(int i=0;i<rows&&i<publishedItems.size();i++){
   var item=publishedItems.get(i);int line=listY+i*18;
   boolean selected=item.id().equals(selectedPublished);
   g.fill(x,line,x+usable,line+17,selected?ROW_SELECTED:(i%2==0?ROW_DARK:ROW_LIGHT));
   g.drawString(font,font.plainSubstrByWidth((item.audio()?"♪ ":"▣ ")+item.title(),usable-12),x+4,line+4,DesktopUi.INK,false);
   hits.add(new Hit(w,x,line,usable,17,"publication:"+item.id(),item.title(),()->{selectedPublished=item.id();confirmUnpublish=null;}));
  }
  int controls=listY+rows*18+2;
  button(g,w,x,controls,37,"<",()->{publishedOffset=Math.max(0,publishedOffset-6);fetchPublished();});
  g.drawString(font,(publishedTotal==0?0:publishedOffset+1)+"-"+Math.min(publishedTotal,publishedOffset+publishedItems.size())+" / "+publishedTotal,x+43,controls+5,DesktopUi.MUTED,false);
  button(g,w,x+usable-39,controls,39,">",()->{if(publishedOffset+6<publishedTotal){publishedOffset+=6;fetchPublished();}});
  var targets=displayTargets();if(!targets.isEmpty())targetIndex=Math.floorMod(targetIndex,targets.size());
  boolean audio=publishedItems.stream().anyMatch(i->i.id().equals(selectedPublished)&&i.audio());
  int selectY=controls+23;
  button(g,w,x,selectY,31,"<",()->{if(audio)command(AudioSourceNavigation.PREVIOUS);else targetIndex=Math.max(0,targetIndex-1);});
  var musicPos=menu.computer()==null?null:menu.computer().selectedSource;
  String target=audio?(musicPos==null?Component.translatable("files.custommusic.no_audio_source").getString():
    Component.translatable("files.custommusic.audio_source",musicPos.getX(),musicPos.getY(),musicPos.getZ()).getString()):
    (targets.isEmpty()?Component.translatable("files.custommusic.no_display").getString():
    Component.translatable("files.custommusic.target",targets.get(targetIndex).getX(),targets.get(targetIndex).getY(),targets.get(targetIndex).getZ()).getString());
  g.drawString(font,font.plainSubstrByWidth(target,usable-74),x+35,selectY+5,0xff347866,false);
  button(g,w,x+usable-33,selectY,33,">",()->{if(audio)command(AudioSourceNavigation.NEXT);else if(!targets.isEmpty())targetIndex=(targetIndex+1)%targets.size();});
  int half=(usable-4)/2;
  button(g,w,x,selectY+23,half,Component.translatable(audio?"files.custommusic.play_audio":"files.custommusic.play_on_display").getString(),()->managePublished(audio?PublishedLibraryNetwork.PLAY_AUDIO:PublishedLibraryNetwork.PLAY));
  button(g,w,x+half+4,selectY+23,half,Component.translatable("files.custommusic.unpublish").getString(),()->managePublished(PublishedLibraryNetwork.DELETE));
  if(!fileStatus.isBlank())g.drawString(font,font.plainSubstrByWidth(fileStatus,usable),x,selectY+46,DesktopUi.ACCENT,false);
 }
 private void importFile(){if(fileBusy||drive==null)return;fileBusy=true;fileStatus=Component.translatable("files.custommusic.choosing").getString();String folder=fileFolder;MediaFilePicker.choose(path->{fileBusy=false;if(path!=null)fileTask(()->drive.importLocal(folder,path));else fileStatus="";});}

 private record PathCopy(java.nio.file.Path source,String folder){}
 private void openSelectedFile(){
  if(drive==null||fileSelection.isEmpty())return;
  try{
   var path=drive.file(fileFolder,fileSelection);
   if(fileSelection.toLowerCase(java.util.Locale.ROOT).endsWith(".mp3")){
    launch(App.MUSIC);VideoSessions.playMusicFile(menu.computer(),path);fileStatus=Component.translatable("files.custommusic.audio_started").getString();
   }else if(fileSelection.toLowerCase(java.util.Locale.ROOT).endsWith(".txt")){
    if(java.nio.file.Files.size(path)>8192){fileStatus="Text preview limited to 8 KiB";return;}
    String text=java.nio.file.Files.readString(path);fileStatus=text.replace('\n',' ').replace('\r',' ').substring(0,Math.min(100,text.length()));
   }else{minecraft.keyboardHandler.setClipboard(path.toString());fileStatus=Component.translatable("files.custommusic.path_copied").getString();}
  }catch(Exception ex){fileStatus=ex.getMessage();}
 }
 private void renderFiles(GuiGraphics g,DesktopWindow w,int mx,int my){
  if(publishedView){renderPublished(g,w);return;}
  int x=w.x+10,y=w.y+27,usable=w.w-20;
  button(g,w,x,y-2,Math.min(130,usable-130),Component.translatable("storage.custommusic.title").getString(),this::openServerStorage);
  button(g,w,x+Math.max(0,usable-124),y-2,124,Component.translatable("files.custommusic.my_publications_button").getString(),()->{publishedView=true;publishedOffset=0;fetchPublished();});
  String folder=fileFolder.isEmpty()?"/":("/"+fileFolder);
  g.drawString(font,font.plainSubstrByWidth(folder,usable-44),x,y+13,DesktopUi.INK,false);
  button(g,w,x+usable-42,y+11,42,"..",()->{
   if(fileFolder.contains("/"))fileFolder=fileFolder.substring(0,fileFolder.lastIndexOf('/'));
   else fileFolder="";fileSelection="";filePage=0;refreshFiles();
  });
  fileName.setX(x);fileName.setY(y+35);fileName.setWidth(usable);fileName.render(g,mx,my,0);keyboardField(w,fileName,Component.translatable("files.custommusic.name").getString());
  int half=(usable-4)/2;
  button(g,w,x,y+54,half,Component.translatable("files.custommusic.mkdir").getString(),()->{
   String folderAtStart=fileFolder,name=fileName.getValue();fileTask(()->{drive.mkdir(folderAtStart,name);return null;});
  });
  button(g,w,x+half+4,y+54,half,Component.translatable("files.custommusic.rename").getString(),()->{
   String folderAtStart=fileFolder,oldName=fileSelection,newName=fileName.getValue();
   if(!oldName.isEmpty())fileTask(()->{drive.rename(folderAtStart,oldName,newName);return null;});
  });
  fileUrl.setX(x);fileUrl.setY(y+78);fileUrl.setWidth(usable);fileUrl.render(g,mx,my,0);keyboardField(w,fileUrl,Component.translatable("files.custommusic.url").getString());
  button(g,w,x,y+97,half,Component.translatable("files.custommusic.import").getString(),this::importFile);
  button(g,w,x+half+4,y+97,half,Component.translatable("files.custommusic.download").getString(),()->{
   String folderAtStart=fileFolder,url=fileUrl.getValue();fileTask(()->drive.download(folderAtStart,url));
  });
  int listY=y+123,rows=filePageSize();
  for(int i=0;i<rows;i++){
   int index=filePage*rows+i;if(index>=fileRows.size())break;
   var item=fileRows.get(index);int line=listY+i*18;
   boolean selected=item.name().equals(fileSelection);
   g.fill(x,line,x+usable,line+17,selected?ROW_SELECTED:(i%2==0?ROW_DARK:ROW_LIGHT));
   g.drawString(font,font.plainSubstrByWidth((item.directory()?"[+] ":"[ ] ")+item.name(),usable-60),x+4,line+4,DesktopUi.INK,false);
   if(!item.directory())g.drawString(font,Math.max(1,item.bytes()/1024)+"K",x+usable-42,line+4,DesktopUi.MUTED,false);
   hits.add(new Hit(w,x,line,usable,17,"file:"+fileFolder+"/"+item.name(),item.name(),()->{
    if(item.directory()){
     confirmDelete="";fileFolder=fileFolder.isEmpty()?item.name():fileFolder+"/"+item.name();fileSelection="";filePage=0;refreshFiles();
    }else{confirmDelete="";fileSelection=item.name();fileName.setValue(item.name());}
   }));
  }
  int controls=listY+rows*18+2;
  button(g,w,x,controls,35,"<",()->filePage=Math.max(0,filePage-1));
  g.drawString(font,(filePage+1)+"/"+Math.max(1,(fileRows.size()+rows-1)/rows),x+42,controls+5,DesktopUi.MUTED,false);
  button(g,w,x+75,controls,38,">",()->filePage=Math.min(Math.max(0,(fileRows.size()-1)/rows),filePage+1));
  button(g,w,x+116,controls,Math.max(35,(usable-124)/2),Component.translatable("files.custommusic.open").getString(),this::openSelectedFile);
  button(g,w,x+120+Math.max(35,(usable-124)/2),controls,Math.max(35,(usable-124)/2),Component.translatable("files.custommusic.delete").getString(),()->{
   String folderAtStart=fileFolder,name=fileSelection;
   if(name.isEmpty())return;
   if(!name.equals(confirmDelete)){confirmDelete=name;fileStatus=Component.translatable("files.custommusic.confirm_delete").getString();return;}
   confirmDelete="";fileTask(()->{drive.delete(folderAtStart,name);return null;});
  });
  if(uploadFile!=null||uploading!=null)button(g,w,x,controls+23,half,Component.translatable("space.custommusic.stopped").getString(),this::stopPublication);
  else button(g,w,x,controls+23,half,Component.translatable("files.custommusic.publish").getString(),this::publishSelected);
  button(g,w,x+half+4,controls+23,half,Component.translatable("files.custommusic.publish_play").getString(),()->publishSelected(true));
  if(!fileStatus.isBlank())g.drawString(font,font.plainSubstrByWidth(fileStatus,usable),x,controls+44,DesktopUi.ACCENT,false);
 }
 private void saveHome(){var c=menu.computer();if(c==null||!c.canSettings(minecraft.player)){notice=tr("permission").getString();return;}try{String url=BrowserScreenBridge.normalize(home.getValue());if(url.length()>256)throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m080"));Network.send(Network.packet(8,menu.pos,"",url,0,new byte[0]));notice=tr("saved").getString();}catch(IllegalArgumentException e){notice=e.getMessage();}} private void close(DesktopWindow w){if(w.app==App.FILES)publicationUiAttached=false;if(w.browser!=null){if(DesktopLocalCapture.owns(w.browser)&&w.app!=App.BROWSER)command(27);if(w.app==App.VIDEO||w.app==App.MUSIC)VideoSessions.detach(w.browser);else if(w.app==App.BROWSER){w.browser.rebindClose(null);BrowserSessionCache.keep(menu.computer().id,w.browser);}else w.browser.removed();w.browser=null;}windows.remove(w);layoutDirty=true;}
 private void closeAll(){for(var w:List.copyOf(windows))close(w);}
 private void detachWindows(){
  var c=menu.computer();
  for(var w:List.copyOf(windows)){
   if(w.browser!=null){
    if(w.app==App.BROWSER&&c!=null&&c.powered&&c.canView(minecraft.player)){
     if(!DesktopLocalCapture.owns(w.browser))w.browser.suspend();w.browser.rebindClose(null);BrowserSessionCache.keep(c.id,w.browser);
    }else if(w.app==App.VIDEO||w.app==App.MUSIC)VideoSessions.detach(w.browser);
    else w.browser.removed();
    w.browser=null;
   }
   windows.remove(w);
  }
 }
 @Override protected void containerTick(){super.containerTick();if(uploadConnection!=null&&!publicationOrigin())cancelPublication();if(uploadFile!=null&&System.nanoTime()-uploadRequestedAt>15_000_000_000L){UploadNotices.record(UploadNoticeState.Outcome.UNCONFIRMED);cancelPublication();fileStatus=Component.translatable("files.custommusic.publish_timeout").getString();}var c=menu.computer();ensureRecent(c);if(c==null){closeAll();return;}if(overlay!=null)overlay.tick();if(!c.storageSource.isEmpty())for(var w:List.copyOf(windows))if((w.app==App.VIDEO||w.app==App.MUSIC)&&w.browser!=null&&!VideoSessions.managed(w.browser)){if(w.browser!=null)VideoSessions.detach(w.browser);w.browser=null;windows.remove(w);layoutDirty=true;}ensureDesktopProfile(c);if(!c.powered&&wasPowered)closeAll();wasPowered=c.powered;if(pendingCast&&c.presenting){pendingCast=false;DesktopLocalCapture.toggleBroadcast(c);}var active=top();if(active!=null&&active.app==App.BROWSER&&!VideoSessions.autoVideo(c.id))DesktopLocalCapture.source(c,active.browser);sendLayout();var layers=List.copyOf(windows);boolean saving=MediaLimitsConfig.fpsSaving();var bounds=saving?layerBounds(layers):List.<DesktopPerformancePolicy.Bounds>of();for(int i=0;i<layers.size();i++){var w=layers.get(i);if(w.browser!=null&&w.app!=App.VIDEO&&w.app!=App.MUSIC){w.browser.setBrowserVisible(!w.minimized&&top()==w);w.browser.setIdleUi(saving&&(overlay!=null||w.minimized||DesktopPerformancePolicy.covered(bounds,i,true)));w.browser.tick();}}if(overlay==null&&active!=null&&active.recentPending&&active.browser!=null&&active.browser.hasBrowser())rememberWindow(active);}
 private static List<DesktopPerformancePolicy.Bounds> layerBounds(List<DesktopWindow> layers){return layers.stream().map(w->new DesktopPerformancePolicy.Bounds(w.x,w.y,w.w,w.h,w.minimized)).toList();}
 private DesktopPerformancePolicy.Stats performanceStats(){
  long skipped=0;for(var w:windows)if(w.browser!=null){long n=w.browser.skippedAddressPolls();skipped=Long.MAX_VALUE-skipped<n?Long.MAX_VALUE:skipped+n;}
  return new DesktopPerformancePolicy.Stats(lastContentDrawn,lastContentSkipped,skipped);
 }
 private void caption(GuiGraphics g,DesktopWindow w,Component label,int x,int y,int budget,int color){
  int width=Math.max(1,budget);StudioUi.label(g,font,label,x,y,width,color);
  if(font.width(label)>width)clippedCaptions.add(new ClippedCaption(w,x,y,width,font.lineHeight,label));
 }
 private void button(GuiGraphics g,DesktopWindow w,int x,int y,int width,String label,Runnable action){
  DesktopUi.box(g,x,y,width,18,BUTTON_RIM);
  DesktopUi.box(g,x+1,y+1,width-2,16,BUTTON_BODY);
  if(width>7)g.fill(x+3,y+2,x+width-3,y+3,BUTTON_EDGE);
  caption(g,w,Component.literal(label),x+4,y+5,width-8,StudioUi.INK);
  hits.add(new Hit(w,x,y,width,18,label,label,action));
 }
 /** Clipped custom chrome labels are rendered in logical coordinates, but tooltips in physical GUI coordinates.
  * The same topmost-window selection as pointer dispatch prevents a covered window leaking its captions. */
 private void clippedDesktopTooltip(GuiGraphics g,int rawX,int rawY){
  int mx=(int)Math.floor(desktopViewport.logical(rawX)),my=(int)Math.floor(desktopViewport.logical(rawY));
  var target=my>=dh()-23?null:under(mx,my);
  for(int i=clippedCaptions.size()-1;i>=0;i--){var c=clippedCaptions.get(i);
   if(c.window==target&&c.contains(mx,my)){g.renderTooltip(font,c.label,rawX,rawY);return;}
  }
 }
 private void refreshDesktopViewport(){
  var desired=DesktopViewportPolicy.fit(width,height,ClientUiConfig.scale());if(desired.equals(desktopViewport))return;
  desktopViewport=desired;desktopFocus.clear();hits.clear();layoutDirty=true;
  for(var w:windows){int oldW=w.w,oldH=w.h;clamp(w);if(w.browser!=null&&(w.w!=oldW||w.h!=oldH))w.browser.init(minecraft,w.w-8,w.h-26);}
 }
 @Override public void render(GuiGraphics g,int mx,int my,float partial){
  if(overlay!=null){overlay.render(g,mx,my,partial);return;}
  refreshDesktopViewport();
  g.pose().pushPose();try{g.pose().scale(desktopViewport.scale(),desktopViewport.scale(),1);renderDesktop(g,(int)Math.floor(desktopViewport.logical(mx)),(int)Math.floor(desktopViewport.logical(my)),partial);}finally{g.pose().popPose();}
  clippedDesktopTooltip(g,mx,my);
 }
 private void renderDesktop(GuiGraphics g,int mx,int my,float partial){
  var c=menu.computer();ensureRecent(c);hits.clear();clippedCaptions.clear();lastContentDrawn=lastContentSkipped=0;int theme=c==null?0:c.theme;var palette=appearance==null?DesktopAppearance.defaultPalette(theme):appearance.palette(theme);g.fill(0,0,dw(),dh(),palette.background());for(int y=dh()/2;y<dh()-24;y+=4){int shift=(y-dh()/2)/2;g.fill(dw()/2-shift,y,dw(),y+4,palette.stripes());}g.fill(0,0,dw(),29,palette.bar());caption(g,null,title,8,8,Math.max(30,dw()-224),StudioUi.INK);
  if(c!=null&&c.powered){button(g,null,Math.max(5,dw()-214),3,126,Component.translatable(DesktopRelayClient.isPublishing(c.id)&&!VideoSessions.autoVideo(c.id)?"cast.custommusic.stop":"cast.custommusic.start").getString(),()->command(27));button(g,null,dw()-84,3,80,Component.translatable("cast.custommusic.expand").getString(),this::expandBrowser);if(DesktopRelayClient.isPublishing(c.id))caption(g,null,DesktopRelayClient.details(),6,21,dw()-12,StudioUi.COPPER);drawShortcuts(g,mx,my);int layer=0;var layers=List.copyOf(windows);boolean saving=MediaLimitsConfig.fpsSaving();var bounds=saving?layerBounds(layers):List.<DesktopPerformancePolicy.Bounds>of();for(int i=0;i<layers.size();i++){var w=layers.get(i);if(w.minimized)continue;boolean skip=DesktopPerformancePolicy.covered(bounds,i,saving);g.flush();g.pose().pushPose();g.pose().translate(0,0,layer+=400);renderWindow(g,w,mx,my,partial,skip);g.flush();g.pose().popPose();if(skip)lastContentSkipped++;else lastContentDrawn++;}
  }else{g.drawCenteredString(font,tr("off"),dw()/2,dh()/2-10,0xffe9eff6);}
  g.fill(0,dh()-25,dw(),dh(),palette.bar());
  button(g,null,5,dh()-22,65,tr(c!=null&&c.powered?"shutdown":"power").getString(),()->command(0));
  if(c!=null&&c.powered&&personalContext(c)){
   drawTaskbar(g,mx,my,taskbarApps());
   boolean recentHover=mx>=dw()-85&&mx<dw()-59&&my>=dh()-24;
   if(recentHover)DesktopUi.box(g,dw()-85,dh()-23,25,21,BUTTON_BODY);
   g.renderItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CLOCK),dw()-81,dh()-21);
   hits.add(new Hit(null,dw()-85,dh()-24,26,23,"recent",Component.translatable("recentapps.custommusic.title").getString(),this::openRecentApps));
   if(recentHover)g.renderTooltip(font,Component.translatable("recentapps.custommusic.title"),mx,my);
  }
  button(g,null,dw()-57,dh()-22,25,"?",this::openGuide);
  button(g,null,dw()-29,dh()-22,25,"≡",this::customize);
  renderDesktopFocus(g);

 }

 private List<App> taskbarApps(){
  if(appearance==null)return List.of(App.values());
  var running=windows.stream().map(w->RecentApplications.App.valueOf(w.app.name())).toList();
  return appearance.taskbar(running).stream().map(app->App.valueOf(app.name())).toList();
 }
 private void drawTaskbar(GuiGraphics g,int mx,int my,List<App> apps){
  var layout=DesktopTaskbarLayout.calculate(dw(),apps.size(),taskbarPage);taskbarPage=layout.page();
  if(layout.paged()){
   button(g,null,layout.previousX(),dh()-22,18,"‹",()->taskbarPage=Math.max(0,taskbarPage-1));
   if(layout.hasNext())button(g,null,layout.nextX(),dh()-22,18,"›",()->taskbarPage++);
  }
  for(int n=0;n<layout.count();n++){
   App app=apps.get(layout.first()+n);int bw=layout.slotWidth(),x=layout.start()+n*bw;
   var shortcut=shortcutFor(app);boolean hover=mx>=x&&mx<x+bw-2&&my>=dh()-24;
   if(hover)DesktopUi.box(g,x,dh()-23,bw-3,21,BUTTON_BODY);
   g.renderItem(shortcut.stack(),x+(bw-16)/2,dh()-21);
   if(windows.stream().anyMatch(a->a.app==app))g.fill(x+5,dh()-3,x+bw-7,dh()-1,StudioUi.COPPER);
   hits.add(new Hit(null,x,dh()-24,bw-2,23,"app:"+app.name(),shortcut.label(),()->launch(app)));
   if(hover)g.renderTooltip(font,Component.literal(shortcut.label()),mx,my);
  }
 }
 private boolean personalContext(ComputerEntity c){
  return c!=null&&minecraft!=null&&minecraft.player!=null&&minecraft.level!=null&&minecraft.getConnection()!=null
      &&c.getLevel()==minecraft.level&&minecraft.player.containerMenu==menu&&menu.stillValid(minecraft.player);
 }
 private String personalWorld(UUID player){
  try{
   var integrated=minecraft.getSingleplayerServer();
   if(integrated!=null)return MediaCollectionIdentity.local(integrated.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toRealPath(),player);
   var server=minecraft.getCurrentServer();
   return MediaCollectionIdentity.remote(server==null?null:server.ip,player);
  }catch(java.io.IOException|RuntimeException ignored){return null;}
 }
 private void ensureRecent(ComputerEntity c){
  if(!personalContext(c)){
   recent=null;appearance=null;recentLevel=null;recentConnection=null;recentPlayer=recentComputer=null;
   if(overlay instanceof RecentAppsScreen||overlay instanceof DesktopAppearanceScreen||overlay instanceof DesktopShortcutScreen)overlay=null;
   return;
  }
  if(!c.powered&&overlay instanceof RecentAppsScreen)overlay=null;
  var player=minecraft.player.getUUID();
  if(recent!=null&&recentLevel==minecraft.level&&recentConnection==minecraft.getConnection()
      &&player.equals(recentPlayer)&&c.id.equals(recentComputer))return;
  if(overlay instanceof RecentAppsScreen||overlay instanceof DesktopAppearanceScreen||overlay instanceof DesktopShortcutScreen)overlay=null;
  for(var w:windows)w.recentPending=false;
  recentLevel=minecraft.level;recentConnection=minecraft.getConnection();recentPlayer=player;recentComputer=c.id;
  var root=minecraft.gameDirectory.toPath().resolve("config/custommusic");
  String world=personalWorld(player),dimension=minecraft.level.dimension().location().toString();
  recent=new RecentApplications(DesktopLocalFile.scoped(root.resolve("recent-apps"),world,dimension,player,c.id));
  appearance=new DesktopAppearance(DesktopLocalFile.scoped(root.resolve("desktop-appearance"),world,dimension,player,c.id));
  taskbarPage=0;
 }
 private void rememberRecent(RecentApplications.App app){
  var c=menu.computer();if(!personalContext(c)||!c.powered||minecraft.screen!=this)return;
  ensureRecent(c);if(recent!=null)recent.opened(app,true);
 }
 private void rememberWindow(DesktopWindow w){
  if(!windows.contains(w)||w.minimized)return;
  if(w.app==App.BROWSER||w.app==App.MUSIC||w.app==App.VIDEO){
   w.recentPending=w.browser!=null&&!w.browser.hasBrowser();
   if(w.browser==null||w.recentPending)return;
  }
  if(w.app==App.FILES&&drive==null)return;
  w.recentPending=false;rememberRecent(RecentApplications.App.valueOf(w.app.name()));
 }
 private void openRecentApps(){
  var c=menu.computer();if(!personalContext(c)||!c.powered||overlay!=null)return;
  ensureRecent(c);var history=recent;if(history==null)return;
  showOverlay(new RecentAppsScreen(history,app->{
   var current=menu.computer();ensureRecent(current);
   if(!(overlay instanceof RecentAppsScreen)||history!=recent||!personalContext(current)||!current.powered)return;
   overlay=null;if(app==RecentApplications.App.GUIDE)openGuide();else launch(App.valueOf(app.name()));
  },()->{for(var w:windows)w.recentPending=false;},()->overlay=null));
 }
 /** The menu may arrive before its block entity/update tag. Bind when the real device is available. */
 private void ensureDesktopProfile(ComputerEntity c){if(c==null||minecraft==null||minecraft.player==null||minecraft.level==null)return;if(desktop!=null&&c.id.equals(desktopComputer))return;String server=minecraft.getCurrentServer()==null?"singleplayer:"+minecraft.level.dimension().location():minecraft.getCurrentServer().ip;String key=UUID.nameUUIDFromBytes((server+":"+minecraft.player.getUUID()+":"+c.id).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();desktop=new DesktopProfile(minecraft.gameDirectory.toPath().resolve("config/custommusic/desktops/"+key+".json"));desktopComputer=c.id;desktopPage=0;}
 private DesktopProfile.Shortcut shortcutFor(App app){return desktop==null?new DesktopProfile.Shortcut(app.name(),"",DesktopProfile.icon(app.name()),""):desktop.rows().stream().filter(r->r.app().equals(app.name())).findFirst().orElse(new DesktopProfile.Shortcut(app.name(),"",DesktopProfile.icon(app.name()),""));}
 private void showOverlay(net.minecraft.client.gui.screens.Screen screen){desktopKeyboardMode=false;desktopFocus.clear();hits.clear();overlay=screen;var w=top();if(w!=null&&w.browser!=null)w.browser.relinquishInputFocus();overlay.init(minecraft,width,height);}
 public void openWebWall(net.minecraft.core.BlockPos target){showOverlay(new WebControlScreen(target,()->overlay=null));}
 public void openServerStorage(){showOverlay(new StoragePanel(menu.pos,true,()->overlay=null));}
 private void openServerStatus(){var c=menu.computer();if(c!=null&&c.powered&&minecraft.player!=null&&menu.stillValid(minecraft.player)&&c.canView(minecraft.player))showOverlay(new ServerStatusScreen(this,menu,c));}
 boolean isServerStatusActive(ServerStatusScreen status){return overlay==status;}
 void serverStatusReply(ServerStatusNetwork.Snapshot data){if(overlay instanceof ServerStatusScreen status)status.accept(data);}
 void closeServerStatus(ServerStatusScreen status){if(overlay==status){status.removed();overlay=null;}}
 private void openNetworkMap(){var c=menu.computer();if(c!=null&&minecraft.player!=null&&menu.stillValid(minecraft.player)&&c.canView(minecraft.player))showOverlay(new MediaNetworkMapScreen(this,menu,c));}
 boolean isNetworkMapActive(MediaNetworkMapScreen map){return overlay==map;}
 void networkMapReply(MediaNetworkMapNetwork.Snapshot data){if(overlay instanceof MediaNetworkMapScreen map)map.accept(data);else if(overlay instanceof SetupLessonScreen lesson)lesson.accept(data);}
 private void openSetupLesson(){var c=menu.computer();if(overlay==null&&c!=null&&c.powered&&minecraft.player!=null&&menu.stillValid(minecraft.player)&&c.canView(minecraft.player))showOverlay(new SetupLessonScreen(this,menu,c));}
 boolean isSetupLessonActive(SetupLessonScreen lesson){return overlay==lesson;}
 void closeSetupLesson(SetupLessonScreen lesson){if(overlay==lesson){lesson.removed();overlay=null;}}
 void inspectSetupExample(SetupLessonScreen lesson,int step){
  var c=menu.computer();if(overlay!=lesson||c==null||!c.powered||minecraft.player==null||!menu.stillValid(minecraft.player)||!c.canView(minecraft.player))return;
  closeSetupLesson(lesson);var map=new MediaNetworkMapScreen(this,menu,c);map.followLessonStep(step);showOverlay(map);
 }
 void closeNetworkMap(MediaNetworkMapScreen map){if(overlay==map){map.removed();overlay=null;}}
 void openOutputGroups(MediaNetworkMapScreen map){var c=menu.computer();if(overlay==map&&c!=null&&c.powered&&minecraft.player!=null&&menu.stillValid(minecraft.player)&&c.canView(minecraft.player)&&c.allowed(minecraft.player)){map.removed();showOverlay(new NamedOutputGroupScreen(this,menu,c));}}
 void openAnnouncement(NamedOutputGroupScreen g){var c=menu.computer();if(overlay==g&&c!=null&&c.powered&&minecraft.player!=null&&menu.stillValid(minecraft.player)&&c.allowed(minecraft.player)&&c.canSettings(minecraft.player)){g.removed();showOverlay(new AnnouncementSelectionScreen(this,menu,c));}}
 boolean announcing(AnnouncementSelectionScreen s){return overlay==s;}
 void announcementReply(AnnouncementSelectionNetwork.Reply r){if(overlay instanceof AnnouncementSelectionScreen s)s.accept(r);}
 void closeAnnouncement(AnnouncementSelectionScreen s){if(overlay==s){s.removed();overlay=null;var c=menu.computer();if(c!=null&&c.powered&&minecraft.player!=null&&menu.stillValid(minecraft.player)&&c.allowed(minecraft.player))showOverlay(new NamedOutputGroupScreen(this,menu,c));}}
 boolean isOutputGroupsActive(NamedOutputGroupScreen groups){return overlay==groups;}
 void outputGroupReply(NamedOutputGroupNetwork.Snapshot data){if(overlay instanceof NamedOutputGroupScreen groups)groups.accept(data);}
 void closeOutputGroups(NamedOutputGroupScreen groups){if(overlay==groups){groups.removed();overlay=null;openNetworkMap();}}
 void openVirtualSwitch(MediaNetworkMapScreen map){var c=menu.computer();if(overlay==map&&c!=null&&c.powered&&minecraft.player!=null&&menu.stillValid(minecraft.player)&&c.canView(minecraft.player)&&c.allowed(minecraft.player)&&c.canSettings(minecraft.player)){map.removed();showOverlay(new VirtualSwitchScreen(this,menu,c));}}
 boolean isVirtualSwitchActive(VirtualSwitchScreen panel){return overlay==panel;}
 void virtualSwitchReply(VirtualSwitchNetwork.Reply data){if(overlay instanceof VirtualSwitchScreen panel)panel.accept(data);}
 void closeVirtualSwitch(VirtualSwitchScreen panel){if(overlay==panel){panel.removed();overlay=null;openNetworkMap();}}
 void openNetworkTemplates(NamedOutputGroupScreen groups){var c=menu.computer();if(overlay==groups&&c!=null&&c.powered&&minecraft.player!=null&&menu.stillValid(minecraft.player)&&c.canView(minecraft.player)&&c.allowed(minecraft.player)&&c.canSettings(minecraft.player)){groups.removed();showOverlay(new NetworkTemplateScreen(this,menu,c));}}
 boolean isNetworkTemplatesActive(NetworkTemplateScreen templates){return overlay==templates;}
 void networkTemplateReply(NetworkTemplateNetwork.Snapshot data){if(overlay instanceof NetworkTemplateScreen templates)templates.accept(data);}
 void closeNetworkTemplates(NetworkTemplateScreen templates){if(overlay==templates){templates.removed();overlay=null;var c=menu.computer();if(c!=null&&c.powered&&minecraft.player!=null&&menu.stillValid(minecraft.player)&&c.allowed(minecraft.player))showOverlay(new NamedOutputGroupScreen(this,menu,c));}}


 boolean mediaSearchOpen(MediaSearchScreen s){return overlay==s;}
 void closeMediaSearch(MediaSearchScreen s){if(overlay==s)overlay=null;}
 void mediaSearchReply(UnifiedMediaSearchNetwork.Result r){if(overlay instanceof MediaSearchScreen s)s.accept(r);else if(overlay instanceof VideoBookmarkPanel panel)panel.accept(r);}
 boolean privateMediaOpen(PrivateMediaOverlay screen){return overlay==screen;}
 void openSharedCollections(MediaSearchScreen from,String name,List<UnifiedMediaSearch.Ref> refs,UnifiedMediaSearch.Ref selected){
  var c=menu.computer();if(overlay!=from||c==null||!c.powered||!menu.stillValid(minecraft.player)||!c.allowed(minecraft.player))return;
  from.onClose();showOverlay(new SharedCollectionPanel(this,menu,c,name,refs,selected));
 }
 void openVideoBookmarks(MediaSearchScreen from,UnifiedMediaSearch.Ref video){
  var c=menu.computer();if(overlay!=from||c==null||!c.powered||!menu.stillValid(minecraft.player)||!c.allowed(minecraft.player))return;
  from.onClose();showOverlay(new VideoBookmarkPanel(this,menu,c,video));
 }
 void closePrivateMedia(PrivateMediaOverlay panel,boolean back){
  if(overlay!=panel)return;overlay=null;var c=menu.computer();
  if(back&&c!=null&&c.powered&&minecraft.player!=null&&menu.stillValid(minecraft.player)&&c.allowed(minecraft.player))showOverlay(new MediaSearchScreen(this,menu,c));
 }
 void sharedCollectionReply(SharedCollectionNetwork.Result r){if(overlay instanceof SharedCollectionPanel panel)panel.accept(r);}
 boolean spaceOpen(PublicationSpaceScreen s){return overlay==s;}
 void closeSpace(PublicationSpaceScreen s){if(overlay==s)overlay=null;}
 void spaceReply(PublicationSpaceNetwork.Result r){if(overlay instanceof PublicationSpaceScreen s)s.accept(r);}
 public void storageReply(ServerStorageNetwork.Reply r){if(overlay instanceof StoragePanel panel)panel.receive(r);}
 private void customize(){
  var c=menu.computer();if(!personalContext(c))return;
  ensureDesktopProfile(c);ensureRecent(c);
  if(desktop!=null)showOverlay(new DesktopShortcutScreen(desktop,this::openDesktopAppearance,()->overlay=null,this::performanceStats));
 }
 private void openDesktopAppearance(){
  var c=menu.computer();ensureRecent(c);
  if(!personalContext(c)||appearance==null||!(overlay instanceof DesktopShortcutScreen))return;
  showOverlay(new DesktopAppearanceScreen(appearance,c.theme,()->{
   if(overlay instanceof DesktopAppearanceScreen){overlay=null;customize();}
  }));
 }
 private void openGuide(){var guide=new GuideScreen(()->overlay=null);showOverlay(guide);guide.openComputer();rememberRecent(RecentApplications.App.GUIDE);}
 private void openAccessibility(){showOverlay(new UiAccessibilityScreen(()->overlay=null,this::showOverlay));}
 private void runShortcut(DesktopProfile.Shortcut row){if(row.app().equals("WEB"))launchBrowser(row.url());else if(row.app().equals("GUIDE"))openGuide();else try{launch(App.valueOf(row.app()));}catch(IllegalArgumentException ignored){}}
 private void drawShortcuts(GuiGraphics g,int mx,int my){if(desktop==null)return;int cols=Math.max(1,dw()/78),rows=Math.max(1,(dh()-75)/64),per=cols*rows;var list=desktop.rows();desktopPage=Math.clamp(desktopPage,0,Math.max(0,(list.size()-1)/per));for(int n=0;n<per&&desktopPage*per+n<list.size();n++){var row=list.get(desktopPage*per+n);int x=8+(n/rows)*78,y=39+(n%rows)*64;boolean hover=mx>=x&&mx<x+70&&my>=y&&my<y+59;if(hover)DesktopUi.box(g,x,y,70,59,0x60b47e4d);DesktopUi.box(g,x+17,y+2,36,34,WINDOW_HEADER_RIM);DesktopUi.box(g,x+18,y+3,34,32,DesktopUi.SURFACE);g.renderItem(row.stack(),x+27,y+11);String label=font.plainSubstrByWidth(row.label(),68);g.drawString(font,label,x+(70-font.width(label))/2,y+42,StudioUi.INK,true);if(font.width(row.label())>68)clippedCaptions.add(new ClippedCaption(null,x,y+42,70,font.lineHeight,Component.literal(row.label())));hits.add(new Hit(null,x,y,70,59,"shortcut:"+row.app()+":"+row.url()+":"+row.label(),row.label(),()->runShortcut(row)));}if(list.size()>per){button(g,null,dw()-66,dh()-47,28,"←",()->desktopPage=Math.max(0,desktopPage-1));button(g,null,dw()-34,dh()-47,28,"→",()->desktopPage++);}}
 public void returnBrowser(App app,BrowserScreen browser){var c=menu.computer();if(c!=null)BrowserSessionCache.take(c.id);var w=new DesktopWindow(app,8,30,dw()-16,dh()-58);clamp(w);windows.add(w);w.browser=browser;browser.rebindClose(()->close(w));browser.init(minecraft,w.w-8,w.h-26);browser.setBrowserVisible(true);selectPresentation(app);}

 private void expandBrowser(){var w=top();if(w==null||w.browser==null){launch(App.BROWSER);w=top();}if(w==null||w.browser==null)return;var browser=w.browser;var app=w.app;var c=menu.computer();browser.rebindClose(null);minecraft.setScreen(new ExpandedBrowserScreen(this,app,browser));}
 private void renderWindow(GuiGraphics g,DesktopWindow w,int mx,int my,float partial,boolean skipContent){
  DesktopUi.panel(g,w.x,w.y,w.w,w.h,DesktopUi.SURFACE);
  g.fill(w.x+2,w.y+2,w.x+w.w-2,w.y+22,WINDOW_HEADER);
  g.fill(w.x+2,w.y+2,w.x+w.w-2,w.y+3,WINDOW_HEADER_RIM);
  g.fill(w.x+2,w.y+21,w.x+w.w-2,w.y+22,WINDOW_HEADER_RIM);
  caption(g,w,Component.literal(shortcutFor(w.app).label()),w.x+9,w.y+7,w.w-54,DesktopUi.INK);
  DesktopUi.box(g,w.x+w.w-40,w.y+2,19,19,0xffb48d68);
  DesktopUi.box(g,w.x+w.w-39,w.y+3,17,17,0xfff0e3d4);
  DesktopUi.box(g,w.x+w.w-21,w.y+2,19,19,0xffad765c);
  DesktopUi.box(g,w.x+w.w-20,w.y+3,17,17,0xfff0d6c6);
  StudioUi.centeredLabel(g,font,Component.literal("_"),w.x+w.w-30,w.y+6,13,DesktopUi.COPPER);
  StudioUi.centeredLabel(g,font,Component.literal("×"),w.x+w.w-11,w.y+6,13,0xff8b342d);
  g.fill(w.x+w.w-7,w.y+w.h-7,w.x+w.w-3,w.y+w.h-3,DesktopUi.COPPER);
  // Preserve chrome, rounded corners and shadow. Only the entirely covered
  // scissored interior is omitted; partially visible views still draw normally.
  hits.add(new Hit(w,w.x+w.w-40,w.y+2,19,19,"minimize",shortcutFor(w.app).label()+" _",()->{w.minimized=true;layoutDirty=true;}));
  hits.add(new Hit(w,w.x+w.w-21,w.y+2,19,19,"close","× "+shortcutFor(w.app).label(),()->close(w)));
  if(skipContent)return;
  int x=w.x+10,y=w.y+28,usable=w.w-20;
  g.enableScissor(w.x+4,w.y+22,w.x+w.w-4,w.y+w.h-4);
  if(w.browser!=null){g.pose().pushPose();g.pose().translate(w.x+4,w.y+22,0);w.browser.render(g,mx-w.x-4,my-w.y-22,partial);g.pose().popPose();}
  else if(w.app==App.SYSTEM){var c=menu.computer();String title=c==null?"":c.music.getString("Title");g.drawString(font,font.plainSubstrByWidth(title.isEmpty()?tr(c!=null&&c.music.contains("Volume")?"empty_disc":"no_source").getString():title,usable),x,y,0xff347866,false);boolean playing=c!=null&&c.music.getBoolean("Playing");g.drawString(font,tr(playing?"playing":"paused"),x,y+18,DesktopUi.MUTED,false);int small=(usable-8)/3;button(g,w,x,y+40,small,"|<",()->command(11));button(g,w,x+small+4,y+40,small,Component.translatable("shared.custommusic.play").getString(),()->command(24));button(g,w,x+2*(small+4),y+40,small,">|",()->command(12));button(g,w,x,y+63,(usable-4)/2,tr("rewind").getString(),()->command(16));button(g,w,x+(usable+4)/2,y+63,(usable-4)/2,tr("forward").getString(),()->command(17));button(g,w,x,y+86,small,"−",()->command(13));caption(g,w,tr("volume",c==null?0:c.music.getInt("Volume")),x+small+6,y+91,small-4,DesktopUi.INK);button(g,w,x+2*(small+4),y+86,small,"+",()->command(14));button(g,w,x,y+109,small,"−",()->command(18));caption(g,w,tr("bass",c==null?0:c.music.getInt("Bass")),x+small+6,y+114,small-4,DesktopUi.INK);button(g,w,x+2*(small+4),y+109,small,"+",()->command(19));button(g,w,x,y+132,small,Component.translatable("shared.custommusic.pause").getString(),()->command(25));button(g,w,x+small+4,y+132,small,Component.translatable("shared.custommusic.stop").getString(),()->command(26));button(g,w,x+2*(small+4),y+132,small,tr(c==null||!c.music.contains("Volume")?"refresh":"next_source").getString(),()->command(c==null||!c.music.contains("Volume")?1:15));}
  else if(w.app==App.DEVICES){var c=menu.computer();int count=c==null?0:c.devices.size(),rows=Math.max(1,(w.h-100)/18);devicePage=Math.clamp(devicePage,0,Math.max(0,(count-1)/rows));int mapWidth=Math.min(116,usable/2);g.drawString(font,font.plainSubstrByWidth(tr("devices",count).getString(),usable-mapWidth-4),x,y+4,0xff347866,false);button(g,w,x+usable-mapWidth,y,mapWidth,Component.translatable("topology.custommusic.open").getString(),this::openNetworkMap);button(g,w,x,y+20,usable,SetupLessonScreen.tr("title").getString()+" [F1]",this::openSetupLesson);for(int i=0;i<rows&&devicePage*rows+i<count;i++){var row=c.devices.getCompound(devicePage*rows+i);var pos=net.minecraft.core.BlockPos.of(row.getLong("Pos"));String label=Component.translatable(row.getString("Name")).getString()+"  "+pos.getX()+", "+pos.getY()+", "+pos.getZ();g.drawString(font,font.plainSubstrByWidth(label,usable),x,y+39+i*18,DesktopUi.INK,false);}button(g,w,x,w.y+w.h-25,40,"<",()->devicePage=Math.max(0,devicePage-1));button(g,w,x+44,w.y+w.h-25,usable-88,tr("refresh").getString(),()->command(1));button(g,w,x+usable-40,w.y+w.h-25,40,">",()->devicePage++);}
  else if(w.app==App.SETTINGS){g.drawString(font,tr("home"),x,y,DesktopUi.INK,false);home.setX(x);home.setY(y+17);home.setWidth(usable);home.render(g,mx,my,partial);keyboardField(w,home,tr("home").getString());button(g,w,x,y+42,usable,tr("save").getString(),this::saveHome);int half=(usable-4)/2;button(g,w,x,y+68,half,tr("theme").getString(),()->command(2));button(g,w,x+half+4,y+68,usable-half-4,ServerStatusScreen.tr("open").getString(),this::openServerStatus);button(g,w,x,y+91,usable,UiAccessibilityScreen.tr("title").getString(),this::openAccessibility);if(!notice.isEmpty()&&w.h>=160)g.drawString(font,font.plainSubstrByWidth(notice,usable),x,y+114,0xff347866,false);}
  else if(w.app==App.FILES){renderFiles(g,w,mx,my);}
  else if(w.app==App.VIDEO){g.drawWordWrap(font,tr("future_video"),x,y,usable,DesktopUi.MUTED);g.drawWordWrap(font,tr("video_interface"),x,y+55,usable,0xff347866);}
  g.disableScissor();
 }
 private DesktopWindow under(double x,double y){for(int i=windows.size()-1;i>=0;i--)if(windows.get(i).contains(x,y))return windows.get(i);return null;}
 @Override public boolean mouseClicked(double x,double y,int b){ensureRecent(menu.computer());if(overlay!=null)return overlay.mouseClicked(x,y,b);desktopKeyboardMode=false;desktopFocus.clear();x=desktopViewport.logical(x);y=desktopViewport.logical(y);if(b==1&&under(x,y)==null){customize();return true;}
  if(y>=dh()-23){for(int i=hits.size()-1;i>=0;i--){var h=hits.get(i);if(h.window==null&&h.contains(x,y)){h.action.run();return true;}}return true;}
  DesktopWindow w=under(x,y);if(w!=null){windows.remove(w);windows.add(w);layoutDirty=true;selectPresentation(w.app);if(y<w.y+22){if(x>=w.x+w.w-21){close(w);return true;}if(x>=w.x+w.w-40){w.minimized=true;layoutDirty=true;return true;}dragging=w;grabX=x-w.x;grabY=y-w.y;return true;}if(x>w.x+w.w-12&&y>w.y+w.h-12){resizing=w;return true;}if(w.browser!=null)return w.browser.mouseClicked(x-w.x-4,y-w.y-22,b);if(w.app==App.FILES&&!publishedView){
    boolean nameClicked=fileName.mouseClicked(x,y,b),urlClicked=fileUrl.mouseClicked(x,y,b);
    if(nameClicked)fileUrl.setFocused(false);
    if(urlClicked)fileName.setFocused(false);
    if(nameClicked||urlClicked)return true;
    fileName.setFocused(false);fileUrl.setFocused(false);
   }
   if(w.app==App.SETTINGS&&home.mouseClicked(x,y,b))return true;for(int i=hits.size()-1;i>=0;i--){var h=hits.get(i);if(h.window==w&&h.contains(x,y)){h.action.run();return true;}}return true;}
  for(int i=hits.size()-1;i>=0;i--){var h=hits.get(i);if(h.window==null&&h.contains(x,y)){h.action.run();return true;}}return true;
 }
 @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){if(overlay!=null)return overlay.mouseDragged(x,y,b,dx,dy);x=desktopViewport.logical(x);y=desktopViewport.logical(y);dx=desktopViewport.logical(dx);dy=desktopViewport.logical(dy);if(dragging!=null){layoutDirty=true;dragging.x=(int)(x-grabX);dragging.y=(int)(y-grabY);clamp(dragging);return true;}if(resizing!=null){layoutDirty=true;resizing.w=(int)(x-resizing.x);resizing.h=(int)(y-resizing.y);clamp(resizing);return true;}var w=under(x,y);return w!=null&&w.browser!=null&&w.browser.mouseDragged(x-w.x-4,y-w.y-22,b,dx,dy);}
 @Override public boolean mouseReleased(double x,double y,int b){if(overlay!=null)return overlay.mouseReleased(x,y,b);x=desktopViewport.logical(x);y=desktopViewport.logical(y);dragging=null;sendLayout(true);if(resizing!=null&&resizing.browser!=null)resizing.browser.init(minecraft,resizing.w-8,resizing.h-26);resizing=null;var w=under(x,y);if(w!=null&&w.browser!=null)return w.browser.mouseReleased(x-w.x-4,y-w.y-22,b);return true;}
 @Override public void mouseMoved(double x,double y){if(overlay!=null){overlay.mouseMoved(x,y);return;}x=desktopViewport.logical(x);y=desktopViewport.logical(y);var w=under(x,y);if(w!=null&&w.browser!=null)w.browser.mouseMoved(x-w.x-4,y-w.y-22);}
 @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){if(overlay!=null)return overlay.mouseScrolled(x,y,horizontal,vertical);x=desktopViewport.logical(x);y=desktopViewport.logical(y);var w=under(x,y);return w!=null&&w.browser!=null&&w.browser.mouseScrolled(x-w.x-4,y-w.y-22,horizontal,vertical);}
 private DesktopWindow top(){for(int i=windows.size()-1;i>=0;i--)if(!windows.get(i).minimized)return windows.get(i);return null;}
 private void keyboardField(DesktopWindow w,EditBox field,String label){
  hits.add(new Hit(w,field.getX(),field.getY(),field.getWidth(),field.getHeight(),"field:"+label,label,()->{
   desktopKeyboardMode=false;desktopFocus.clear();clearDesktopTextFocus();field.setFocused(true);
  }));
 }
 private void clearDesktopTextFocus(){if(home!=null)home.setFocused(false);if(fileName!=null)fileName.setFocused(false);if(fileUrl!=null)fileUrl.setFocused(false);}
 private List<Hit> visibleKeyboardHits(){
  var top=top();var valid=new ArrayList<Hit>();
  for(var h:hits){
   if(h.width<=0||h.height<=0||h.x<0||h.y<0||h.x+h.width>dw()||h.y+h.height>dh())continue;
   if(h.window!=null){
    var w=h.window;if(w!=top||w.minimized||h.x<w.x+2||h.y<w.y+2||h.x+h.width>w.x+w.w-2||h.y+h.height>w.y+w.h-4)continue;
   }else if(under(h.x+h.width/2.0,h.y+h.height/2.0)!=null)continue;
   valid.add(h);
  }
  return valid;
 }
 private void moveDesktopFocus(int direction){
  var rows=visibleKeyboardHits();var key=desktopFocus.move(rows.stream().map(Hit::focusKey).toList(),direction);
  if(key!=null)rows.stream().filter(h->h.focusKey().equals(key)).findFirst().ifPresent(h->minecraft.getNarrator().sayNow(Component.literal(h.label)));
 }
 private void renderDesktopFocus(GuiGraphics g){
  if(!desktopKeyboardMode)return;
  var rows=visibleKeyboardHits();var key=desktopFocus.current(rows.stream().map(Hit::focusKey).toList());
  if(key==null)return;
  g.flush();g.pose().pushPose();try{g.pose().translate(0,0,400*windows.size()+500);StudioUi.keyboardFocus(g,key.x(),key.y(),key.w(),key.h());}finally{g.pose().popPose();}
 }
 private boolean activateDesktopFocus(){
  if(!personalContext(menu.computer()))return true;
  var rows=visibleKeyboardHits();var key=desktopFocus.current(rows.stream().map(Hit::focusKey).toList());
  if(key!=null){var h=rows.stream().filter(v->v.focusKey().equals(key)).findFirst().orElse(null);desktopFocus.clear();if(h!=null){hits.clear();h.action.run();}}
  return true;
 }
 @Override public boolean keyPressed(int key,int scan,int mods){ensureRecent(menu.computer());if(overlay!=null)return overlay.keyPressed(key,scan,mods);if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_F10&&(mods&org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL)!=0){openAccessibility();return true;}var w=top();
  if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_F6){desktopKeyboardMode=!desktopKeyboardMode;desktopFocus.clear();clearDesktopTextFocus();if(w!=null&&w.browser!=null)w.browser.relinquishInputFocus();if(desktopKeyboardMode)moveDesktopFocus(1);return true;}
  boolean textFocused=home!=null&&home.isFocused()||fileName!=null&&fileName.isFocused()||fileUrl!=null&&fileUrl.isFocused();
  if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_TAB&&(desktopKeyboardMode||!textFocused&&(w==null||w.browser==null))){desktopKeyboardMode=true;moveDesktopFocus((mods&org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT)!=0?-1:1);return true;}
  if(desktopKeyboardMode){if(key==257||key==335||key==32)return activateDesktopFocus();if(key==256){desktopKeyboardMode=false;desktopFocus.clear();return true;}return true;}
  if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_F1&&w!=null&&w.app==App.DEVICES){openSetupLesson();return true;}
  if(key==256&&w!=null&&(w.app==App.VIDEO||w.app==App.MUSIC)){
   if(w.browser!=null)w.browser.relinquishInputFocus();
   dragging=null;resizing=null;onClose();return true;
  }
  if(w!=null&&w.browser!=null)return w.browser.keyPressed(key,scan,mods);if(w!=null&&w.app==App.FILES&&!publishedView&&key!=256){if(fileName.isFocused())return fileName.keyPressed(key,scan,mods)||fileName.canConsumeInput();if(fileUrl.isFocused())return fileUrl.keyPressed(key,scan,mods)||fileUrl.canConsumeInput();}
  if(w!=null&&w.app==App.SETTINGS&&home.isFocused()&&key!=256)return home.keyPressed(key,scan,mods)||home.canConsumeInput();if(key==256&&w!=null){close(w);return true;}return super.keyPressed(key,scan,mods);}
 @Override public boolean keyReleased(int key,int scan,int mods){if(overlay!=null)return overlay.keyReleased(key,scan,mods);if(desktopKeyboardMode)return true;var w=top();return w!=null&&w.browser!=null&&w.browser.keyReleased(key,scan,mods);}
 @Override public boolean charTyped(char c,int mods){if(overlay!=null)return overlay.charTyped(c,mods);if(desktopKeyboardMode)return true;var w=top();if(w!=null&&w.browser!=null)return w.browser.charTyped(c,mods);return w!=null&&((w.app==App.FILES&&!publishedView&&(fileName.isFocused()?fileName.charTyped(c,mods):fileUrl.isFocused()&&fileUrl.charTyped(c,mods)))||(w.app==App.SETTINGS&&home.charTyped(c,mods)));}
 @Override public boolean isPauseScreen(){return false;}
 @Override public void removed(){if(overlay instanceof ServerStatusScreen status)closeServerStatus(status);else if(overlay instanceof MediaNetworkMapScreen map)closeNetworkMap(map);else if(overlay instanceof NamedOutputGroupScreen groups){groups.removed();overlay=null;}else if(overlay instanceof SetupLessonScreen lesson)closeSetupLesson(lesson);else if(overlay instanceof VirtualSwitchScreen panel){panel.removed();overlay=null;}else if(overlay instanceof MediaSearchScreen search)search.onClose();else if(overlay instanceof PrivateMediaOverlay panel){panel.removed();overlay=null;}else if(overlay instanceof NetworkTemplateScreen templates){templates.removed();overlay=null;}else if(overlay instanceof AnnouncementSelectionScreen ann){ann.removed();overlay=null;}if(uploadFile!=null)cancelPublication();else publicationUiAttached=false;MouseCaptureGuard.arm();sendLayout(true);DesktopLocalCapture.screenClosed();detachWindows();super.removed();}
}
