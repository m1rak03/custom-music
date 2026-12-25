package ru.custommusic.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import ru.custommusic.ComputerEntity;
import ru.custommusic.CustomMusic;
import ru.custommusic.DesktopFrameCodec;
import ru.custommusic.DisplayEntity;

import java.util.UUID;

/**
 * GPU capture starts only after an explicit Share screen action, which sends
 * captured pixels through DesktopRelayClient's independent, authenticated TCP channel.
 * No JPEG bytes enter Minecraft game packets; sensitive open GUI content CAN be shared
 * after explicit opt-in, so never broadcast private pages or passwords.
 */
@EventBusSubscriber(modid = CustomMusic.ID, value = Dist.CLIENT)
public final class DesktopLocalCapture {
    private static long interval(){return Math.max(16,1000/ru.custommusic.MediaTransportConfig.value(ru.custommusic.MediaTransportConfig.FPS));}
    private static final long PREVIEW_TTL_MS = 3_000;
    private static volatile UUID computer;
    private static String dimension;
    private static volatile boolean enabled;private static volatile BrowserScreen source;private static net.minecraft.core.BlockPos sourcePos;private static int scriptTick;
    public static boolean owns(BrowserScreen b){return enabled&&source==b&&DesktopRelayClient.isPublishing(computer);}
    public static void source(ComputerEntity c,BrowserScreen browser){if(browser==null||!enabledFor(c.id)||source==browser)return;if(source!=null){source.castScript("window.__cmCastStop?.()");}source=browser;sourcePos=c.getBlockPos();if(VideoSessions.providesPcm(browser))browser.castScript("window.__speakerRoute=true;if(typeof mainGain!=='undefined'&&mainGain)mainGain.gain.value=0");scriptTick=19;}
    private static long lastCapture;
    private static DynamicTexture texture;private static StreamTexture sourceTexture;
    private DesktopLocalCapture() {}

    public static boolean enabledFor(UUID id) {
        return enabled && id != null && id.equals(computer);
    }

    // Send after the menu commands, while the server can still check the open menu.
    static void startMovie(ComputerEntity c,BrowserScreen browser) {
        if(!enabledFor(c.id)){
            clear();
            computer=c.id;
            dimension=c.getLevel().dimension().location().toString();
            enabled=true;
        }
        if(!DesktopRelayClient.isPublishing(c.id))DesktopRelayClient.start(c);
        source(c,browser);
    }

    public static void toggle(ComputerEntity c) {
        if (c == null || !c.powered || !c.presenting) return;
        if (enabledFor(c.id)) {
            screenClosed();
            return;
        }
        clear();
        computer = c.id;
        dimension = c.getLevel().dimension().location().toString();
        enabled = true;
    }

    /** Separate explicit opt-in for publishing pixels: local preview alone is private. */
    public static void toggleBroadcast(ComputerEntity c) {
        if (c == null || !c.powered || !c.presenting) return;
        if (DesktopRelayClient.isPublishing(c.id)) {
            DesktopRelayClient.stop();
            return;
        }
        if (!enabledFor(c.id)) toggle(c);
        if (enabledFor(c.id)) DesktopRelayClient.start(c);
    }

    public static void screenClosed() {
        // The explicitly selected media surface continues after closing the computer GUI.
        // No other GUI or operating-system desktop is captured in the background.
        if(DesktopRelayClient.isPublishing(computer))return;
        enabled = false;
        DesktopRelayClient.stop();
    }

    public static int textureFor(DisplayEntity display) {
        var mc = Minecraft.getInstance();
        if (texture == null && sourceTexture==null || computer == null || mc.level == null || !display.enabled
                || display.presentedApp < 0
                || !"connected".equals(display.route) || !computer.equals(display.computerId)
                || !mc.level.dimension().location().toString().equals(dimension)) return 0;
        if (System.currentTimeMillis() - lastCapture > PREVIEW_TTL_MS) {
            return 0;
        }
        return sourceTexture!=null?sourceTexture.getId():texture.getId();
    }

    /** Existing local opt-in capture on the exact paired terminal; no network lease is requested. */
    static int textureForStation(ComputerEntity tower){
        var mc=Minecraft.getInstance();
        if(tower==null||mc.level==null||mc.player==null||tower.getLevel()!=mc.level||tower.isRemoved()||
                !tower.stationReady()||!tower.powered||!tower.presenting||!tower.canView(mc.player)||!enabledFor(tower.id)||
                !mc.level.dimension().location().toString().equals(dimension)||System.currentTimeMillis()-lastCapture>PREVIEW_TTL_MS)return 0;
        return sourceTexture!=null?sourceTexture.getId():texture!=null?texture.getId():0;
    }

