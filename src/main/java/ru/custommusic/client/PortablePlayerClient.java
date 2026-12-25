package ru.custommusic.client;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import ru.custommusic.*;

/** Never opens a screen or opts a listener in as a result of a server packet. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class PortablePlayerClient {
    private static final KeyMapping PANEL=new KeyMapping("portable.custommusic.listen_key",GLFW.GLFW_KEY_SEMICOLON,"key.categories.misc");
    private static final ClientSessionScope SCOPE=new ClientSessionScope();
    private static boolean opted;
    private static UUID ownSession;
    private static long expectSelfUntil=-1,orphanResync=-100,deniedUntil=-1;
    private static Active active;
    private static final class Active{
        final PortablePlayerNetwork.Cue cue;final PortableAudioPipe pipe;long received;
        long lastRequest=Long.MIN_VALUE,lastRearm=-100;int requested=-1;PortablePlayerSound sound;boolean blocked,failed;
        Active(PortablePlayerNetwork.Cue c,long now){cue=c;pipe=new PortableAudioPipe(c.start(),c.end());received=now;}
        void close(){pipe.close();if(sound!=null)sound.dispose();sound=null;}
    }
    private PortablePlayerClient(){}
    @EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Register{
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e){e.register(PANEL);}
        @SubscribeEvent public static void setup(FMLClientSetupEvent e){e.enqueueWork(()->{
            PortablePlayerNetwork.refused=()->{if(current(Minecraft.getInstance())){opted=false;deniedUntil=Minecraft.getInstance().level.getGameTime()+21;if(active!=null&&!self(active.cue))clear();}};
            PortablePlayerNetwork.cue=PortablePlayerClient::cue;PortablePlayerNetwork.slice=PortablePlayerClient::slice;
            PortablePlayerNetwork.stop=s->{if(active!=null&&active.cue.handle().equals(s.handle()))clear();};
            PortableMusicPlayerItem.onLocalUse=h->{var mc=Minecraft.getInstance();if(!current(mc))return;
                if(active!=null&&active.cue.carrier().equals(mc.player.getUUID())){clear();expectSelfUntil=-1;}
                else expectSelfUntil=mc.level.getGameTime()+300;ownSession=null;
            };
        });}
    }
    private static boolean current(Minecraft mc){return mc.isSameThread()&&SCOPE.enter(mc.player==null?null:mc.level,mc.getConnection(),PortablePlayerClient::reset);}
    private static void clear(){var old=active;active=null;if(old!=null)old.close();}
    private static void reset(){clear();opted=false;ownSession=null;expectSelfUntil=-1;orphanResync=-100;deniedUntil=-1;}
    private static boolean self(PortablePlayerNetwork.Cue c){var p=Minecraft.getInstance().player;return p!=null&&p.getUUID().equals(c.carrier());}
    static boolean allowed(PortablePlayerNetwork.Cue c){
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||!mc.level.dimension().location().toString().equals(c.dimension()))return false;
        var owner=mc.level.getPlayerByUUID(c.carrier());
        if(owner==null||!owner.isAlive()||owner.isSpectator()||!mc.player.isAlive()||mc.player.isSpectator())return false;
        boolean own=self(c);
        if(own&&(!c.session().equals(ownSession)||!(mc.player.getInventory().items.stream().anyMatch(stack->stack.is(CustomMusic.PORTABLE_MUSIC_PLAYER.get()))||mc.player.getInventory().offhand.stream().anyMatch(stack->stack.is(CustomMusic.PORTABLE_MUSIC_PLAYER.get())))))return false;
        return PortablePlayerPolicy.canHear(own,opted,true,distance(mc.player,owner));
    }
    static double distance(net.minecraft.world.entity.player.Player a,net.minecraft.world.entity.player.Player b){
        return ru.custommusic.compat.MovingAudio.worldPosition(a.level(),a.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(b.level(),b.position()));
    }
    private static void cue(PortablePlayerNetwork.Cue c){
        var mc=Minecraft.getInstance();if(!current(mc))return;
        long now=mc.level.getGameTime();
        if(!c.heartbeat()&&self(c)&&expectSelfUntil>=now){ownSession=c.session();expectSelfUntil=-1;}
        if(!allowed(c))return;
        if(active!=null&&active.cue.handle().equals(c.handle())){active.received=now;return;}
        if(c.heartbeat()){ // Following a local range/availability transition the old read cursor is stale.
            if(now-orphanResync>=35){orphanResync=now;PacketDistributor.sendToServer(new PortablePlayerNetwork.Resync(c.handle()));}
            return;
        }
        clear();active=new Active(c,now);
    }
    private static void slice(PortablePlayerNetwork.Slice slice){
        var a=active;if(a==null||!a.cue.handle().equals(slice.handle())||a.requested!=slice.offset()||!allowed(a.cue))return;
        if(a.pipe.accept(slice.offset(),slice.data())){a.requested=-1;a.lastRequest=Long.MIN_VALUE;}
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        var mc=Minecraft.getInstance();if(!current(mc))return;
        if(PANEL.consumeClick()&&mc.screen==null)mc.setScreen(new Options());
        var a=active;if(a==null)return;long now=mc.level.getGameTime();
        if(!allowed(a.cue)||now-a.received>55||now<a.received){clear();return;}
        if(mc.isPaused())return;
        if(a.failed)return; // Do not repeatedly allocate a faulty decoder on heartbeat.
        if(a.sound!=null&&a.sound.transientLimit()){a.close();a.blocked=true;a.lastRearm=now;}
        if(a.sound!=null&&a.sound.ended()&&!a.blocked){a.close();a.failed=true;return;}
        int occupied=ClientMusic.outputCount()+HeadphonesClient.outputCount()+DesktopAudio.count()+VideoAudio.outputCount()-count();
        boolean muted=mc.options.getSoundSourceVolume(SoundSource.MASTER)<=0||mc.options.getSoundSourceVolume(SoundSource.RECORDS)<=0||LocalPlaybackGain.roomGain(self(a.cue))<=0;
        boolean decoderBusy=a.sound==null&&AudioDecoderBudget.active()>=MediaLimitsConfig.value(MediaLimitsConfig.AUDIO);
        if(muted||decoderBusy||occupied>=MediaLimitsConfig.value(MediaLimitsConfig.OUTPUTS)){
            if(!a.blocked){a.close();a.blocked=true;}return; // Never fetch media while locally muted.
        }
        if(a.blocked){
            if(now-a.lastRearm>=35){a.lastRearm=now;PacketDistributor.sendToServer(new PortablePlayerNetwork.Resync(a.cue.handle()));}
            return;
        }
        int wanted=a.pipe.wanted();
        if(wanted>=0&&(a.requested!=wanted||now-a.lastRequest>=5)){
            a.requested=wanted;a.lastRequest=now;PacketDistributor.sendToServer(new PortablePlayerNetwork.Read(a.cue.handle(),wanted));
        }
        if(a.sound==null&&a.pipe.ready()){
            a.sound=new PortablePlayerSound(a.cue,a.pipe);mc.getSoundManager().play(a.sound);
        }
    }
    public static int count(){return active!=null&&active.sound!=null?1:0;}
    private static Component tr(String k,Object... args){return Component.translatable("portable.custommusic."+k,args);}
    private static final class Options extends Screen{
        private Button toggle;
        Options(){super(tr("panel"));}
        @Override public void tick(){if(toggle!=null){toggle.setMessage(label());toggle.active=opted||minecraft==null||minecraft.level==null||minecraft.level.getGameTime()>=deniedUntil;}}
        private Component label(){return tr("toggle",tr(opted?"listen_on":"listen_off"));}
        @Override protected void init(){int w=Math.min(260,Math.max(40,width-12));
            toggle=addRenderableWidget(Button.builder(label(),b->{opted=!opted;if(!opted&&active!=null&&!self(active.cue))clear();
                PacketDistributor.sendToServer(new PortablePlayerNetwork.Listen(opted));b.setMessage(label());
            }).bounds((width-w)/2,height/2-10,w,20).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->onClose()).bounds((width-w)/2,height/2+16,w,20).build());
        }
        @Override public void render(GuiGraphics g,int x,int y,float pt){super.render(g,x,y,pt);g.drawCenteredString(font,title,width/2,height/2-35,0xffffff);}
        @Override public boolean isPauseScreen(){return false;}
    }
    @SubscribeEvent public static void tooltip(ItemTooltipEvent e){
        if(!e.getItemStack().is(CustomMusic.PORTABLE_MUSIC_PLAYER.get()))return;
        e.getToolTip().add(tr("controls",PANEL.getTranslatedKeyMessage()).copy().withStyle(ChatFormatting.GRAY));
        e.getToolTip().add(Screen.hasShiftDown()?Component.literal("By cossano").withStyle(ChatFormatting.GRAY):
            Component.translatable("cosmetic.custommusic.credit_hint").withStyle(ChatFormatting.DARK_GRAY));
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){SCOPE.logout(PortablePlayerClient::reset);}
    @SubscribeEvent public static void unload(LevelEvent.Unload e){SCOPE.unload(e.getLevel(),PortablePlayerClient::reset);}
}
