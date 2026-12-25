package ru.custommusic;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class SpeakerFaceAssetsTest {
 private static JsonObject json(String path)throws Exception{
   try(var in=SpeakerFaceAssetsTest.class.getResourceAsStream("/assets/custommusic/"+path+".json")){
     assertNotNull(in,path);return JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();
   }
 }
 @Test void allThreeControlsReallySitOnOriginalFrontGeometryNotInAir()throws Exception{
   var names=List.of("small_speaker","home_speaker","wall_speaker","outdoor_speaker","concert_speaker","line_array_speaker","subwoofer","audio_amplifier","audio_controller","dj_controller");
   for(var c:SpeakerFaceGeometry.Cabinet.values()){
     var id=names.get(c.ordinal());var elements=json("models/block/"+id).getAsJsonArray("elements");
     for(var key:SpeakerFaceGeometry.Control.values()){
       var point=SpeakerFaceGeometry.center(c,SpeakerFaceGeometry.Facing.NORTH,key);
       // Cover the full visible control footprint, not just its center.
       for(double dx:new double[]{-.96,.96})for(double dy:new double[]{-.96,.96}){
         double x=point.x()*16+dx,y=point.y()*16+dy,front=Double.POSITIVE_INFINITY;
         for(var el:elements){var obj=el.getAsJsonObject();var lo=obj.getAsJsonArray("from");var hi=obj.getAsJsonArray("to");
           if(x>=lo.get(0).getAsDouble()&&x<=hi.get(0).getAsDouble()&&y>=lo.get(1).getAsDouble()&&y<=hi.get(1).getAsDouble())
             front=Math.min(front,lo.get(2).getAsDouble());}
         assertEquals(c.plane(),front,.00001,id+" "+key);
       }
     }
     var states=json("blockstates/"+id).getAsJsonObject("variants");int angle=0;
     for(var f:SpeakerFaceGeometry.Facing.values()){var v=states.getAsJsonObject("facing="+f.name().toLowerCase(Locale.ROOT));
       assertEquals(angle,v.has("y")?v.get("y").getAsInt():0);angle+=90;}
   }
 }
}
