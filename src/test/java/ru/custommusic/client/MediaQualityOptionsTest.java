package ru.custommusic.client;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import ru.custommusic.AdaptiveQualityPolicy.Profile;
import static org.junit.jupiter.api.Assertions.*;

class MediaQualityOptionsTest {
    @Test void retainsManualPresetCycleAndCustomProfileFallback(){
        var p1=new Profile(1280,720,30,82);var p2=new Profile(1920,1080,30,85);
        var p3=new Profile(1280,720,60,82);var p4=new Profile(854,480,20,78);
        assertEquals(p2,MediaQualityOptions.next(p1));assertEquals(p3,MediaQualityOptions.next(p2));
        assertEquals(p4,MediaQualityOptions.next(p3));assertEquals(p1,MediaQualityOptions.next(p4));
        assertEquals(p2,MediaQualityOptions.next(new Profile(1280,720,30,90)),"Legacy cycle matches width, height and FPS");
        assertEquals(p1,MediaQualityOptions.next(new Profile(640,360,15,70)),"A custom profile cycles to original default");
    }
    @Test void autoCeilingSelectionNeverRaisesOrLowersIndependentTextureCap(){
        assertEquals(1280,MediaQualityOptions.textureLimit(1280,1920,true));
        assertEquals(1920,MediaQualityOptions.textureLimit(1920,854,true));
        assertEquals(1920,MediaQualityOptions.textureLimit(1280,1920,false),"Explicit manual preset retains legacy cap raise");
        assertEquals(1920,MediaQualityOptions.textureLimit(1920,854,false),"Manual lower preset does not lower separate cap");
    }
    @Test void currentHostAndLoadedConfigAreAllRequiredToEdit(){
        assertTrue(MediaQualityOptions.editable(true,true,true));
        assertFalse(MediaQualityOptions.editable(false,true,true));
        assertFalse(MediaQualityOptions.editable(true,false,true));
        assertFalse(MediaQualityOptions.editable(true,true,false));
    }
    @Test void sameSurfaceIdIsNotEnoughAfterReplacementOrContextChange(){
        UUID surface=UUID.randomUUID();Object level=new Object(),connection=new Object(),player=new Object(),menu=new Object(),parent=new Object(),wall=new Object();
        var origin=new MediaQualityOptions.Context(level,connection,player,menu,parent,wall,surface);
        assertTrue(origin.matches(new MediaQualityOptions.Context(level,connection,player,menu,parent,wall,surface)));
        assertFalse(origin.matches(new MediaQualityOptions.Context(level,connection,player,menu,parent,new Object(),surface)));
        assertFalse(origin.matches(new MediaQualityOptions.Context(level,new Object(),player,menu,parent,wall,surface)));
        assertFalse(origin.matches(new MediaQualityOptions.Context(level,connection,player,new Object(),parent,wall,surface)));
        assertFalse(origin.matches(new MediaQualityOptions.Context(level,connection,player,menu,new Object(),wall,surface)));
        assertFalse(origin.matches(new MediaQualityOptions.Context(level,connection,player,menu,parent,wall,UUID.randomUUID())));
    }
    @Test void qualityAndNetworkControlsRemainReachableWithoutOverlappingPreview(){
        for(int width:new int[]{240,280,300,320,360,480,960}){
            var row=MediaQualityOptions.Toolbar.fit(width,164);
            assertTrue(row.networkWidth()>0&&row.qualityWidth()>0);
            assertTrue(row.networkX()+row.networkWidth()<row.qualityX());
            assertTrue(row.qualityX()+row.qualityWidth()<=width-8);
            assertTrue(row.y()+20<row.videoTop());
            assertTrue(row.qualityWidth()>=60);
            if(width<296)assertEquals(56,row.y());
        }
        for(int[] size:new int[][]{{240,160},{280,180},{320,240},{690,400},{1920,1080}}){
            var l=MediaQualityOptions.Layout.fit(size[0],size[1]);
            assertTrue(l.x()>=0&&l.x()+l.content()<=l.width());
            assertTrue(l.width()*l.scale()<=size[0]+1&&l.height()*l.scale()<=size[1]+1);
            assertTrue(l.height()>=300&&l.height()-27>239+27);
        }
    }
}
