package ru.custommusic.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;
import java.util.EnumMap;
import java.util.ArrayList;

/** Local form; never sent to the server or included in a shared Chromium frame. */
public final class BrowserNetworkScreen extends Screen {
 private final Runnable close;
 private final String initialTarget;
 private EditBox host,port,user,pass,connect,idle,target,dnsServers,dnsHost;
 private BrowserDns.Mode dnsMode;
 private final ArrayList<AbstractWidget> proxyWidgets=new ArrayList<>(),dnsWidgets=new ArrayList<>();
 private boolean dnsTab,buildingDns,dnsTesting;
 private Button proxyTabButton,dnsTabButton,dnsSystem,dnsCustom,dnsTest;
 private BrowserNetwork.Mode mode;
 private final EnumMap<BrowserNetwork.Mode,Button> modes=new EnumMap<>(BrowserNetwork.Mode.class);
 private String status="";
 private boolean keepCredentials=true,testing,closed;
 private Button test;
 private int top,left;
 public BrowserNetworkScreen(Runnable close){this(close,"https://www.youtube.com/");}
 public BrowserNetworkScreen(Runnable close,String url){
  super(Component.translatable("browser.net.title"));this.close=close;
  String origin="https://www.youtube.com/";
  try{var u=java.net.URI.create(url);if("https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null)origin=new java.net.URI("https",null,u.getHost(),u.getPort(),"/",null,null).toASCIIString();}catch(Exception ignored){}
  initialTarget=origin;
 }
 private Component tr(String key,Object...args){return Component.translatable("browser.net."+key,args);}
 private EditBox field(int x,int y,int w,String key,String value){var box=new EditBox(font,x,y,w,18,tr(key));box.setMaxLength(255);box.setBordered(false);box.setTextColor(StudioUi.INK);box.setValue(value);form(box);return box;}
 private Button button(int x,int y,int w,Component text,Runnable run){return form(StudioUi.button(text,b->run.run()).bounds(x,y,w,18).build());}
 private <T extends AbstractWidget> T form(T widget){addRenderableWidget(widget);(buildingDns?dnsWidgets:proxyWidgets).add(widget);return widget;}
 private void showTab(boolean dns){dnsTab=dns;for(var widget:proxyWidgets){widget.visible=!dns;if(dns)widget.setFocused(false);}for(var widget:dnsWidgets){widget.visible=dns;if(!dns)widget.setFocused(false);}proxyTabButton.active=dns;dnsTabButton.active=!dns;setFocused(null);}
 @Override protected void init(){
  // A GUI-scale or window resize must not discard an unfinished proxy form.
  String[] draft=host==null?null:new String[]{host.getValue(),port.getValue(),user.getValue(),pass.getValue(),connect.getValue(),idle.getValue(),target.getValue()};
  String[] dnsDraft=dnsServers==null?null:new String[]{dnsServers.getValue(),dnsHost.getValue()};
  left=Math.max(4,(width-360)/2);top=10;modes.clear();proxyWidgets.clear();dnsWidgets.clear();buildingDns=false;
  var s=BrowserNetwork.DEFAULT;
  try{s=BrowserNetwork.get().settings();if(draft==null){if(!BrowserNetwork.get().error().isEmpty())status=tr("error",tr("cause."+BrowserNetwork.get().error())).getString();else if(BrowserNetwork.get().hasCredentials())status=tr("credentials_kept").getString();}}catch(Exception e){status=tr("error","listener").getString();}
  if(draft==null){mode=s.mode();dnsMode=s.dns().mode();}
  proxyTabButton=addRenderableWidget(StudioUi.button(tr("proxy_tab"),b->showTab(false)).bounds(left+182,top-4,72,18).build());
  dnsTabButton=addRenderableWidget(StudioUi.button(Component.literal("DNS"),b->showTab(true)).bounds(left+262,top-4,72,18).build());
  int x=left+6;
  for(var value:BrowserNetwork.Mode.values()){var chosen=value;modes.put(value,button(x,top+18,62,Component.literal(value.name()),()->{mode=chosen;updateMode();status=tr("pending").getString();}));x+=67;}
  button(left+6,top+42,160,tr("paste_proxy"),this::pasteProxy);
  button(left+174,top+42,160,tr("clear_credentials"),()->{user.setValue("");pass.setValue("");keepCredentials=false;status=tr("credentials_clear_pending").getString();});
  host=field(left+6,top+78,220,"host",draft==null?s.host():draft[0]);
  port=field(left+236,top+78,98,"port",draft==null?String.valueOf(s.port()):draft[1]);
  user=field(left+6,top+114,160,"user",draft==null?"":draft[2]);
  pass=field(left+174,top+114,160,"pass",draft==null?"":draft[3]);
  pass.setFormatter((v,i)->net.minecraft.util.FormattedCharSequence.forward("•".repeat(v.length()),net.minecraft.network.chat.Style.EMPTY));
  connect=field(left+6,top+150,160,"connect",draft==null?String.valueOf(s.connectMs()/1000):draft[4]);
  idle=field(left+174,top+150,160,"idle",draft==null?String.valueOf(s.idleMs()/1000):draft[5]);
  target=field(left+6,top+186,220,"target",draft==null?initialTarget:draft[6]);target.setMaxLength(2048);
  button(left+236,top+186,98,Component.literal("Google"),()->target.setValue("https://www.google.com/"));
  button(left+6,top+214,100,tr("apply"),this::apply);
  test=button(left+114,top+214,112,tr("test"),this::probe);test.active=!testing;
  button(left+234,top+214,100,tr("back"),this::onClose);updateMode();
  buildingDns=true;
  dnsSystem=button(left+6,top+18,160,tr("dns_system"),()->{dnsMode=BrowserDns.Mode.SYSTEM;updateDns();status=tr("pending").getString();});
  dnsCustom=button(left+174,top+18,160,tr("dns_custom"),()->{dnsMode=BrowserDns.Mode.CUSTOM;updateDns();status=tr("pending").getString();});
  dnsServers=field(left+6,top+66,334,"dns_servers",dnsDraft==null?String.join(", ",s.dns().servers()):dnsDraft[0]);dnsServers.setMaxLength(512);dnsServers.setHint(tr("dns_example"));
  String domain="www.google.com";try{var u=java.net.URI.create(initialTarget);if(u.getHost()!=null)domain=u.getHost();}catch(IllegalArgumentException ignored){}
  dnsHost=field(left+6,top+102,220,"dns_domain",dnsDraft==null?domain:dnsDraft[1]);dnsHost.setMaxLength(253);
  dnsTest=button(left+236,top+102,98,tr("dns_test"),this::probeDns);
  button(left+6,top+136,160,tr("apply"),this::apply);button(left+174,top+136,160,tr("back"),this::onClose);
  updateDns();updateTestButtons();showTab(dnsTab);
 }
 private void updateMode(){
  for(var entry:modes.entrySet()){boolean selected=entry.getKey()==mode;entry.getValue().setMessage(Component.literal((selected?"✓ ":"")+entry.getKey().name()));entry.getValue().active=!selected;}
  boolean manual=mode.manual();
  if(host!=null){host.active=manual;port.active=manual;user.active=pass.active=manual;}
 }
 private void updateDns(){dnsSystem.active=dnsMode!=BrowserDns.Mode.SYSTEM;dnsCustom.active=dnsMode!=BrowserDns.Mode.CUSTOM;dnsServers.active=dnsMode==BrowserDns.Mode.CUSTOM;}
 private void updateTestButtons(){if(test!=null)test.active=!testing&&!dnsTesting;if(dnsTest!=null)dnsTest.active=!testing&&!dnsTesting;}
 private void probeDns(){
  if(testing||dnsTesting)return;
  try{BrowserDns.normalize(dnsHost.getValue());}catch(IllegalArgumentException ex){status=tr("dns_domain_invalid").getString();return;}
  if(!apply())return;dnsTesting=true;updateTestButtons();status=tr("dns_testing").getString();
  try{BrowserNetwork.get().probeDns(dnsHost.getValue()).thenAccept(value->minecraft.execute(()->{dnsTesting=false;if(closed)return;status=value.startsWith("error:")?tr("error",tr("cause."+value.substring(6))).getString():value;updateTestButtons();}));}
  catch(Exception ex){dnsTesting=false;updateTestButtons();status=tr("error","listener").getString();}
 }
 private void pasteProxy(){
  try{var value=ProxyEndpoint.parse(minecraft.keyboardHandler.getClipboard(),mode);mode=value.mode();host.setValue(value.host());port.setValue(String.valueOf(value.port()));user.setValue(value.user());pass.setValue(value.password());keepCredentials=false;updateMode();status=tr("imported").getString();}
  catch(IllegalArgumentException ex){status=tr("proxy_invalid").getString();}
 }
 private boolean apply(){
  try{var s=new BrowserNetwork.Settings(mode,host.getValue(),Integer.parseInt(port.getValue()),Math.multiplyExact(Integer.parseInt(connect.getValue()),1000),Math.multiplyExact(Integer.parseInt(idle.getValue()),1000),dnsMode==BrowserDns.Mode.SYSTEM?BrowserDns.Settings.DEFAULT:BrowserDns.Settings.custom(dnsServers.getValue()));var network=BrowserNetwork.get();network.apply(s,mode.manual()?user.getValue():"",mode.manual()?pass.getValue():"",keepCredentials);
   // Successful Apply moves explicit credentials into the endpoint-scoped
   // in-memory route. Forget the visible draft so changing the endpoint later
   // cannot submit the old credentials as if they had just been entered.
   user.setValue("");pass.setValue("");keepCredentials=true;
   status=tr(network.hasCredentials()?"credentials_kept":"saved").getString();return true;}
  catch(Exception ex){status=tr("dns_servers".equals(ex.getMessage())?"dns_invalid":"invalid").getString();return false;}
 }
 private void probe(){
  if(testing||dnsTesting)return;
  // Validate the target before applying settings and disconnecting existing browser sockets.
  try{var u=java.net.URI.create(target.getValue());if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getFragment()!=null||u.getPort()>65535||u.getPort()==0||u.getPort()< -1)throw new IllegalArgumentException();}
  catch(IllegalArgumentException ex){status=tr("target_invalid").getString();return;}
  if(!apply())return;
  testing=true;updateTestButtons();status=tr("testing").getString();
  try{BrowserNetwork.get().probe(target.getValue()).thenAccept(value->minecraft.execute(()->{testing=false;if(closed)return;status=value.startsWith("error:")?tr("error",tr("cause."+value.substring(6))).getString():tr("result",value).getString();updateTestButtons();}));}
  catch(Exception ex){testing=false;updateTestButtons();status=tr("error","listener").getString();}
 }
 private void label(GuiGraphics g,String key,int x,int y,int w){StudioUi.label(g,font,tr(key),left+x,top+y,w,StudioUi.MUTED);}
 private void fieldFrames(GuiGraphics g){
  for(var box:java.util.List.of(host,port,user,pass,connect,idle,target,dnsServers,dnsHost))if(box.visible){
   int x=box.getX(),y=box.getY(),w=box.getWidth(),h=box.getHeight();
   g.fill(x-2,y-2,x+w+2,y+h+2,box.isFocused()?StudioUi.FOCUS:StudioUi.OUTLINE);
   g.fill(x-1,y-1,x+w+1,y+h+1,StudioUi.INSET);
  }
 }
 private void help(GuiGraphics g,Component text,int x,int y,int w,int maxLines,int color,int mx,int my){
  if(maxLines<1)return;
  StudioUi.wrapLabel(g,font,text,x,y,w,maxLines,color);
  if(font.split(text,w).size()>maxLines&&mx>=x&&mx<x+w&&my>=y&&my<y+maxLines*10)g.renderTooltip(font,text,mx,my);
 }
 @Override public void render(GuiGraphics g,int mx,int my,float partial){
  StudioUi.background(g,width,height);
  // Native form stays separate from the browser surface. Existing masked fields and apply/probe behavior are unchanged.
  StudioUi.label(g,font,title,left+6,top,170,StudioUi.INK);
  int contentWidth=Math.min(334,width-left-12);
  StudioUi.panel(g,left+2,top+15,Math.min(344,width-left-4),dnsTab?143:221);
  fieldFrames(g);
  if(dnsTab){
   label(g,"dns_servers",6,54,334);label(g,"dns_domain",6,90,220);
   for(var widget:renderables)widget.render(g,mx,my,partial);
   StudioUi.panel(g,left+2,top+166,Math.min(344,width-left-4),68);
   help(g,Component.literal(status),left+6,top+176,contentWidth,5,StudioUi.COPPER,mx,my);
   help(g,tr("dns_help"),left+6,top+246,contentWidth,Math.max(1,(height-top-256)/10),StudioUi.MUTED,mx,my);return;
  }
  label(g,"host",6,66,220);label(g,"port",236,66,98);label(g,"user",6,102,160);label(g,"pass",174,102,160);
  label(g,"connect",6,138,160);label(g,"idle",174,138,160);label(g,"target",6,174,220);
  for(var widget:renderables)widget.render(g,mx,my,partial);
  StudioUi.panel(g,left+2,top+236,Math.min(344,width-left-4),35);
  help(g,Component.literal(status),left+6,top+240,contentWidth,3,StudioUi.COPPER,mx,my);
  if(height>330){
   help(g,tr("route_help"),left+6,top+276,contentWidth,4,StudioUi.MUTED,mx,my);
   help(g,tr("privacy"),left+6,top+320,contentWidth,Math.max(1,(height-top-330)/10),StudioUi.MUTED,mx,my);
  }
 }
 @Override public void onClose(){closed=true;user.setValue("");pass.setValue("");close.run();}
 @Override public boolean isPauseScreen(){return false;}
}
