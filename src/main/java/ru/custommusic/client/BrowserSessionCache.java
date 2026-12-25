package ru.custommusic.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import ru.custommusic.CustomMusic;
import ru.custommusic.SharedPlayback;

/** Personal per-client CEF session ownership, independent of the computer container GUI.
 * Entries are never synchronized to the world or other players.
 */
@EventBusSubscriber(modid=CustomMusic.ID, value=Dist.CLIENT)
public final class BrowserSessionCache {
    private static final long MAX_IDLE_MS=10 * 60_000L;
    private static final int MAX_DETACHED=4;
    private record Entry(BrowserScreen screen,long lastUsed) {}
    private static final Map<UUID, Entry> DETACHED=new HashMap<>();
    private BrowserSessionCache() {}

    public static void keep(UUID computer,BrowserScreen screen) {
        if(computer==null||screen==null)return;
        if(!DesktopLocalCapture.owns(screen))screen.suspend();
        saveTabs(computer,screen);var previous=DETACHED.put(computer,new Entry(screen,SharedPlayback.now()));
        if(previous!=null&&previous.screen()!=screen)previous.screen().removed();
        trim(SharedPlayback.now());
    }
    public static BrowserScreen take(UUID computer) {
        var entry=DETACHED.remove(computer);
        return entry==null?null:entry.screen();
    }
    public static void discard(UUID computer) {
        var entry=DETACHED.remove(computer);
        if(entry!=null)entry.screen().removed();
    }
    public static void restore(UUID computer,BrowserScreen screen){try{var file=Minecraft.getInstance().gameDirectory.toPath().resolve("config/custommusic/tabs/"+key(computer)+".json");screen.restoreTabs(readSavedTabs(file));}catch(Exception ignored){}}
    static java.util.List<String> readSavedTabs(java.nio.file.Path file)throws java.io.IOException{
        if(!java.nio.file.Files.isRegularFile(file)||java.nio.file.Files.size(file)>=65536)return java.util.List.of();
        final com.google.gson.JsonElement root;
        try{root=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file));}
        catch(com.google.gson.JsonParseException invalid){return java.util.List.of();}
        if(!root.isJsonArray())return java.util.List.of();
        // A corrupt/unsafe individual entry must not discard the rest of the
        // user's saved browser tabs. Keep the existing 16-tab restore limit.
        var urls=new java.util.ArrayList<String>();
        for(var item:root.getAsJsonArray()){
            if(!item.isJsonPrimitive()||!item.getAsJsonPrimitive().isString())continue;
            String url=BrowserProfile.web(item.getAsString());
            if(url!=null){urls.add(url);if(urls.size()==16)break;}
        }
        return java.util.List.copyOf(urls);
    }
    private static String key(UUID id){var mc=Minecraft.getInstance();String server=mc.getCurrentServer()==null?"singleplayer:"+(mc.level==null?"":mc.level.dimension().location()):mc.getCurrentServer().ip;return UUID.nameUUIDFromBytes((server+":"+mc.player.getUUID()+":"+id).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();}
    private static void saveTabs(UUID computer,BrowserScreen screen){try{var file=Minecraft.getInstance().gameDirectory.toPath().resolve("config/custommusic/tabs/"+key(computer)+".json");java.nio.file.Files.createDirectories(file.getParent());java.nio.file.Files.writeString(file,new com.google.gson.Gson().toJson(screen.savedTabs()));}catch(Exception ignored){}}
    private static void trim(long now) {
        DETACHED.entrySet().removeIf(e->{
            if(DesktopLocalCapture.owns(e.getValue().screen())||now-e.getValue().lastUsed()<=MAX_IDLE_MS)return false;
            e.getValue().screen().removed();return true;
        });
        while(DETACHED.size()>MAX_DETACHED){
            var oldest=DETACHED.entrySet().stream().filter(e->!DesktopLocalCapture.owns(e.getValue().screen())).min(java.util.Comparator.comparingLong(e->e.getValue().lastUsed())).orElse(null);
            if(oldest==null)break;discard(oldest.getKey());
        }
    }
    public static void clear() {
        for(var key:java.util.List.copyOf(DETACHED.keySet()))discard(key);
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(Minecraft.getInstance().level==null){clear();return;}
        trim(SharedPlayback.now());
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){clear();}
}
