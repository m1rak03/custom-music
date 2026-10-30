package ru.custommusic;
import net.minecraft.locale.Language;
import java.util.regex.*;
/** Common-side translation lookup; marked server status strings are resolved by the receiving client. */
public final class Texts {
 private static final java.util.Map<String,String> FALLBACK=new java.util.HashMap<>();
 static{try(var in=Texts.class.getResourceAsStream("/assets/custommusic/lang/en_us.json")){if(in!=null)for(var e:com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().entrySet())FALLBACK.put(e.getKey(),e.getValue().getAsString());}catch(Exception ignored){}}
 public static String tr(String key){return Language.getInstance().getOrDefault(key,FALLBACK.getOrDefault(key,key));}
 public static String mark(String key){return "${"+key+"}";}
 public static String resolve(String value){Matcher m=Pattern.compile("\\$\\{(legacy\\.custommusic\\.m[0-9]{3})}").matcher(value);StringBuffer b=new StringBuffer();while(m.find())m.appendReplacement(b,Matcher.quoteReplacement(tr(m.group(1))));m.appendTail(b);return b.toString();}
}
