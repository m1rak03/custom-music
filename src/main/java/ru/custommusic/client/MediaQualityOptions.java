package ru.custommusic.client;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import ru.custommusic.AdaptiveQualityPolicy;

/** Pure UI choices; never writes either configuration or a sender's adaptive state. */
final class MediaQualityOptions {
    private static final List<AdaptiveQualityPolicy.Profile> PRESETS=List.of(
        new AdaptiveQualityPolicy.Profile(1280,720,30,82),
        new AdaptiveQualityPolicy.Profile(1920,1080,30,85),
        new AdaptiveQualityPolicy.Profile(1280,720,60,82),
        new AdaptiveQualityPolicy.Profile(854,480,20,78));
    private MediaQualityOptions(){}
    static AdaptiveQualityPolicy.Profile next(AdaptiveQualityPolicy.Profile current){
        int index=-1;
        for(int i=0;i<PRESETS.size();i++){
            var p=PRESETS.get(i);
            // Preserve the previous manual cycle, including recognition of
            // custom JPEG quality at an existing resolution/FPS.
            if(p.width()==current.width()&&p.height()==current.height()&&p.fps()==current.fps())index=i;
        }
        return PRESETS.get((index+1)%PRESETS.size());
    }
    static int textureLimit(int existing,int requested,boolean auto){
        // Explicit legacy manual preset selection can enlarge the local
        // texture limit. Auto ceiling selection never changes that limit.
        return auto?existing:Math.max(existing,requested);
    }
    record Context(Object level,Object connection,Object player,Object menu,Object parent,Object wall,UUID surface){
        boolean matches(Context live){
            return live!=null&&level!=null&&connection!=null&&player!=null&&menu!=null&&parent!=null&&wall!=null&&surface!=null
                &&level==live.level&&connection==live.connection&&player==live.player&&menu==live.menu&&parent==live.parent
                &&wall==live.wall&&Objects.equals(surface,live.surface);
        }
    }
    static boolean editable(boolean current,boolean localHost,boolean loaded){return current&&localHost&&loaded;}
    /** Keep both settings controls reachable even when the wall's navigation bar is narrow. */
    record Toolbar(int networkX,int qualityX,int y,int networkWidth,int qualityWidth,int videoTop){
        static Toolbar fit(int width,int afterNavigation){
            int available=width-afterNavigation-8;
            if(available>=124){
                int network=Math.min(120,Math.max(60,Math.min(available-64,available*3/5)));
                int quality=Math.min(150,available-network-4);
                return new Toolbar(afterNavigation,afterNavigation+network+4,6,network,quality,59);
            }
            int first=Math.max(1,(width-20)/2);
            return new Toolbar(8,12+first,56,first,Math.max(1,width-20-first),83);
        }
    }
    record Layout(float scale,int width,int height,int x,int content){
        static Layout fit(int width,int height){return fit(width,height,100);}
        static Layout fit(int width,int height,int percent){
            var viewport=UiViewport.fit(width,height,360,300,percent);
            float scale=viewport.scale();
            int vw=viewport.width(),vh=viewport.height();
            int content=Math.min(440,vw-24);
            return new Layout(scale,vw,vh,(vw-content)/2,content);
        }
    }
}
