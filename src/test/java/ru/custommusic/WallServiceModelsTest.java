package ru.custommusic;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class WallServiceModelsTest {
 private static JsonObject read(String p)throws Exception{try(var in=WallServiceModelsTest.class.getResourceAsStream("/assets/custommusic/"+p+".json")){assertNotNull(in,p);return JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();}}
 @Test void visibleKeysMatchActionRegionsAndRemainOnHardware()throws Exception{
   for(String[] pair:new String[][]{{"projection_screen","registration_tab"},{"web_display_panel","information_key"},{"web_keyboard","pair_key"},{"web_keyboard","check_key"}}){
     var m=read("models/block/"+pair[0]);var part=java.util.stream.StreamSupport.stream(m.getAsJsonArray("elements").spliterator(),false).map(JsonElement::getAsJsonObject).filter(x->x.has("name")&&x.get("name").getAsString().equals(pair[1])).findFirst().orElseThrow();
     var a=part.getAsJsonArray("from");var b=part.getAsJsonArray("to");double x=(a.get(0).getAsDouble()+b.get(0).getAsDouble())/32;
     double y=(a.get(1).getAsDouble()+b.get(1).getAsDouble())/32,z=(a.get(2).getAsDouble()+b.get(2).getAsDouble())/32;
     var d=pair[0].equals("web_keyboard")?WallPanelGeometry.D.KEYBOARD:pair[0].equals("projection_screen")?WallPanelGeometry.D.SCREEN:WallPanelGeometry.D.WALL;
     var k=WallPanelGeometry.key(d,WallPanelGeometry.F.NORTH,d==WallPanelGeometry.D.KEYBOARD?"UP":"NORTH",x,d==WallPanelGeometry.D.KEYBOARD?b.get(1).getAsDouble()/16:y,d==WallPanelGeometry.D.KEYBOARD?z:d==WallPanelGeometry.D.SCREEN?7.5/16:7./16);
     assertNotNull(k, "Visible model surface must hit its physical control: "+pair[1]);
     assertEquals(switch(pair[1]){case "pair_key"->"LINK";case "check_key"->"CHECK";case "registration_tab"->"GRID";default->"INFO";},k.name());
   }}
 @Test void eachModelRotatesThroughAllFourRealFacings()throws Exception{for(String p:new String[]{"web_keyboard","web_display_panel","projection_screen"}){var v=read("blockstates/"+p).getAsJsonObject("variants");
   for(var f:WallPanelGeometry.F.values()){var j=v.getAsJsonObject("facing="+f.name().toLowerCase(java.util.Locale.ROOT));int degrees=j.has("y")?j.get("y").getAsInt():0;assertEquals(f.ordinal()*90,degrees);}
 }}
}
