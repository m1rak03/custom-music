package ru.custommusic.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.*;

/** A real off-screen Chromium surface supplied by optional MCEF 2.1.6 for NeoForge 1.21.1. */
public final class BrowserScreen extends Screen {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private int margin(){return presentation?0:4;} private int webTop(){return presentation?0:74;} private int footer(){return presentation?0:16;} private final boolean presentation;
    private final Screen parent;
    private Runnable embeddedClose;
    private final String initialUrl;
    private Object browser;private boolean guest;private Object guestContext;
    private Api api;
    private EditBox address;
    private final List<BrowserTab> tabs = new ArrayList<>();
    private int selected, firstTab, listOffset;
    private boolean navigationPending;
    private BrowserProfile profile;
    private BrowserNetworkScreen networkScreen; private float networkScale=1;
    private enum Panel { NONE, MENU, BOOKMARKS, HISTORY }
    private Panel panel = Panel.NONE;
    private record Hit(int x,int y,int w,int h,Runnable run,String tip) { boolean contains(double px,double py){return px>=x&&px<x+w&&py>=y&&py<y+h;} }
    private final List<Hit> hits = new ArrayList<>();
    private boolean volumeDragging, visible = true;
    private static final Map<Object,java.lang.ref.WeakReference<BrowserScreen>> OWNERS = Collections.synchronizedMap(new WeakHashMap<>());
    private boolean browserFocused, disposed, missing;
    private int ticks;
    private boolean idleUi;
    private final DesktopPerformancePolicy.AddressPoll addressPoll=new DesktopPerformancePolicy.AddressPoll();
    void setIdleUi(boolean idle){idleUi=idle;}
    long skippedAddressPolls(){return addressPoll.skipped();}
    private String failure = "", notice = ru.custommusic.Texts.tr("legacy.custommusic.m018");

