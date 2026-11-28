package ru.custommusic.testing;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import ru.custommusic.*;
import ru.custommusic.client.*;
import java.nio.file.*;

/** Dev-only visual QA in a copied disposable world. Never loaded from the release JAR. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public class ClientUiSmoke {
    private static int stage,ticks,wait;
    private static BlockPos base;
    private static Path folder;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(Boolean.getBoolean("custommusic.extrasSmoke") || Boolean.getBoolean("custommusic.remoteSmoke") || Boolean.getBoolean("custommusic.cinemaSmoke") || Boolean.getBoolean("custommusic.librarySmoke") || Boolean.getBoolean("custommusic.sharedSmoke") || Boolean.getBoolean("custommusic.channelSmoke") || Boolean.getBoolean("custommusic.projectorSmoke") || Boolean.getBoolean("custommusic.tvSmoke") || Boolean.getBoolean("custommusic.videoSmoke") || !Boolean.getBoolean("custommusic.uiSmoke") || Boolean.getBoolean("custommusic.browserSmoke") || Boolean.getBoolean("custommusic.engineeringSmoke") || Boolean.getBoolean("custommusic.speakerSmoke") || Boolean.getBoolean("custommusic.computerSmoke")) return;
        Minecraft mc=Minecraft.getInstance();
        if(mc.getOverlay()!=null || mc.player==null || mc.level==null || mc.getSingleplayerServer()==null) return;
        try {
            mc.options.pauseOnLostFocus=false;
            if(++wait>1800) throw new IllegalStateException("UI smoke timed out at stage "+stage+" screen="+mc.screen);
            if(stage==0) {
                ClientModelChecks.verify(mc);folder=mc.gameDirectory.toPath().resolve("ui-captures");Files.createDirectories(folder);
                base=mc.player.blockPosition().offset(2,0,2);stage=1;
                mc.getSingleplayerServer().execute(()->{
                    var sp=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());var level=sp.serverLevel();
                    level.setBlockAndUpdate(base,CustomMusic.ENGINEERING.get().defaultBlockState());
                    level.setBlockAndUpdate(base.offset(1,0,0),CustomMusic.WRITER.get().defaultBlockState());
                    level.setBlockAndUpdate(base.offset(2,0,0),CustomMusic.PLAYER.get().defaultBlockState());
                    level.setBlockAndUpdate(base.offset(3,0,0),CustomMusic.RADIO.get().defaultBlockState());
                });return;
            }
            if(stage==1 && ++ticks>30) {open(mc,0);stage=2;ticks=0;return;}
            if(stage==2 && mc.screen instanceof EngineeringScreen && ++ticks>20) {capture(mc,"01-engineering");open(mc,1);stage=3;ticks=0;return;}
            if(stage==3 && mc.screen instanceof MusicScreen && ++ticks>20) {capture(mc,"02-writer");open(mc,2);stage=4;ticks=0;return;}
            if(stage==4 && mc.screen instanceof MusicScreen && ++ticks>20) {capture(mc,"03-player");open(mc,3);stage=5;ticks=0;return;}
            if(stage==5 && mc.screen instanceof MusicScreen && ++ticks>20) {capture(mc,"04-radio");mc.setScreen(new FmRadioScreen(mc.screen,base.offset(3,0,0)));stage=6;ticks=0;return;}
            if(stage==6 && ++ticks>120 && (ticks>400 || mc.screen instanceof FmRadioScreen fm && fm.stationCount()>0)) {
                capture(mc,"05-fm");
                String html="<html><meta charset='utf-8'><body style='background:#192421;color:#efddbc;font-family:Arial;padding:40px'><h1>МИНИ-БРАУЗЕР В MINECRAFT</h1><p>Настоящая страница Chromium внутри игры.</p><button style='padding:12px;background:#cc9966;border:0' onclick=\"document.getElementById('state').textContent='JavaScript работает'\">Проверить JavaScript</button><p id='state'>Своя музыка · версия 1.3</p></body></html>";
                mc.setScreen(new BrowserScreen(mc.screen,"data:text/html;charset=utf-8,"+java.net.URLEncoder.encode(html,java.nio.charset.StandardCharsets.UTF_8).replace("+","%20")));stage=7;ticks=0;return;
            }
            if(stage==7 && mc.screen instanceof BrowserScreen browser && ++ticks>80 && browser.hasBrowser() && browser.browserTextureId()>0 && !browser.isBrowserLoading()) {
                capture(mc,"06-browser");
                Files.writeString(folder.resolve("result.txt"),"PASS: every block face texture resolved; engineer, writer, player, radio, FM screens and real Chromium page rendered in Minecraft.");
                LOG.info("CUSTOMMUSIC_UI_SMOKE PASS");mc.stop();stage=7;
            }
        } catch(Exception ex) {
            LOG.error("CUSTOMMUSIC_UI_SMOKE FAIL",ex);
            try {Files.writeString(mc.gameDirectory.toPath().resolve("ui-smoke-failure.txt"),ex.toString());}catch(Exception ignored){}
            mc.stop();stage=7;
        }
    }
    private static void open(Minecraft mc,int index) {
        if(mc.screen!=null) mc.screen.onClose();
        var id=mc.player.getUUID();mc.getSingleplayerServer().execute(()->{
            var sp=mc.getSingleplayerServer().getPlayerList().getPlayer(id);BlockPos pos=base.offset(index,0,0);
            if(index==0) sp.openMenu(new SimpleMenuProvider((menu,inv,p)->new EngineeringMenu(menu,inv,pos),Component.literal("Инженерный стол")),pos);
            else if(sp.serverLevel().getBlockEntity(pos) instanceof MusicEntity entity) sp.openMenu(entity,pos);
        });
    }
    private static void capture(Minecraft mc,String name) throws Exception {
        try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {image.writeToFile(folder.resolve(name+".png"));}
    }
}
