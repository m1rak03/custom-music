package ru.custommusic.client;

import java.util.*;
import java.nio.file.Path;
import net.minecraft.world.InteractionHand;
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
    private static final PortableFileChoice choices=new PortableFileChoice();
    private static PortablePlayerSound personal;
    private static UUID personalDevice;
    private static Path selected;
    private static String privateStatus="private_hint";
    private static long personalStart;
    static boolean carries(UUID id){
        var p=Minecraft.getInstance().player;
        if(id==null||p==null||!p.isAlive()||p.isSpectator())return false;
        int found=0;
        for(var list:List.of(p.getInventory().items,p.getInventory().offhand))for(var stack:list)
            if(id.equals(PortableMusicPlayerItem.id(stack))&&++found>1)return false;
        return found==1;
    }
    private static void haltPersonal(){
        var old=personal;personal=null;if(old!=null)old.dispose();
    }
    private static void forgetPersonal(){
        choices.cancel();haltPersonal();selected=null;personalDevice=null;privateStatus="private_hint";
    }
    private static boolean muted(Minecraft mc,boolean self){
        return PortablePlayerPolicy.muted(mc.options.getSoundSourceVolume(SoundSource.MASTER),
            mc.options.getSoundSourceVolume(SoundSource.RECORDS),LocalPlaybackGain.roomGain(self));
    }
    private static int heldSlot(Minecraft mc,InteractionHand hand){
        return hand==InteractionHand.MAIN_HAND?mc.player.getInventory().selected:40;
    }
    private static void startPersonal(UUID device,Path file){
        if(!carries(device)||active!=null&&self(active.cue))return;
        haltPersonal();personalDevice=device;selected=file;
        var mc=Minecraft.getInstance();
        if(muted(mc,true)){privateStatus="muted";return;}
        if(active!=null)clear(); // private listening takes priority over nearby playback
        if(ClientMusic.outputCount()+HeadphonesClient.outputCount()+DesktopAudio.count()+VideoAudio.outputCount()>=MediaLimitsConfig.value(MediaLimitsConfig.OUTPUTS)||AudioDecoderBudget.active()>=MediaLimitsConfig.value(MediaLimitsConfig.AUDIO)){privateStatus="busy";return;}
        personal=new PortablePlayerSound(file,device);personalStart=mc.level.getGameTime();privateStatus="private_hint";
        mc.getSoundManager().play(personal);
    }
    private static void privateTick(Minecraft mc){
        if(personalDevice!=null&&!carries(personalDevice)){forgetPersonal();return;}
        var v=personal;if(v==null)return;
        if(muted(mc,true)){
            // Stop instead of silently feeding OpenAL and holding a decoder until EOF.
            haltPersonal();privateStatus="muted";mc.player.displayClientMessage(tr(privateStatus),true);return;
        }
        if(v.prepared())privateStatus="private_playing";
        if(v.transientLimit()||v.ended()||!mc.isPaused()&&mc.level.getGameTime()-personalStart>60&&!mc.getSoundManager().isActive(v)){
            privateStatus=v.transientLimit()?"busy":v.decoderFailed()?"file_error":!v.ended()&&!v.drained()?"output_error":"stopped";
            haltPersonal();if(!privateStatus.equals("stopped"))mc.player.displayClientMessage(tr(privateStatus),true);
        }
    }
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
                var other=h==InteractionHand.MAIN_HAND?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
                var action=PortablePlayerPolicy.action(active!=null&&self(active.cue),PortableMusicPlayerItem.publishedDisc(mc.player.getItemInHand(other)));
                switch(action){
                    case STOP_SHARED -> {clear();expectSelfUntil=-1;ownSession=null;}
                    case START_SHARED -> {forgetPersonal();expectSelfUntil=mc.level.getGameTime()+300;ownSession=null;}
                    case PRIVATE_PANEL -> {
                        expectSelfUntil=-1;ownSession=null;
                        UUID id=PortableMusicPlayerItem.id(mc.player.getItemInHand(h));
                        if(id==null){mc.player.displayClientMessage(tr("initializing"),true);return;}
                        if(carries(id))mc.setScreen(new Options(h,new PortableDeviceBinding(heldSlot(mc,h),id)));
                    }
                }
            };
        });}
    }
    private static boolean current(Minecraft mc){return mc.isSameThread()&&SCOPE.enter(mc.player==null?null:mc.level,mc.getConnection(),PortablePlayerClient::reset);}
    private static void clear(){var old=active;active=null;if(old!=null)old.close();}
    private static void reset(){forgetPersonal();clear();opted=false;ownSession=null;expectSelfUntil=-1;orphanResync=-100;deniedUntil=-1;}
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
        if(!allowed(c)||personal!=null&&!self(c))return;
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
        privateTick(mc);
        if(PANEL.consumeClick()&&mc.screen==null)mc.setScreen(new Options(null,null));
        var a=active;if(a==null)return;long now=mc.level.getGameTime();
        if(!allowed(a.cue)||now-a.received>55||now<a.received){clear();return;}
        if(mc.isPaused())return;
        if(a.failed)return; // Do not repeatedly allocate a faulty decoder on heartbeat.
        if(a.sound!=null&&a.sound.transientLimit()){a.close();a.blocked=true;a.lastRearm=now;}
        if(a.sound!=null&&a.sound.ended()&&!a.blocked){
            if(a.sound.decoderFailed()&&self(a.cue))mc.player.displayClientMessage(tr("file_error"),true);
            a.close();a.failed=true;return;
        }
        int occupied=ClientMusic.outputCount()+HeadphonesClient.outputCount()+DesktopAudio.count()+VideoAudio.outputCount()-count();
        boolean muted=muted(mc,self(a.cue));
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
    public static int count(){return (personal==null?0:1)+(active!=null&&active.sound!=null?1:0);}
    private static Component tr(String k,Object... args){return Component.translatable("portable.custommusic."+k,args);}
    private static final class Options extends Screen{
        private final InteractionHand hand;
        private final PortableDeviceBinding binding;
        private final UUID device;
        private Button toggle,choose,play;
        private boolean picking,invalidated;
        Options(InteractionHand hand,PortableDeviceBinding binding){
            super(tr(hand==null?"panel":"private_panel"));this.hand=hand;this.binding=binding;device=binding==null?null:binding.id();
        }
        private boolean bound(){
            if(invalidated||hand==null||binding==null||minecraft==null||minecraft.player==null)return false;
            boolean same=binding.matches(heldSlot(minecraft,hand),PortableMusicPlayerItem.id(minecraft.player.getItemInHand(hand)))&&carries(device);
            if(!same)invalidated=true; // Once invalidated, only another explicit use may bind a new screen.
            return same;
        }
        @Override public void tick(){
            if(toggle!=null){toggle.setMessage(label());toggle.active=opted||minecraft==null||minecraft.level==null||minecraft.level.getGameTime()>=deniedUntil;}
            if(choose!=null){
                boolean permitted=bound()&&(active==null||!self(active.cue));
                choose.active=permitted&&!picking;play.active=permitted&&!picking&&device!=null&&device.equals(personalDevice)&&selected!=null;
                play.setMessage(tr(personal==null?"replay":"private_stop"));
            }
        }
        private Component label(){return tr("toggle",tr(opted?"listen_on":"listen_off"));}
        private void pick(){
            if(!bound()||picking)return;
            long ticket=choices.begin(device);picking=true;tick();
            MediaFilePicker.choose(true,path->{
                picking=false;
                if(minecraft.screen!=this||!choices.take(ticket,bound()?device:null)||path==null)return;
                startPersonal(device,path);tick();
            });
        }
        @Override public void removed(){choices.cancel();super.removed();}
        @Override protected void init(){int w=Math.min(280,Math.max(40,width-12)),x=(width-w)/2, y=height/2-(hand==null?12:34);
            if(hand!=null){
                choose=addRenderableWidget(Button.builder(tr("choose_file"),b->pick()).bounds(x,y,w,20).build());y+=22;
                play=addRenderableWidget(Button.builder(tr("replay"),b->{if(!bound())return;if(personal!=null){haltPersonal();privateStatus="stopped";}else if(selected!=null&&device.equals(personalDevice))startPersonal(device,selected);tick();}).bounds(x,y,w,20).build());y+=22;
            }
            toggle=addRenderableWidget(Button.builder(label(),b->{opted=!opted;if(!opted&&active!=null&&!self(active.cue))clear();
                PacketDistributor.sendToServer(new PortablePlayerNetwork.Listen(opted));b.setMessage(label());
            }).bounds(x,y,w,20).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->onClose()).bounds(x,y+22,w,20).build());tick();
        }
        @Override public void render(GuiGraphics g,int x,int y,float pt){
            super.render(g,x,y,pt);int center=width/2;
            g.drawCenteredString(font,title,center,height/2-(hand==null?35:75),0xffffff);
            if(hand!=null){
                Component status=tr(device!=null&&device.equals(personalDevice)?privateStatus:"private_hint");
                g.drawCenteredString(font,font.plainSubstrByWidth(status.getString(),Math.max(8,width-8)),center,height/2-61,0xc8dbdd);
                if(device!=null&&device.equals(personalDevice)&&selected!=null)g.drawCenteredString(font,font.plainSubstrByWidth(selected.getFileName().toString(),Math.max(8,width-8)),center,height/2-48,0x99bbbb);
            }
        }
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
