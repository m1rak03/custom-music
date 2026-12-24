package ru.custommusic.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Private appearance and taskbar pins; server theme, shortcuts and media are kept separately. */
final class DesktopAppearance {
    enum Theme { FOLLOW_PC, OCEAN, SLATE, SAND, FOREST, MIDNIGHT }
    record Palette(int background, int stripes, int bar) {}
    private static final List<RecentApplications.App> DEFAULT_PINS = List.of(
        RecentApplications.App.BROWSER, RecentApplications.App.MUSIC, RecentApplications.App.DEVICES,
        RecentApplications.App.VIDEO, RecentApplications.App.SETTINGS, RecentApplications.App.FILES,
        RecentApplications.App.SYSTEM, RecentApplications.App.WEB_DISPLAY);
    private final Path file;
    private Theme theme=Theme.FOLLOW_PC;
    private final List<RecentApplications.App> pins = new ArrayList<>(DEFAULT_PINS);
    private boolean error, readOnly;

    DesktopAppearance(Path file) {
        this.file = file;
        try {
            var root=DesktopLocalFile.read(file);
            if(root==null)return;
            var loadedTheme=Theme.valueOf(root.get("theme").getAsString());
            var list=root.getAsJsonArray("pins");
            if(list.size()>DEFAULT_PINS.size())throw new IOException("Too many taskbar pins");
            var loadedPins=new ArrayList<RecentApplications.App>();
            for(var value:list) {
                var app=RecentApplications.App.valueOf(value.getAsString());
                if(!DEFAULT_PINS.contains(app)||loadedPins.contains(app))throw new IOException("Invalid pin");
                loadedPins.add(app);
            }
            theme=loadedTheme; pins.clear(); pins.addAll(loadedPins);
        } catch (IOException|RuntimeException ex) {
            error=readOnly=true; // Never destroy data from an unknown/newer profile.
        }
    }

    Theme theme(){return theme;}
    List<RecentApplications.App> pins(){return List.copyOf(pins);}
    boolean hasError(){return error;}
    boolean sessionOnly(){return file==null;}

    void theme(Theme selected){
        if(selected==null||theme==selected)return;
        theme=selected;save();
    }

    static Palette defaultPalette(int sharedTheme){
        return switch(sharedTheme){
            case 0 -> new Palette(0xff263f51,0xff2c4a59,0xff1b2938);
            case 1 -> new Palette(0xff293449,0xff2c4a59,0xff1b2938);
            default -> new Palette(0xff48413c,sharedTheme==2?0xff514940:0xff2c4a59,0xff1b2938);
        };
    }

    Palette palette(int sharedTheme){
        return switch(theme){
            case FOLLOW_PC -> defaultPalette(sharedTheme);
            case OCEAN -> defaultPalette(0);
            case SLATE -> defaultPalette(1);
            case SAND -> defaultPalette(2);
            case FOREST -> new Palette(0xff233b33,0xff305047,0xff182e28);
            case MIDNIGHT -> new Palette(0xff22263d,0xff303754,0xff171a2b);
        };
    }

    void toggle(RecentApplications.App app){
        if(!DEFAULT_PINS.contains(app))return;
        if(!pins.remove(app))pins.add(app);
        save();
    }

    void move(RecentApplications.App app,int delta){
        int index=pins.indexOf(app);
        if(index<0)return;
        int next=Math.clamp(index+Integer.signum(delta),0,pins.size()-1);
        if(next==index)return;
        pins.remove(index);pins.add(next,app);save();
    }

    /** Unpinning a running/minimized app never makes its window inaccessible. */
    List<RecentApplications.App> taskbar(List<RecentApplications.App> running){
        var rows=new ArrayList<>(pins);
        for(var app:DEFAULT_PINS)if(running.contains(app)&&!rows.contains(app))rows.add(app);
        return List.copyOf(rows);
    }

    /** Pin order first, remaining app choices afterward. */
    List<RecentApplications.App> choices(){return taskbar(DEFAULT_PINS);}

    void reset(){theme=Theme.FOLLOW_PC;pins.clear();pins.addAll(DEFAULT_PINS);save();}

    private void save(){
        if(readOnly)return;
        var root=new JsonObject();root.addProperty("schema",1);root.addProperty("theme",theme.name());
        var entries=new JsonArray();pins.forEach(app->entries.add(app.name()));root.add("pins",entries);
        try{
            DesktopLocalFile.replace(file,root);error=false;
        }catch(IOException|RuntimeException ex){error=true;}
    }
}
