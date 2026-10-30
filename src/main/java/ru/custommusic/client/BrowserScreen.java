package ru.custommusic.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** A real off-screen Chromium surface supplied by optional MCEF 2.1.6 for NeoForge 1.21.1. */
public final class BrowserScreen extends Screen {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final int MARGIN = 8, WEB_TOP = 65, FOOTER = 21;
    private final Screen parent;
    private final Runnable embeddedClose;
    private final String initialUrl;
    private Object browser;
    private Api api;
    private EditBox address;
    private Button back, forward;
    private boolean browserFocused, disposed, missing;
    private int ticks;
    private String failure = "", notice = ru.custommusic.Texts.tr("legacy.custommusic.m018");

    /** initialUrl may be a trusted data: fixture in a development test; address-bar navigation is HTTP/HTTPS only. */
    public BrowserScreen(Screen parent, String initialUrl) {
        this(parent,initialUrl,null);
    }
    public BrowserScreen(Screen parent,String initialUrl,Runnable close) {
        super(Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m019")));
        this.embeddedClose=close;
        this.parent = parent;
        this.initialUrl = initialUrl;
    }
    private Button button(int x, int y, int w, String label, Runnable callback) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> callback.run()).bounds(x, y, w, 20).build());
    }
    @Override protected void init() {
        disposed = false;
        back = button(12, 12, 24, "<", () -> navigate("goBack"));
        forward = button(39, 12, 24, ">", () -> navigate("goForward"));
        button(66, 12, 26, "R", () -> navigate("reload"));
        address = new EditBox(font, 98, 12, Math.max(70, width - 222), 20, Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m020")));
        address.setMaxLength(8192); address.setValue(browser == null ? initialUrl : browserUrl()); addRenderableWidget(address);
        button(width - 118, 12, 46, ru.custommusic.Texts.tr("legacy.custommusic.m021"), this::loadAddress);
        button(width - 68, 12, 56, ru.custommusic.Texts.tr("legacy.custommusic.m022"), this::onClose);
        button(12, 39, 95, ru.custommusic.Texts.tr("legacy.custommusic.m023"), () -> load("https://www.radio-browser.info/"));
        button(112, 39, 85, ru.custommusic.Texts.tr("legacy.custommusic.m024"), () -> load("https://music.yandex.ru/"));
        button(202, 39, 75, "Spotify", () -> load("https://open.spotify.com/"));
        if (width > 390) button(width - 112, 39, 100, ru.custommusic.Texts.tr("legacy.custommusic.m025"), () -> {
            try { net.minecraft.Util.getPlatform().openUri(java.net.URI.create(BrowserScreenBridge.normalize(address.getValue()))); }
            catch (IllegalArgumentException ex) { notice = ex.getMessage(); }
        });
        if (browser == null) tryCreate(); else resizeSurface();
    }
    private void tryCreate() {
        if (disposed || browser != null || missing || !failure.isEmpty()) return;
        try {
            if (api == null) api = new Api();
            if (!api.initialized()) { notice = ru.custommusic.Texts.tr("legacy.custommusic.m026"); return; }
            browser = api.create(initialUrl, pixelWidth(), pixelHeight());
            notice = ru.custommusic.Texts.tr("legacy.custommusic.m027");
        } catch (ClassNotFoundException ex) {
            missing = true; notice = ru.custommusic.Texts.tr("legacy.custommusic.m028");
        } catch (Throwable ex) { fail(ex); }
    }
    private int webBottom() { return Math.max(WEB_TOP + 40, height - FOOTER); }
    private int pixelWidth() { return Math.max(1, (int)((width - MARGIN * 2) * minecraft.getWindow().getGuiScale())); }
    private int pixelHeight() { return Math.max(1, (int)((webBottom() - WEB_TOP) * minecraft.getWindow().getGuiScale())); }
    private int browserX(double x) { return (int)((x - MARGIN) * minecraft.getWindow().getGuiScale()); }
    private int browserY(double y) { return (int)((y - WEB_TOP) * minecraft.getWindow().getGuiScale()); }
    private boolean inside(double x, double y) { return x >= MARGIN && x < width - MARGIN && y >= WEB_TOP && y < webBottom(); }
    private void resizeSurface() { if (browser != null) call("resize", new Class<?>[]{int.class, int.class}, pixelWidth(), pixelHeight()); }
    private Object call(String name, Class<?>[] signature, Object... args) {
        if (browser == null || disposed) return null;
        try { return api.invoke(browser, name, signature, args); }
        catch (Throwable ex) { fail(ex); return null; }
    }
    private void navigate(String method) {
        browserFocused = false;
        call(method, new Class<?>[0]);
    }
    private void loadAddress() {
        try { load(BrowserScreenBridge.normalize(address.getValue())); }
        catch (IllegalArgumentException ex) { notice = ex.getMessage(); }
    }
    private void load(String url) {
        address.setValue(url); browserFocused = false;
        if (browser != null) { call("loadURL", new Class<?>[]{String.class}, url); notice = ru.custommusic.Texts.tr("legacy.custommusic.m027"); }
    }
    private void focusBrowser(boolean focused) {
        browserFocused = focused;
        if (focused) { address.setFocused(false); setFocused(null); }
        call("setFocus", new Class<?>[]{boolean.class}, focused);
    }
    @Override public void tick() {
        if (++ticks % 20 == 0 && browser == null) tryCreate();
        if (browser != null && failure.isEmpty()) {
            Object canBack = call("canGoBack", new Class<?>[0]), canForward = call("canGoForward", new Class<?>[0]);
            back.active = Boolean.TRUE.equals(canBack); forward.active = Boolean.TRUE.equals(canForward);
            if (!address.isFocused() && ticks % 10 == 0) {
                String url = browserUrl(); if (!url.isEmpty() && !url.startsWith("data:")) address.setValue(url);
            }
        } else { back.active = false; forward.active = false; }
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0xff10181b);
        g.fill(4, 4, width - 4, height - 4, 0xff563d2b);
        g.fill(6, 6, width - 6, height - 6, 0xff20292b);
        g.fill(MARGIN, WEB_TOP, width - MARGIN, webBottom(), 0xfff1f0e9);
        if (browser != null && failure.isEmpty()) drawBrowser(g);
        else {
            int x = 24, y = WEB_TOP + 22;
            g.drawString(font, missing ? ru.custommusic.Texts.tr("legacy.custommusic.m029") : ru.custommusic.Texts.tr("legacy.custommusic.m030"), x, y, 0xff263335, false);
            String text = missing ? ru.custommusic.Texts.tr("legacy.custommusic.m031")
                : failure.isEmpty() ? notice : failure;
            for (var line : font.split(Component.literal(text), Math.max(100, width - 48))) { y += 13; g.drawString(font, line, x, y, 0xff45575a, false); }
            y += 22;
            for (var line : font.split(Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m032")), Math.max(100, width - 48))) { g.drawString(font, line, x, y, 0xff45575a, false); y += 13; }
        }
        // Screen.render draws its blurred background before widgets; calling it here would blur Chromium itself.
        for(var widget:renderables)widget.render(g,mx,my,partial);
        String footer = failure.isEmpty() ? (browser != null ? ru.custommusic.Texts.tr("legacy.custommusic.m033") : notice) : failure;
        g.drawString(font, font.plainSubstrByWidth(footer, width - 24), 12, height - 14, 0xffb7c6c5, false);
    }
    private void drawBrowser(GuiGraphics g) {
        int texture = browserTextureId();
        if (texture <= 0) return;
        g.flush();
        RenderSystem.disableDepthTest(); RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader); RenderSystem.setShaderTexture(0, texture);
        var matrix = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(matrix, MARGIN, webBottom(), 0).setUv(0, 1).setColor(255, 255, 255, 255);
        b.addVertex(matrix, width - MARGIN, webBottom(), 0).setUv(1, 1).setColor(255, 255, 255, 255);
        b.addVertex(matrix, width - MARGIN, WEB_TOP, 0).setUv(1, 0).setColor(255, 255, 255, 255);
        b.addVertex(matrix, MARGIN, WEB_TOP, 0).setUv(0, 0).setColor(255, 255, 255, 255);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShaderTexture(0, 0); RenderSystem.enableDepthTest();
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        if (browser != null && inside(x, y)) {
            focusBrowser(true); call("sendMousePress", new Class<?>[]{int.class,int.class,int.class}, browserX(x), browserY(y), button); return true;
        }
        focusBrowser(false); return super.mouseClicked(x, y, button);
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        if (browserFocused && browser != null) { call("sendMouseRelease", new Class<?>[]{int.class,int.class,int.class}, browserX(x), browserY(y), button); return true; }
        return super.mouseReleased(x, y, button);
    }
    @Override public void mouseMoved(double x, double y) {
        if (browser != null && inside(x, y)) call("sendMouseMove", new Class<?>[]{int.class,int.class}, browserX(x), browserY(y));
        super.mouseMoved(x, y);
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (browserFocused && browser != null) { call("sendMouseMove", new Class<?>[]{int.class,int.class}, browserX(x), browserY(y)); return true; }
        return super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (browser != null && inside(x,y)) { call("sendMouseWheel", new Class<?>[]{int.class,int.class,double.class,int.class}, browserX(x), browserY(y), dy, 0); return true; }
        return super.mouseScrolled(x,y,dx,dy);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && key == GLFW.GLFW_KEY_L) { focusBrowser(false); setFocused(address); address.setFocused(true); address.setHighlightPos(0); return true; }
        if (address.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) { loadAddress(); return true; }
        if (browserFocused && browser != null) { call("sendKeyPress", new Class<?>[]{int.class,long.class,int.class}, key, (long)scan, modifiers); return true; }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public boolean keyReleased(int key, int scan, int modifiers) {
        if (browserFocused && browser != null) { call("sendKeyRelease", new Class<?>[]{int.class,long.class,int.class}, key, (long)scan, modifiers); return true; }
        return super.keyReleased(key,scan,modifiers);
    }
    @Override public boolean charTyped(char character, int modifiers) {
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
        if (browser != null && !disposed) try { api.invoke(browser,"close",new Class<?>[0]); } catch(Throwable ex) { LOGGER.warn("Unable to close embedded browser", ex); }
        browser = null; disposed = true;
    }
    private void fail(Throwable error) {
        if (error instanceof VirtualMachineError fatal) throw fatal;
        if (error instanceof ThreadDeath fatal) throw fatal;
        Throwable cause = error instanceof InvocationTargetException wrapper && wrapper.getCause()!=null ? wrapper.getCause() : error;
        if (failure.isEmpty()) LOGGER.error("Embedded browser failed", cause);
        failure = ru.custommusic.Texts.tr("legacy.custommusic.m034") + cause.getClass().getSimpleName();
    }
    public boolean hasBrowser() { return browser != null && !disposed && failure.isEmpty(); }
    public String failureText() { return failure; }
    public int browserTextureId() {
        if (browser == null || disposed || !failure.isEmpty()) return 0;
        try { Object renderer = api.invoke(browser, "getRenderer", new Class<?>[0]); return (Integer)renderer.getClass().getMethod("getTextureID").invoke(renderer); }
        catch(Throwable ex) { fail(ex); return 0; }
    }
    public String browserUrl() { Object url = call("getURL",new Class<?>[0]); return url instanceof String s ? s : ""; }
    public boolean isBrowserLoading() { return Boolean.TRUE.equals(call("isLoading",new Class<?>[0])); }
    private static final class Api {
        private final Class<?> mcef = Class.forName("com.cinemamod.mcef.MCEF");
        Api() throws ClassNotFoundException {}
        boolean initialized() throws ReflectiveOperationException { return Boolean.TRUE.equals(mcef.getMethod("isInitialized").invoke(null)); }
        Object create(String url,int width,int height) throws ReflectiveOperationException { return mcef.getMethod("createBrowser",String.class,boolean.class,int.class,int.class).invoke(null,url,false,width,height); }
        Object invoke(Object target,String name,Class<?>[] signature,Object...args) throws ReflectiveOperationException {
            Method method=target.getClass().getMethod(name,signature);return method.invoke(target,args);
        }
    }
}