    static double textureAspect(int id) {
        if(id>0&&sourceTexture!=null&&sourceTexture.getId()==id)return sourceTexture.aspect();
        // The completed Minecraft desktop snapshot is explicitly converted to these fixed dimensions.
        return ProjectionPicture.captureAspect(DesktopFrameCodec.WIDTH,DesktopFrameCodec.HEIGHT);
    }

    @SubscribeEvent
    public static void onScreenRendered(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof ComputerScreen screen)) return;
        var c = screen.getMenu().computer();
        if (c == null || !enabledFor(c.id) || !c.powered || !c.presenting) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().toString().equals(dimension)) return;
        if(source!=null&&DesktopRelayClient.isPublishing(computer)){captureSource();return;}
        long now = System.currentTimeMillis();
        if (now - lastCapture < interval()) return;
        lastCapture = now; // Throttle even on failure; no retry storm on GPU errors.
        try (NativeImage framebuffer = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            if (framebuffer.getWidth() < 1 || framebuffer.getHeight() < 1) return;
            if (texture == null) texture = new DynamicTexture(DesktopFrameCodec.WIDTH, DesktopFrameCodec.HEIGHT, true);
            NativeImage pixels = texture.getPixels();
            if (pixels == null) { clear(); return; }
            // Sample from the completed GUI framebuffer. Never retain a full-size screenshot.
            for (int y = 0; y < DesktopFrameCodec.HEIGHT; y++) {
                int sy = (int) ((long) y * framebuffer.getHeight() / DesktopFrameCodec.HEIGHT);
                for (int x = 0; x < DesktopFrameCodec.WIDTH; x++) {
                    int sx = (int) ((long) x * framebuffer.getWidth() / DesktopFrameCodec.WIDTH);
                    pixels.setPixelRGBA(x, y, framebuffer.getPixelRGBA(sx, sy));
                }
            }
            texture.upload();
            DesktopRelayClient.submit(pixels);
        } catch (RuntimeException error) {
            // Disable capture on repeated native/GL errors rather than making GUI unusable.
            clear();
            com.mojang.logging.LogUtils.getLogger().warn("Local desktop preview disabled: {}", error.toString());
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        // Do not rely on a visible television for eviction: an abandoned preview must
        // release its GPU texture even if no device is rendered anymore.
        if (texture == null && sourceTexture==null && !enabled) return;
        if(enabled&&source!=null&&DesktopRelayClient.isPublishing(computer)){
            var mc=Minecraft.getInstance();if(mc.level==null||sourcePos==null||!mc.level.hasChunkAt(sourcePos)||!(mc.level.getBlockEntity(sourcePos) instanceof ComputerEntity c)||!c.id.equals(computer)||!c.powered||(!c.presenting&&!DesktopRelayClient.starting())){clear();return;}
            if(!VideoSessions.providesPcm(source)){
                source.tick();
                if(++scriptTick%20==0)source.captureSharedAudio();
            }
            captureSource();return;
        }
        var mc = Minecraft.getInstance();
        if (mc.level == null || dimension == null
                || !dimension.equals(mc.level.dimension().location().toString())
                || (texture != null && System.currentTimeMillis() - lastCapture > PREVIEW_TTL_MS)) {
            clear();
        }
    }

    @SubscribeEvent public static void render(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event){if(enabled&&source!=null&&DesktopRelayClient.isPublishing(computer))captureSource();}
    private static void captureSource(){
        long now=System.currentTimeMillis();if(source==null||now-lastCapture<interval())return;
        try{var session=VideoSessions.session(computer);VideoSessions.Frame crop=null;if(session!=null&&session.browser==source){if(session.frame==null||!session.frame.valid())return;crop=session.frame;}
         var frame=BrowserSurfaceCapture.capture(source,ru.custommusic.MediaTransportConfig.value(ru.custommusic.MediaTransportConfig.WIDTH),ru.custommusic.MediaTransportConfig.value(ru.custommusic.MediaTransportConfig.HEIGHT),crop);if(frame==null)return;lastCapture=now;
         DesktopRelayClient.submit(frame);
         if(sourceTexture==null)sourceTexture=new StreamTexture();
         sourceTexture.upload(frame);
        }catch(RuntimeException error){com.mojang.logging.LogUtils.getLogger().debug("Retrying media surface capture",error);}
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    public static void clear() {
        enabled = false;if(source!=null){source.castScript("window.__cmCastStop?.()");}source=null;sourcePos=null;
        DesktopRelayClient.stop();
        computer = null;
        dimension = null;
        lastCapture = 0;
        if (texture != null) { texture.close(); texture = null; }if(sourceTexture!=null){sourceTexture.close();sourceTexture=null;}
    }
}
