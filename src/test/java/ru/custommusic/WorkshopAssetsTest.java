package ru.custommusic;
import com.google.gson.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.io.InputStreamReader;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class WorkshopAssetsTest {
 private static JsonObject json(String path)throws Exception{
   try(var in=WorkshopAssetsTest.class.getResourceAsStream("/assets/custommusic/"+path+".json")){
     assertNotNull(in,path);return JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();
   }
 }
 @Test void visibleNotebookAndClaspMatchTableHotspotsAndPreserveCabinet(){
   assertDoesNotThrow(()->{
     var parts=json("blockstates/engineering_table").getAsJsonArray("multipart");
     assertEquals(3,parts.size());assertEquals("custommusic:block/engineering_table",parts.get(0).getAsJsonObject().getAsJsonObject("apply").get("model").getAsString());
     for(boolean open:List.of(false,true)){
       var part=parts.get(open?2:1).getAsJsonObject();
       assertEquals(Boolean.toString(open),part.getAsJsonObject("when").get("notebook_open").getAsString());
       var els=json("models/block/workshop_notebook_"+(open?"open":"closed")).getAsJsonArray("elements");boolean cover=false,pages=false;
       for(var x:els){var lo=x.getAsJsonObject().getAsJsonArray("from");var hi=x.getAsJsonObject().getAsJsonArray("to");double mx=(lo.get(0).getAsDouble()+hi.get(0).getAsDouble())/32.;
         double mz=(lo.get(2).getAsDouble()+hi.get(2).getAsDouble())/32.;
         assertTrue(lo.get(1).getAsDouble()>=16&&hi.get(1).getAsDouble()<=16.5);
         var hit=WorkshopGeometry.table(open,"UP",mx,1,mz);cover|=hit==WorkshopGeometry.Table.COVER;pages|=hit==WorkshopGeometry.Table.NOTEBOOK;}
       assertTrue(cover);assertEquals(open,pages);
     }
   });
 }
 @Test void bothExistingBoxesReallyRotateAsTheirControlGeometryAssumes()throws Exception{
   for(String id:List.of("writer","player")){
     var variants=json("blockstates/"+id).getAsJsonObject("variants");int angle=0;
     for(var f:WorkshopGeometry.Facing.values()){var v=variants.getAsJsonObject("facing="+f.name().toLowerCase(Locale.ROOT));
       assertEquals("custommusic:block/"+id,v.get("model").getAsString());assertEquals(angle,v.has("y")?v.get("y").getAsInt():0);angle+=90;}
     assertEquals("minecraft:block/orientable",json("models/block/"+id).get("parent").getAsString());
   }
 }
}