    /** initialUrl may be a trusted data: fixture in a development test; address-bar navigation is HTTP/HTTPS only. */
    public BrowserScreen(Screen parent, String initialUrl) {
        this(parent,initialUrl,null);
    }
    public BrowserScreen(Screen parent,String initialUrl,Runnable close) {
        this(parent,initialUrl,close,false);
    }
    public BrowserScreen(Screen parent,String initialUrl,Runnable close,boolean presentation) {
        super(Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m019")));
        this.presentation=presentation;
        this.embeddedClose=close;
        this.parent = parent;
        this.initialUrl = initialUrl;
        tabs.add(new BrowserTab(initialUrl));
    }
    private String tr(String key,Object...args){return Component.translatable("browser.custommusic."+key,args).getString();}
    private final java.util.LinkedHashMap<BrowserTab,Object> parked=new java.util.LinkedHashMap<>();
    private void parkSurface(){call("executeJavaScript",new Class<?>[]{String.class,String.class,int.class},"window.__cmCastEnabled=false;document.querySelectorAll('audio,video').forEach(e=>{e.dataset.cmParkResume=String(!e.paused);e.pause()})","",0);focusBrowser(false);navigationPending=false;if(browser==null)return;Object old=browser;browser=null;try{api.invoke(old,"setWindowVisibility",new Class<?>[]{boolean.class},false);}catch(Throwable ignored){}parked.put(tab(),old);while(parked.size()>3){var key=parked.keySet().iterator().next();disposeParked(key);}}
    private void disposeParked(BrowserTab key){Object old=parked.remove(key);if(old==null)return;OWNERS.remove(old);VideoSessions.surfaceClosed(old);try{api.invoke(old,"close",new Class<?>[0]);}catch(Throwable ignored){}}
    private BrowserTab tab(){return tabs.get(selected);}
    @Override protected void init() {
        disposed = false;
        if(profile==null)profile=new BrowserProfile(minecraft.gameDirectory.toPath().resolve("config/custommusic/browser.json"));
        address = new EditBox(font, 81, 33, Math.max(40, width - 153), 16, Component.literal(tr("address")));
        address.setBordered(false); address.setTextColor(StudioUi.INK);
        address.setMaxLength(8192); address.setValue(tab().url().startsWith("data:")?"":tab().url()); addRenderableWidget(address);
        if(networkScreen!=null)initNetwork();else if (browser == null) tryCreate(); else resizeSurface();
    }
    private void tryCreate() {
        if (disposed || networkScreen!=null || !visible || browser != null || missing || !failure.isEmpty()) return;
        Object saved=parked.remove(tab());if(saved!=null){browser=saved;resizeSurface();call("executeJavaScript",new Class<?>[]{String.class,String.class,int.class},"document.querySelectorAll('audio,video').forEach(e=>{if(e.dataset.cmParkResume==='true'){delete e.dataset.cmParkResume;e.play().catch(()=>{})}})","",0);call("setWindowVisibility",new Class<?>[]{boolean.class},true);return;}
        if(OWNERS.size()>=ru.custommusic.MediaLimitsConfig.value(ru.custommusic.MediaLimitsConfig.BROWSERS)){notice=Component.translatable("cinema.custommusic.browser_limit").getString();return;}
        try {
            if (api == null) api = new Api();
            if (!api.initialized()) { notice = ru.custommusic.Texts.tr("legacy.custommusic.m026"); return; }
            browser = api.create(tab().url(), pixelWidth(), pixelHeight(),guest);if(guest)guestContext=ru.custommusic.browser.GuestBrowserContext.CREATED.get();ru.custommusic.browser.GuestBrowserContext.CREATED.remove();if(guest&&guestContext==null){releaseSurface();throw new IllegalStateException("Guest browser isolation unavailable");}
            // MCEF's default listener changes GLFW_CURSOR even on background OSR surfaces.
            // Keep the game window and mouse capture exclusively under Minecraft control.
            Class<?> cursor = Class.forName("com.cinemamod.mcef.listeners.MCEFCursorChangeListener");
            Object passive = Proxy.newProxyInstance(cursor.getClassLoader(), new Class<?>[]{cursor},
                (p,m,a) -> switch(m.getName()) {
                    case "hashCode" -> System.identityHashCode(p);
                    case "equals" -> p == a[0];
                    case "toString" -> "CustomMusic offscreen cursor";
                    default -> null;
                });
            api.invoke(browser,"setCursorChangeListener",new Class<?>[]{cursor},passive);
            OWNERS.put(browser,new java.lang.ref.WeakReference<>(this));VideoSessions.surfaceCreated(browser,this);MouseCaptureGuard.arm();
            applyZoom();
            notice = ru.custommusic.Texts.tr("legacy.custommusic.m027");
        } catch (ClassNotFoundException ex) {
            missing = true; notice = ru.custommusic.Texts.tr("legacy.custommusic.m028");
        } catch (Throwable ex) { fail(ex); }
    }
    private int webBottom() { return presentation?Math.max(webTop()+40,height-footer()):Math.max(webTop()+1,height-footer()); }
    private double surfaceScale(){return Math.min(minecraft.getWindow().getGuiScale(),Math.min(ru.custommusic.MediaLimitsConfig.value(ru.custommusic.MediaLimitsConfig.WIDTH)/(double)Math.max(1,width-margin()*2),ru.custommusic.MediaLimitsConfig.value(ru.custommusic.MediaLimitsConfig.HEIGHT)/(double)Math.max(1,webBottom()-webTop())));}
    private int pixelWidth() { return Math.max(1, (int)((width - margin() * 2) * surfaceScale())); }
    private int pixelHeight() { return Math.max(1, (int)((webBottom() - webTop()) * surfaceScale())); }
    private int browserX(double x) { return (int)((x - margin()) * surfaceScale()); }
    private int browserY(double y) { return (int)((y - webTop()) * surfaceScale()); }
    private boolean inside(double x, double y) { return x >= margin() && x < width - margin() && y >= webTop() && y < webBottom(); }
    private void resizeSurface() { if (browser != null) call("resize", new Class<?>[]{int.class, int.class}, pixelWidth(), pixelHeight()); }
    private Object call(String name, Class<?>[] signature, Object... args) {
        if (browser == null || disposed) return null;
        try { return api.invoke(browser, name, signature, args); }
        catch (Throwable ex) { fail(ex); return null; }
    }
    private void navigate(String method) {
        browserFocused = false;
        if(method.equals("goBack")&&tab().canBack())loadNavigation(tab().back());
        else if(method.equals("goForward")&&tab().canForward())loadNavigation(tab().forward());
        else if(method.equals("reload")){tab().error="";call(method,new Class<?>[0]);}
    }
    private void loadAddress() {
        try { load(BrowserScreenBridge.omnibox(address.getValue())); }
        catch (IllegalArgumentException ex) { notice = ex.getMessage(); }
    }
    private void load(String url) {
        tab().navigate(url); loadNavigation(url);
    }
    private void loadNavigation(String url) {
        address.setValue(url); browserFocused = false;navigationPending=true;
        if (browser != null) { call("loadURL", new Class<?>[]{String.class}, url); notice = ru.custommusic.Texts.tr("legacy.custommusic.m027"); }
    }
    public void openTab(String url){
        if(tabs.size()>=16){notice=tr("tab_limit");return;}
        String normalized=BrowserScreenBridge.normalize(url);rememberUrl();parkSurface();tabs.add(new BrowserTab(normalized));selected=tabs.size()-1;revealTab();panel=Panel.NONE;failure="";tryCreate();syncAddress();
    }
    public void selectTab(int index){if(index<0||index>=tabs.size()||index==selected)return;rememberUrl();parkSurface();selected=index;revealTab();failure="";panel=Panel.NONE;tryCreate();syncAddress();}
    private void revealTab(){int slots=Math.max(1,(width-80)/110);if(selected<firstTab)firstTab=selected;if(selected>=firstTab+slots)firstTab=selected-slots+1;}
    public void closeTab(int index){if(index<0||index>=tabs.size())return;if(tabs.size()==1){onClose();return;}boolean current=index==selected;if(current)releaseSurface();else disposeParked(tabs.get(index));tabs.remove(index);if(index<selected)selected--;else if(selected>=tabs.size())selected=tabs.size()-1;if(current){failure="";tryCreate();}syncAddress();}
    public java.util.List<String> savedTabs(){rememberUrl();return tabs.stream().map(BrowserTab::url).filter(u->BrowserProfile.web(u)!=null).toList();}
    public void restoreTabs(java.util.List<String> urls){if(urls.isEmpty())return;releaseSurface();for(var key:java.util.List.copyOf(parked.keySet()))disposeParked(key);tabs.clear();for(String url:urls)if(tabs.size()<16&&BrowserProfile.web(url)!=null)tabs.add(new BrowserTab(url));if(tabs.isEmpty())tabs.add(new BrowserTab(initialUrl));selected=0;tryCreate();syncAddress();}
    public int tabCount(){return tabs.size();}
    public int activeTab(){return selected;}
    public int liveSurfaceCount(){return browser==null?0:1;}
    public BrowserProfile profile(){return profile;}
    /** Hiding a desktop window must never destroy its Chromium context, tabs or login state. */
    public void setBrowserVisible(boolean value){
        if(value)idleUi=false;
        // Even an already-hidden CEF surface can regain focus after a native callback.
        // Always revoke input focus, not only on the visibility transition.
        if(!value&&(visible||browserFocused))focusBrowser(false);
        if(visible==value)return;
        visible=value;
        if(!value){
            if(!DesktopLocalCapture.owns(this)&&!presentation&&profile!=null&&!profile.backgroundPlayback())
                call("executeJavaScript",new Class<?>[]{String.class,String.class,int.class},
                    "document.querySelectorAll('audio,video').forEach(e=>{e.dataset.cmResume=String(!e.paused);e.pause()})","",0);
        }
        // Chromium can suspend hidden tabs. Keep its off-screen renderer visible to CEF
        // while background playback is explicitly enabled; Minecraft GUI stays closed.
        call("setWindowVisibility",new Class<?>[]{boolean.class},value||DesktopLocalCapture.owns(this)||(!presentation&&profile!=null&&profile.backgroundPlayback()));
        if(value&&!presentation&&profile!=null&&!profile.backgroundPlayback())
            call("executeJavaScript",new Class<?>[]{String.class,String.class,int.class},
                "document.querySelectorAll('audio,video').forEach(e=>{if(e.dataset.cmResume==='true'){delete e.dataset.cmResume;e.play().catch(()=>{})}})","",0);
        if(value&&browser==null)tryCreate();
    }
    /** The GUI and the CEF session have separate owners. */
    public void rebindClose(Runnable close){embeddedClose=close;}
    public void suspend(){setBrowserVisible(false);saveProfile();}

    private void rememberUrl(){if(presentation||navigationPending||isBrowserLoading())return;String url=browserUrl();if(BrowserProfile.web(url)!=null)tab().redirected(url);}
    private void syncAddress(){if(address!=null)address.setValue(tab().url().startsWith("data:")?"":tab().url());}
    private void saveProfile(){if(presentation)return;try{profile.save();}catch(java.io.IOException ex){notice=tr("save_error");LOGGER.warn("Unable to save local browser preferences: {}",ex.getClass().getSimpleName());}}
    private void releaseSurface(){
        BrowserSurfaceCapture.release(this);
        focusBrowser(false);navigationPending=false;
        if(browser!=null){
            Object closing=browser;
            browser=null; // Reject callbacks during a native close or reentrant CEF event.
            OWNERS.remove(closing);
            VideoSessions.surfaceClosed(closing);
            try{api.invoke(closing,"close",new Class<?>[0]);}
            catch(Throwable ex){LOGGER.warn("Unable to close embedded browser",ex);}
        }
    }
    private void zoom(int delta){profile.zoom(delta==0?100:profile.zoom()+delta);applyZoom();saveProfile();}
    private void applyZoom(){if(profile!=null)call("setZoomLevel",new Class<?>[]{double.class},presentation?0:Math.log(profile.zoom()/100.0)/Math.log(1.2));}
    private void volumeAt(double x){int left=panelX()+16,right=width-22;profile.volume((int)Math.round(100*(x-left)/Math.max(1,right-left)));applyMediaVolume();}
    public void setMediaVolume(int value){profile.volume(value);applyMediaVolume();saveProfile();}
    private void applyMediaVolume(){
        if(browser==null||presentation)return;
        // CEF exposes each frame independently; this does not relax origin checks in page scripts.
        String js="(()=>{const v="+(profile.volume()/100.0)+";let s=window.__customMusicVolume;if(!s){s=window.__customMusicVolume={v:v};const f=e=>{if(e instanceof HTMLMediaElement&&Math.abs(e.volume-s.v)>.001)e.volume=s.v;};document.addEventListener('volumechange',e=>f(e.target),true);s.apply=()=>document.querySelectorAll('audio,video').forEach(f);new MutationObserver(s.apply).observe(document,{childList:true,subtree:true});}s.v=v;s.apply();})()";
        Object ids=call("getFrameIdentifiers",new Class<?>[0]);if(ids instanceof Iterable<?> frames)for(Object id:frames)try{Object frame=api.invoke(browser,"getFrame",new Class<?>[]{long.class},((Number)id).longValue());if(frame!=null)Class.forName("org.cef.browser.CefFrame").getMethod("executeJavaScript",String.class,String.class,int.class).invoke(frame,js,"",0);}catch(ReflectiveOperationException ex){LOGGER.debug("Frame no longer available");}
    }
    /** Called before a GUI is detached while its native media session stays alive. */
    public void relinquishInputFocus(){focusBrowser(false);}
    private void focusBrowser(boolean focused) {
        browserFocused = focused;
        if (focused && address != null) { address.setFocused(false); setFocused(null); }
        call("setFocus", new Class<?>[]{boolean.class}, focused);
    }
    @Override public void tick() {
        if(networkScreen!=null){networkScreen.tick();return;}
        if (++ticks % 20 == 0 && browser == null) tryCreate();
        if (browser != null && failure.isEmpty()) {
            if(ticks%20==0){applyMediaVolume();installPopupLinks();}
            // UI bookkeeping only: the existing native volume, popup, profile,
            // capture and playback schedules above/below are untouched.
            boolean saving=ru.custommusic.MediaLimitsConfig.fpsSaving();
            boolean captured=saving&&idleUi&&!presentation&&DesktopLocalCapture.owns(this);
            boolean quiet=DesktopPerformancePolicy.quiet(saving,idleUi,presentation,captured);
            if(addressPoll.decide(ticks,address!=null&&!address.isFocused(),quiet)==DesktopPerformancePolicy.Poll.DRAW){
                rememberUrl();syncAddress();
            }
        }
        if(ticks%100==0)saveProfile();
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if(networkScreen!=null){
            g.pose().pushPose();try{g.pose().scale(networkScale,networkScale,1);networkScreen.render(g,(int)(mx/networkScale),(int)(my/networkScale),partial);}finally{g.pose().popPose();}
            StudioUi.renderClippedTooltip(g,font,networkScreen.children(),(int)(mx/networkScale),(int)(my/networkScale),mx,my,networkScale);return;
        }
        if(presentation){g.fill(0,0,width,height,0xff101318);if(hasBrowser())drawBrowser(g);else g.drawString(font,failure.isEmpty()?notice:failure,8,8,0xffffffff,false);return;}
        hits.clear();g.fill(0,0,width,height,StudioUi.DARK);
        g.fill(0,webTop()-1,width,webTop(),StudioUi.OUTLINE);
        g.fill(0,height-footer(),width,height,StudioUi.FRAME);
        g.fill(0,height-footer(),width,height-footer()+1,StudioUi.OUTLINE);
        g.fill(margin(),webTop(),width-margin(),webBottom(),StudioUi.INSET);
        if(browser!=null&&failure.isEmpty())drawBrowser(g);
        else{
            int x=margin()+8,y=webTop()+4,maxWidth=width-x-margin()-8;
            g.enableScissor(margin(),webTop(),width-margin(),webBottom());
            try{
                StudioUi.label(g,font,Component.literal(missing?ru.custommusic.Texts.tr("legacy.custommusic.m029"):ru.custommusic.Texts.tr("legacy.custommusic.m030")),x,y,maxWidth,StudioUi.INK);
                String text=missing?ru.custommusic.Texts.tr("legacy.custommusic.m031"):failure.isEmpty()?notice:failure;
                int lines=Math.max(0,(webBottom()-y-14)/10);
                if(lines>0){int used=StudioUi.wrapLabel(g,font,Component.literal(text),x,y+13,maxWidth,Math.min(4,lines),failure.isEmpty()?StudioUi.MUTED:StudioUi.RED);
                 int extra=lines-used-1;if(extra>0)StudioUi.wrapLabel(g,font,Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m032")),x,y+13+used*10+10,maxWidth,extra,StudioUi.MUTED);}
            }finally{g.disableScissor();}
        }
        // Screen.render's blur must never be applied to Chromium itself.
        drawChrome(g,mx,my,partial);
        String footerText=!tab().error.isEmpty()?tab().error:failure.isEmpty()?(isBrowserLoading()?tr("loading"):notice):failure;
        int statusColor=!tab().error.isEmpty()||!failure.isEmpty()?StudioUi.RED:isBrowserLoading()?StudioUi.AMBER:StudioUi.MUTED;
        StudioUi.lamp(g,5,height-10,statusColor);
        StudioUi.label(g,font,Component.literal(footerText),14,height-13,width-22,statusColor);
        if(panel!=Panel.NONE)drawPanel(g,mx,my);
        for(var hit:hits)if(hit.contains(mx,my)&&!hit.tip.isEmpty()){g.renderTooltip(font,Component.literal(hit.tip),mx,my);break;}
    }
    private void chip(GuiGraphics g,int x,int y,int w,int h,String label,boolean enabled,Runnable run,String tip,int mx,int my){
        boolean hover=mx>=x&&mx<x+w&&my>=y&&my<y+h;
        StudioUi.panel(g,x,y,w,h);
        if(enabled&&hover&&w>4&&h>4){g.fill(x+1,y+1,x+w-1,y+h-1,StudioUi.FRAME);g.fill(x+1,y+1,x+w-1,y+2,StudioUi.COPPER);}
        StudioUi.centeredLabel(g,font,Component.literal(label),x+w/2,y+(h-8)/2,Math.max(1,w-8),enabled?StudioUi.INK:StudioUi.MUTED);
        if(enabled)hits.add(new Hit(x,y,w,h,run,tip.isEmpty()&&font.width(label)>w-8?label:tip));
    }
    private void drawChrome(GuiGraphics g,int mx,int my,float partial){
        g.fill(0,0,width,26,StudioUi.FRAME);g.fill(0,26,width,webTop()-1,StudioUi.DARK);
        g.fill(0,25,width,26,StudioUi.OUTLINE);g.fill(0,54,width,55,StudioUi.OUTLINE);
        int slots=Math.max(1,(width-80)/110),tw=Math.max(50,(width-80)/slots);firstTab=Math.max(0,Math.min(firstTab,tabs.size()-1));
        chip(g,3,4,16,19,"<",firstTab>0,()->firstTab--,tr("previous_tabs"),mx,my);
        for(int i=firstTab;i<tabs.size()&&i<firstTab+slots;i++){
            int index=i,x=22+(i-firstTab)*tw;var t=tabs.get(i);boolean active=i==selected;
            StudioUi.panel(g,x,3,tw-3,23);
            if(active)g.fill(x+2,4,x+tw-5,6,StudioUi.COPPER);
            String label=t.title.isEmpty()?displayHost(t.url()):t.title;
            StudioUi.label(g,font,Component.literal(label),x+6,10,Math.max(1,tw-26),active?StudioUi.INK:StudioUi.MUTED);
            hits.add(new Hit(x,3,tw-22,22,()->selectTab(index),label+(active?"":" • "+tr("suspended"))));
            chip(g,x+tw-21,6,15,16,"×",true,()->closeTab(index),tr("close_tab"),mx,my);
        }
        chip(g,width-54,4,16,19,">",firstTab+slots<tabs.size(),()->firstTab++,tr("next_tabs"),mx,my);
        chip(g,width-34,4,28,19,"+",tabs.size()<16,()->openTab(BrowserScreenBridge.HOME),tr("new_tab"),mx,my);
        chip(g,5,30,21,22,"←",tab().canBack(),()->navigate("goBack"),tr("back"),mx,my);
        chip(g,28,30,21,22,"→",tab().canForward(),()->navigate("goForward"),tr("forward"),mx,my);
        chip(g,51,30,22,22,isBrowserLoading()?"×":"↻",true,()->{if(isBrowserLoading())call("stopLoad",new Class<?>[0]);else navigate("reload");},tr("reload"),mx,my);
        g.fill(77,29,width-66,53,address.isFocused()?StudioUi.FOCUS:StudioUi.OUTLINE);
        g.fill(78,30,width-67,52,StudioUi.INSET);
        for(var widget:renderables)widget.render(g,mx,my,partial);
        chip(g,width-62,30,23,22,profile.bookmarked(tab().url())?"★":"☆",true,()->{profile.toggleBookmark(tab().url(),tab().title);saveProfile();},tr("bookmark"),mx,my);
        chip(g,width-35,30,29,22,"⋮",true,()->toggle(Panel.MENU),tr("menu"),mx,my);
        int x=6;String[] labels={"YouTube",tr("yandex"),"Spotify",tr("radio")};String[] urls={"https://www.youtube.com/","https://music.yandex.ru/","https://open.spotify.com/",BrowserScreenBridge.HOME};
        for(int i=0;i<labels.length;i++){int index=i,w=font.width(labels[i])+12;if(x+w>width-5)break;chip(g,x,55,w,16,labels[i],true,()->load(urls[index]),urls[i],mx,my);x+=w+4;}
    }
    private static String displayHost(String url){try{String host=java.net.URI.create(url).getHost();return host==null?"Chromium":host;}catch(IllegalArgumentException ex){return "Chromium";}}
    private void initNetwork(){networkScale=Math.min(1f,Math.min(width/360f,height/364f));networkScreen.init(minecraft,(int)(width/networkScale),(int)(height/networkScale));}
    public void openNetwork(){rememberUrl();releaseSurface();panel=Panel.NONE;networkScreen=new BrowserNetworkScreen(()->{networkScreen=null;failure="";tryCreate();},tab().url());initNetwork();}
    private void toggle(Panel value){panel=panel==value?Panel.NONE:value;listOffset=0;focusBrowser(false);}
    private int panelX(){return Math.max(4,width-306);}
    /** Layout of the mod-owned list: compact windows put pager controls in the header. */
    record PanelLayout(boolean compact,int rowTop,int rowStep,int rowHeight,int rows,int pagerY){
        static PanelLayout fit(int bottom){
            if(bottom<142)return new PanelLayout(true,80,22,20,Math.max(1,(bottom-80)/22),58);
            int pager=bottom-24,rows=Math.max(1,1+(pager-4-87-26)/29);
            return new PanelLayout(false,87,29,26,rows,pager);
        }
    }
    private void clipPanelHits(int first,int bottom){
        hits.subList(first,hits.size()).removeIf(h->h.y<56||h.y+h.h>bottom-2);
    }
    private void drawPanel(GuiGraphics g,int mx,int my){
        int x=panelX(),w=width-x-6,bottom=height-footer();
        g.flush();g.pose().pushPose();
        try{
            g.pose().translate(0,0,100);g.fill(x-2,54,width-4,bottom,StudioUi.OUTLINE);StudioUi.panel(g,x,56,w,bottom-56);
            // The sidebar wins only where it covers the toolbar/content; unrelated top chrome remains clickable.
            hits.removeIf(hit->hit.x+hit.w>x&&hit.y+hit.h>54);
            int firstPanelHit=hits.size();
            if(panel==Panel.MENU){
                int y=62-Math.clamp(listOffset,0,Math.max(0,255-bottom));
                g.enableScissor(x,56,width-4,bottom-2);
                try{
                    chip(g,x+6,y,(w-16)/2,20,tr("bookmarks"),true,()->toggle(Panel.BOOKMARKS),"",mx,my);
                    chip(g,x+w/2+2,y,(w-16)/2,20,tr("history"),true,()->toggle(Panel.HISTORY),"",mx,my);y+=25;
                    chip(g,x+6,y,w-12,20,tr("network"),true,this::openNetwork,"",mx,my);y+=24;
                    StudioUi.label(g,font,Component.literal(tr("zoom",profile.zoom())),x+12,y+5,Math.max(1,w-110),StudioUi.INK);
                    chip(g,x+w-94,y,24,20,"−",true,()->zoom(-10),"",mx,my);
                    chip(g,x+w-66,y,28,20,"100",true,()->zoom(0),"",mx,my);
                    chip(g,x+w-34,y,24,20,"+",true,()->zoom(10),"",mx,my);y+=29;
                    StudioUi.label(g,font,Component.literal(tr("volume",profile.volume())),x+12,y,w-24,StudioUi.INK);
                    int sy=y+21,left=x+16,right=width-22;
                    int thumb=left+(right-left)*profile.volume()/100;
                    StudioUi.progress(g,left,sy,right-left,profile.volume()/100d,StudioUi.COPPER);
                    g.fill(thumb-2,sy-3,thumb+3,sy+7,StudioUi.OUTLINE);
                    g.fill(thumb-1,sy-2,thumb+2,sy+6,StudioUi.COPPER);
                    hits.add(new Hit(left-4,sy-6,right-left+8,17,()->{volumeDragging=true;volumeAt(mx);},tr("volume_html5")));y+=43;
                    chip(g,x+6,y,(w-16)/2,20,tr("background_short")+" "+(profile.backgroundPlayback()?"✓":"—"),true,()->{profile.backgroundPlayback(!profile.backgroundPlayback());if(!visible)setBrowserVisible(true);saveProfile();},tr("background_playback",profile.backgroundPlayback()?"✓":"—"),mx,my);
                    chip(g,x+w/2+2,y,(w-16)/2,20,tr("external"),BrowserProfile.web(tab().url())!=null,()->net.minecraft.Util.getPlatform().openUri(java.net.URI.create(BrowserScreenBridge.normalize(tab().url()))),"",mx,my);y+=27;
                    if(y+20<bottom)StudioUi.wrapLabel(g,font,Component.literal(tr("resource_note")),x+12,y,w-24,Math.max(1,(bottom-2-y)/10),StudioUi.MUTED);
                }finally{g.disableScissor();}
            }else{
                boolean history=panel==Panel.HISTORY;var layout=PanelLayout.fit(bottom);int rows=layout.rows();
                int count=history?profile.history().size():profile.bookmarks().size();
                listOffset=Math.clamp(listOffset,0,Math.max(0,count-rows));
                StudioUi.label(g,font,Component.literal(tr(history?"history":"bookmarks")),x+10,layout.compact()?63:64,w-(layout.compact()?126:80),StudioUi.INK);
                chip(g,x+w-64,layout.compact()?58:60,56,18,tr("clear"),true,()->{if(history)profile.clearHistory();else profile.clearBookmarks();saveProfile();},"",mx,my);
                for(int i=0;i<rows&&listOffset+i<count;i++){
                    int n=listOffset+i;String url=history?profile.history().get(n).url():profile.bookmarks().get(n).url(),title=history?profile.history().get(n).title():profile.bookmarks().get(n).title();
                    chip(g,x+6,layout.rowTop()+i*layout.rowStep(),w-12,layout.rowHeight(),title.isEmpty()?url:title,true,()->{load(url);panel=Panel.NONE;},url,mx,my);
                }
                int prevX=layout.compact()?x+w-108:x+8,nextX=layout.compact()?x+w-86:x+w-43,buttonWidth=layout.compact()?18:35;
                chip(g,prevX,layout.pagerY(),buttonWidth,18,"↑",listOffset>0,()->listOffset=Math.max(0,listOffset-rows),"",mx,my);
                chip(g,nextX,layout.pagerY(),buttonWidth,18,"↓",listOffset+rows<count,()->listOffset+=rows,"",mx,my);
                if(count==0)StudioUi.label(g,font,Component.literal(tr("empty")),x+12,layout.rowTop()+3,w-24,StudioUi.MUTED);
            }
            clipPanelHits(firstPanelHit,bottom);
            g.flush();
        }finally{g.pose().popPose();}
    }
    private void drawBrowser(GuiGraphics g) {
        int texture = browserTextureId();
        if (texture <= 0) return;
        g.flush();
        RenderSystem.disableDepthTest(); RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader); RenderSystem.setShaderTexture(0, texture);
        var matrix = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(matrix, margin(), webBottom(), 0).setUv(0, 1).setColor(255, 255, 255, 255);
        b.addVertex(matrix, width - margin(), webBottom(), 0).setUv(1, 1).setColor(255, 255, 255, 255);
        b.addVertex(matrix, width - margin(), webTop(), 0).setUv(1, 0).setColor(255, 255, 255, 255);
        b.addVertex(matrix, margin(), webTop(), 0).setUv(0, 0).setColor(255, 255, 255, 255);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShaderTexture(0, 0); RenderSystem.enableDepthTest();
    }
    @Override public boolean mouseClicked(double x, double y, int button) {if(presentation&&!VideoSessions.mayControl(this))return false;
        if(networkScreen!=null)return networkScreen.mouseClicked(x/networkScale,y/networkScale,button);
        for(int i=hits.size()-1;i>=0;i--)if(hits.get(i).contains(x,y)){if(button==0)hits.get(i).run.run();return true;}
        if(panel!=Panel.NONE){if(x>=panelX()&&y>=54)return true;panel=Panel.NONE;return true;}
        if(button==3){navigate("goBack");return true;}if(button==4){navigate("goForward");return true;}
        if (browser != null && inside(x, y)) {
            focusBrowser(true); call("sendMousePress", new Class<?>[]{int.class,int.class,int.class}, browserX(x), browserY(y), button); return true;
        }
        focusBrowser(false); return super.mouseClicked(x, y, button);
    }
    @Override public boolean mouseReleased(double x, double y, int button) {if(presentation&&!VideoSessions.mayControl(this))return false;
        if(networkScreen!=null)return networkScreen.mouseReleased(x/networkScale,y/networkScale,button);
        if(volumeDragging){volumeDragging=false;saveProfile();return true;}
        if (browserFocused && browser != null) { call("sendMouseRelease", new Class<?>[]{int.class,int.class,int.class}, browserX(x), browserY(y), button); return true; }
        return super.mouseReleased(x, y, button);
    }
    @Override public void mouseMoved(double x, double y) {if(presentation&&!VideoSessions.mayControl(this))return;
        if(networkScreen!=null){networkScreen.mouseMoved(x/networkScale,y/networkScale);return;}
        if (panel==Panel.NONE && browser != null && inside(x, y)) call("sendMouseMove", new Class<?>[]{int.class,int.class}, browserX(x), browserY(y));
        super.mouseMoved(x, y);
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {if(presentation&&!VideoSessions.mayControl(this))return false;
        if(networkScreen!=null)return networkScreen.mouseDragged(x/networkScale,y/networkScale,button,dx/networkScale,dy/networkScale);
        if(volumeDragging){volumeAt(x);return true;}
        if (browserFocused && browser != null) { call("sendMouseMove", new Class<?>[]{int.class,int.class}, browserX(x), browserY(y)); return true; }
        return super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {if(presentation&&!VideoSessions.mayControl(this))return false;
        if(networkScreen!=null)return networkScreen.mouseScrolled(x/networkScale,y/networkScale,dx,dy);
        if(panel!=Panel.NONE){listOffset=Math.max(0,listOffset-(int)Math.signum(dy)*(panel==Panel.MENU?24:3));return true;}
        if(hasControlDown()){zoom(dy>0?10:-10);return true;}
        if (browser != null && inside(x,y)) { call("sendMouseWheel", new Class<?>[]{int.class,int.class,double.class,int.class}, browserX(x), browserY(y), dy, 0); return true; }
        return super.mouseScrolled(x,y,dx,dy);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if(networkScreen!=null)return networkScreen.keyPressed(key,scan,modifiers);
        if(presentation){if(key!=GLFW.GLFW_KEY_ESCAPE&&!VideoSessions.mayControl(this))return false;if(key==GLFW.GLFW_KEY_ESCAPE){onClose();return true;}if(key==GLFW.GLFW_KEY_F11){minecraft.getWindow().toggleFullScreen();return true;}if(browser!=null){call("sendKeyPress",new Class<?>[]{int.class,long.class,int.class},key,(long)scan,modifiers);return true;}}
        if(!presentation&&key==GLFW.GLFW_KEY_F6){focusBrowser(false);setFocused(address);address.setFocused(true);return true;}
        if (key == GLFW.GLFW_KEY_ESCAPE) { if(panel!=Panel.NONE)panel=Panel.NONE;else onClose(); return true; }
        if((modifiers & GLFW.GLFW_MOD_CONTROL)!=0){
            if(key==GLFW.GLFW_KEY_T){openTab(BrowserScreenBridge.HOME);return true;}if(key==GLFW.GLFW_KEY_W){closeTab(selected);return true;}
            if(key==GLFW.GLFW_KEY_TAB){selectTab((selected+((modifiers&GLFW.GLFW_MOD_SHIFT)!=0?tabs.size()-1:1))%tabs.size());return true;}
            if(key==GLFW.GLFW_KEY_D){profile.toggleBookmark(tab().url(),tab().title);saveProfile();return true;}
            if(key==GLFW.GLFW_KEY_H){toggle(Panel.HISTORY);return true;}if(key==GLFW.GLFW_KEY_B){toggle(Panel.BOOKMARKS);return true;}
            if(key==GLFW.GLFW_KEY_R){navigate("reload");return true;}if(key==GLFW.GLFW_KEY_EQUAL||key==GLFW.GLFW_KEY_KP_ADD){zoom(10);return true;}if(key==GLFW.GLFW_KEY_MINUS||key==GLFW.GLFW_KEY_KP_SUBTRACT){zoom(-10);return true;}if(key==GLFW.GLFW_KEY_0){zoom(0);return true;}
        }
        if(key==GLFW.GLFW_KEY_F5){navigate("reload");return true;}
        if((modifiers&GLFW.GLFW_MOD_ALT)!=0&&(key==GLFW.GLFW_KEY_LEFT||key==GLFW.GLFW_KEY_RIGHT)){navigate(key==GLFW.GLFW_KEY_LEFT?"goBack":"goForward");return true;}
        if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && key == GLFW.GLFW_KEY_L) { focusBrowser(false); setFocused(address); address.setFocused(true); address.setHighlightPos(0); return true; }
        if (address.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) { loadAddress(); return true; }
        if (browserFocused && browser != null) { call("sendKeyPress", new Class<?>[]{int.class,long.class,int.class}, key, (long)scan, modifiers); return true; }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public boolean keyReleased(int key, int scan, int modifiers) {if(presentation&&!VideoSessions.mayControl(this))return false;
        if(networkScreen!=null)return networkScreen.keyReleased(key,scan,modifiers);
        if (browserFocused && browser != null) { call("sendKeyRelease", new Class<?>[]{int.class,long.class,int.class}, key, (long)scan, modifiers); return true; }
        return super.keyReleased(key,scan,modifiers);
    }
    @Override public boolean charTyped(char character, int modifiers) {if(presentation&&!VideoSessions.mayControl(this))return false;
        if(networkScreen!=null)return networkScreen.charTyped(character,modifiers);
        if (browserFocused && browser != null) { if (character != 0) call("sendKeyTyped", new Class<?>[]{char.class,int.class}, character, modifiers); return true; }
        return super.charTyped(character,modifiers);
    }
    @Override public void onClose() {
        if(embeddedClose!=null){embeddedClose.run();return;}
        if(parent instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen
            && (minecraft.player==null || minecraft.player.containerMenu!=screen.getMenu())) minecraft.setScreen(null);
        else minecraft.setScreen(parent);
    }
    @Override public void removed() {
        if(minecraft!=null&&minecraft.screen==this)MouseCaptureGuard.arm();
        relinquishInputFocus();
        if(VideoSessions.managed(this)){VideoSessions.detach(this);return;}
        releaseSurface();for(var key:java.util.List.copyOf(parked.keySet()))disposeParked(key);if(guestContext!=null){try{Class.forName("org.cef.browser.CefRequestContext").getMethod("dispose").invoke(guestContext);}catch(Exception ignored){}guestContext=null;}if(profile!=null)saveProfile();disposed = true;
    }
    private void fail(Throwable error) {
        if (error instanceof VirtualMachineError fatal) throw fatal;
        if (error instanceof ThreadDeath fatal) throw fatal;
        Throwable cause = error instanceof InvocationTargetException wrapper && wrapper.getCause()!=null ? wrapper.getCause() : error;
        if (failure.isEmpty()){if(presentation)LOGGER.warn("Embedded presentation failed ({})",cause.getClass().getSimpleName());else LOGGER.error("Embedded browser failed", cause);}
        failure = ru.custommusic.Texts.tr("legacy.custommusic.m034") + cause.getClass().getSimpleName();
    }
    public void runLocalVideoScript(String code){if(presentation)call("executeJavaScript",new Class<?>[]{String.class,String.class,int.class},code,"",0);}
    public static int surfaceCount(){return OWNERS.size();}
    public boolean hasBrowser() { return browser != null && !disposed && failure.isEmpty(); }
    public String failureText() { return failure; }
    public Object surfaceRenderer(){return call("getRenderer",new Class<?>[0]);}
    public int browserTextureId() {
        if (browser == null || disposed || !failure.isEmpty()) return 0;
        try { Object renderer = api.invoke(browser, "getRenderer", new Class<?>[0]); if(!BrowserSurfaceCapture.ready(renderer))return 0;return (Integer)renderer.getClass().getMethod("getTextureID").invoke(renderer); }
        catch(Throwable ex) { fail(ex); return 0; }
    }
    public static BrowserScreen ownerOf(Object surface){var ref=OWNERS.get(surface);return ref==null?null:ref.get();}
    private void installPopupLinks(){castScript("(()=>{if(window.__cmLinks)return;window.__cmLinks=true;document.addEventListener('click',e=>{const a=e.target?.closest?.('a[href]');if(a&&a.target==='_blank'&&/^https?:$/.test(new URL(a.href,location.href).protocol)){e.preventDefault();location.assign(a.href)}},true)})()");}
    // Called only on the Minecraft thread after rechecking the source's
    // registration. Parked/disposed surfaces must not navigate the new tab.
    // Active in-world presentation surfaces retain their popup navigation.
    boolean acceptsPopupFrom(Object source){return browser==source&&hasBrowser()&&(visible||presentation);}
    public void openPopup(String url){try{String target=BrowserScreenBridge.normalize(url);if(presentation)wallNavigation(ru.custommusic.WebWallNetwork.NAVIGATE,target);else openTab(target);}catch(IllegalArgumentException ignored){}}
    public BrowserScreen guest(){guest=true;return this;}
    public void wallNavigation(int action,String value){if(action==ru.custommusic.WebWallNetwork.NAVIGATE||action==ru.custommusic.WebWallNetwork.HOME){loadNavigation(value);}else if(action==ru.custommusic.WebWallNetwork.BACK)call("goBack",new Class<?>[0]);else if(action==ru.custommusic.WebWallNetwork.FORWARD)call("goForward",new Class<?>[0]);else if(action==ru.custommusic.WebWallNetwork.RELOAD)call("reload",new Class<?>[0]);}
    public void wallInput(int kind,double x,double y,int key,int scan,int mods,String text){int px=Math.clamp((int)(x*pixelWidth()),0,pixelWidth()-1),py=Math.clamp((int)(y*pixelHeight()),0,pixelHeight()-1);if(kind!=0&&!browserFocused)focusBrowser(true);switch(kind){case 0->call("sendMouseMove",new Class<?>[]{int.class,int.class},px,py);case 1->call("sendMousePress",new Class<?>[]{int.class,int.class,int.class},px,py,key);case 2->call("sendMouseRelease",new Class<?>[]{int.class,int.class,int.class},px,py,key);case 3->call("sendMouseWheel",new Class<?>[]{int.class,int.class,double.class,int.class},px,py,(double)scan-32768,mods);case 4->call("sendKeyPress",new Class<?>[]{int.class,long.class,int.class},key,(long)scan,mods);case 5->call("sendKeyRelease",new Class<?>[]{int.class,long.class,int.class},key,(long)scan,mods);case 6->{for(char c:text.toCharArray())call("sendKeyTyped",new Class<?>[]{char.class,int.class},c,mods);}default->{}}}
    public void captureSharedAudio(){String script="window.__cmWallSpatial=true;"+CastAudioCapture.SCRIPT;Object ids=call("getFrameIdentifiers",new Class<?>[0]);if(ids instanceof Iterable<?> frames)for(Object id:frames)try{Object frame=api.invoke(browser,"getFrame",new Class<?>[]{long.class},((Number)id).longValue());if(frame!=null)Class.forName("org.cef.browser.CefFrame").getMethod("executeJavaScript",String.class,String.class,int.class).invoke(frame,script,"",0);}catch(ReflectiveOperationException ignored){}}
    public void castScript(String script){call("executeJavaScript",new Class<?>[]{String.class,String.class,int.class},script,"",0);}
    
    public String browserUrl() { Object url = call("getURL",new Class<?>[0]); return url instanceof String s ? s : ""; }
    public boolean isBrowserLoading() { return Boolean.TRUE.equals(call("isLoading",new Class<?>[0])); }
    public String pageError() { return tab().error; }
    private static void event(Object surface,String name,Object[] args){
        var ref=OWNERS.get(surface);BrowserScreen owner=ref==null?null:ref.get();if(owner==null)return;
        net.minecraft.client.Minecraft.getInstance().execute(()->{
            if(owner.disposed||owner.browser!=surface)return;
            if(name.equals("onTitleChange")){owner.tab().title=String.valueOf(args[1]).replaceAll("[\\p{Cntrl}]", "");}
            if(name.equals("onAddressChange"))try{Object frame=args[1];boolean main=(boolean)Class.forName("org.cef.browser.CefFrame").getMethod("isMain").invoke(frame);String url=(String)args[2];if(!owner.presentation&&main&&BrowserProfile.web(url)!=null){owner.navigationPending=false;owner.tab().redirected(url);owner.profile.visit(url,owner.tab().title);}}catch(ReflectiveOperationException ignored){}
            if(name.equals("onLoadStart")||name.equals("onLoadEnd")||name.equals("onLoadError"))try{
                boolean main=(boolean)Class.forName("org.cef.browser.CefFrame").getMethod("isMain").invoke(args[1]);if(!main)return;
                if(name.equals("onLoadStart")){owner.tab().loadStarted();}
                else if(name.equals("onLoadError")){String code=String.valueOf(args[2]);if(!code.contains("ABORTED")){owner.navigationPending=false;owner.tab().loadFailed(owner.tr("load_error",code));LOGGER.warn("Chromium main-frame navigation failed: {}",code);}}
                else{owner.navigationPending=false;int status=((Number)args[2]).intValue();owner.tab().loadEnded(status>=400?owner.tr("http_error",status):"");owner.notice=owner.tr("ready");if(!owner.presentation&&owner.tab().error.isEmpty())owner.profile.visit(owner.browserUrl(),owner.tab().title);owner.applyMediaVolume();owner.applyZoom();owner.installPopupLinks();}
            }catch(ReflectiveOperationException ignored){}
        });
    }
    private static final class Api {
        private static final Set<Object> OBSERVED=Collections.newSetFromMap(new WeakHashMap<>());
        private final Class<?> mcef = Class.forName("com.cinemamod.mcef.MCEF");
        Api() throws ClassNotFoundException {}
        boolean initialized() throws ReflectiveOperationException { return Boolean.TRUE.equals(mcef.getMethod("isInitialized").invoke(null)); }
        Object create(String url,int width,int height,boolean guest) throws ReflectiveOperationException {
            Object client=mcef.getMethod("getClient").invoke(null);VideoSessions.installRouter(client);CastAudioCapture.install(client);BrowserPopupRouter.install(client);if(OBSERVED.add(client))for(String kind:List.of("Display","Load")){
                Class<?> type=Class.forName("org.cef.handler.Cef"+kind+"Handler");Object proxy=Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(p,m,a)->{
                    if(m.getDeclaringClass()==Object.class)return switch(m.getName()){case "hashCode"->System.identityHashCode(p);case "equals"->p==a[0];default->"CustomMusic browser observer";};
                    if(a!=null&&a.length>0)switch(m.getName()){case "onLoadStart","onLoadEnd","onLoadError","onAddressChange","onTitleChange" -> event(a[0],m.getName(),a);}return m.getReturnType()==boolean.class?false:null;
                });client.getClass().getMethod("add"+kind+"Handler",type).invoke(client,proxy);
            }
            ru.custommusic.browser.GuestBrowserContext.CREATING.set(guest);try{return mcef.getMethod("createBrowser",String.class,boolean.class,int.class,int.class).invoke(null,url,false,width,height);}finally{ru.custommusic.browser.GuestBrowserContext.CREATING.remove();}
        }
        Object invoke(Object target,String name,Class<?>[] signature,Object...args) throws ReflectiveOperationException {
            Method method=target.getClass().getMethod(name,signature);return method.invoke(target,args);
        }
    }
}
