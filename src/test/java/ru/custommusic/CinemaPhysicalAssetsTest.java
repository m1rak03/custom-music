package ru.custommusic;
import com.google.gson.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.io.InputStreamReader;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class CinemaPhysicalAssetsTest {
 private static JsonObject json(String path)throws Exception{
   try(var in=CinemaPhysicalAssetsTest.class.getResourceAsStream("/assets/custommusic/"+path+".json")){
     assertNotNull(in,path);return JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();
   }
 }
 @Test void all32ShutterAndSignalStatesHaveExactlyOneCorrectModel()throws Exception{
   var variants=json("blockstates/cinema_light").getAsJsonObject("variants");
   for(boolean closed:List.of(false,true))for(int power=0;power<=15;power++){
     Map<String,String> actual=Map.of("power",String.valueOf(power),"shutter_closed",String.valueOf(closed));
     var names=new ArrayList<String>();for(var entry:variants.entrySet()){
       boolean match=Arrays.stream(entry.getKey().split(",")).map(k->k.split("=")).allMatch(k->actual.get(k[0]).equals(k[1]));
       if(match)names.add(entry.getValue().getAsJsonObject().get("model").getAsString());}
     assertEquals(List.of("custommusic:block/cinema_light"+(closed?"_shutter":power==0?"_off":"")),names);
   }
   for(String n:List.of("cinema_light","cinema_light_off","cinema_light_shutter")){
     var els=json("models/block/"+n).getAsJsonArray("elements");boolean front=false,back=false;
     for(var el:els){var lo=el.getAsJsonObject().getAsJsonArray("from");var hi=el.getAsJsonObject().getAsJsonArray("to");
       double mx=(lo.get(0).getAsDouble()+hi.get(0).getAsDouble())/32.,my=(lo.get(1).getAsDouble()+hi.get(1).getAsDouble())/32.;
       front|=CinemaPhysicalGeometry.latch("NORTH",mx,my,lo.get(2).getAsDouble()/16);
       back|=CinemaPhysicalGeometry.latch("SOUTH",mx,my,hi.get(2).getAsDouble()/16);}
     assertTrue(front&&back,n+" handles sit on the interaction planes");
   }
 }
 @Test void everyMountHasOneCentralOpticalFaceAtThePositionUsedByInputAndOverlay()throws Exception{
   for(String mount:List.of("floor","wall","ceiling")){
     var model=json("models/block/cinema_projector_"+mount);
     assertEquals("custommusic:block/projector_lens",model.getAsJsonObject("textures").get("lens").getAsString());
     var optical=new ArrayList<JsonObject>();
     for(var element:model.getAsJsonArray("elements")){
       var el=element.getAsJsonObject();
       for(var face:el.getAsJsonObject("faces").entrySet()){
         if(!"#lens".equals(face.getValue().getAsJsonObject().get("texture").getAsString()))continue;
         assertEquals("north",face.getKey(),mount+" only the forward face may show optical glass");
         assertEquals("[0,0,16,16]",face.getValue().getAsJsonObject().getAsJsonArray("uv").toString());
         optical.add(el);
       }
     }
     assertEquals(1,optical.size(),mount+" exactly one objective");
     assertEquals("[5,5,1]",optical.getFirst().getAsJsonArray("from").toString());
     assertEquals("[11,11,3]",optical.getFirst().getAsJsonArray("to").toString());
     var faces=optical.getFirst().getAsJsonObject("faces");
     for(String side:List.of("east","west","south","up","down"))
       assertEquals("#bracket",faces.getAsJsonObject(side).get("texture").getAsString());
   }
   var variants=json("blockstates/cinema_projector").getAsJsonObject("variants");
   for(String mount:List.of("floor","wall","ceiling")){
     int yaw=0;
     for(String facing:List.of("north","east","south","west")){
       var variant=variants.getAsJsonObject("face="+mount+",facing="+facing);
       assertEquals("custommusic:block/cinema_projector_"+mount,variant.get("model").getAsString());
       assertEquals(yaw,variant.has("y")?variant.get("y").getAsInt():0);
       yaw+=90;
     }
   }
 }
}
