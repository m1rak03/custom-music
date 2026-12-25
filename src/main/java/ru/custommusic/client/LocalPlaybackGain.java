package ru.custommusic.client;

import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import ru.custommusic.CustomMusic;

/** Client-thread only. Reads existing voices and listener position, never creates media or sends a packet. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class LocalPlaybackGain {
    static final KeyMapping OPEN=new KeyMapping("localmix.custommusic.quiet",org.lwjgl.glfw.GLFW.GLFW_KEY_K,"key.categories.misc");
    private static final ClientSessionScope SESSION=new ClientSessionScope();
    private static LocalMixState state;
    private static Object player,level,connection;
    private static Path file;
    private static boolean dirty,writeFailed;
    private static long retry;
    private static void flush(){
        if(!dirty||state==null||file==null)return;
        try{state.save(file);dirty=false;writeFailed=false;}
        catch(java.io.IOException|SecurityException ex){writeFailed=true;retry=System.nanoTime()+10_000_000_000L;}
    }
    private static void reset(){
        flush();state=null;file=null;player=null;level=null;connection=null;dirty=false;writeFailed=false;retry=0;
    }
    private static boolean current(Minecraft mc){
        return mc.isSameThread()&&state!=null&&mc.player!=null&&mc.player==player&&mc.level==level&&mc.getConnection()==connection;
    }
    private static boolean enter(Minecraft mc){
        if(!SESSION.enter(mc.player==null?null:mc.level,mc.getConnection(),LocalPlaybackGain::reset))return false;
        if(current(mc))return true;
        reset();var key=MediaCollectionProfile.localScopeKey();if(key==null)return false;
        file=mc.gameDirectory.toPath().resolve("config/custommusic/local-mix").resolve(key+".bin");
        state=LocalMixState.load(file);player=mc.player;level=mc.level;connection=mc.getConnection();return true;
    }
    static LocalMixState current(){return current(Minecraft.getInstance())?state:null;}
    static boolean saved(){return !writeFailed;}
    static void changed(LocalMixState expected){if(expected!=null&&current()==expected){if(!dirty)retry=System.nanoTime()+500_000_000L;dirty=true;}}
    static float roomGain(boolean personal){
        var mc=Minecraft.getInstance();if(!current(mc))return 1;
        return state.room(mc.level.dimension().location().toString(),mc.player.getX(),mc.player.getY(),mc.player.getZ(),personal);
    }
    static float sourceGain(LocalMixState.Key key,boolean personal){
        float room=roomGain(personal);return personal||key==null||current()==null?room:room*state.gain(key);
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();boolean ready=enter(mc);
        if(ready){
            if(dirty&&System.nanoTime()-retry>=0)flush();
            if(state.selected(0)!=null||state.selected(1)!=null)state.retain(ClientMusic.localMixerDecks().keySet());
        }
        while(OPEN.consumeClick())if(ready&&mc.screen==null)mc.setScreen(new LocalMixScreen(null,null));
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event){if(event.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel)SESSION.unload(event.getLevel(),LocalPlaybackGain::reset);}
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){SESSION.logout(LocalPlaybackGain::reset);}
}
