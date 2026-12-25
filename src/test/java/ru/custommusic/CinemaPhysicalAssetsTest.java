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
 @Test void everyMountHasTheLensAtThePositionUsedByInputAndOverlay()throws Exception{
   for(String mount:List.of("floor","wall","ceiling")){
     var els=json("models/block/cinema_projector_"+mount).getAsJsonArray("elements");
     assertTrue(els.asList().stream().map(JsonElement::getAsJsonObject).anyMatch(el->{
       var a=el.getAsJsonArray("from");var b=el.getAsJsonArray("to");return a.get(0).getAsInt()==9&&a.get(1).getAsInt()==6&&a.get(2).getAsInt()==1
         &&b.get(0).getAsInt()==13&&b.get(1).getAsInt()==10&&b.get(2).getAsInt()==3;
     }));
   }
 }
}
