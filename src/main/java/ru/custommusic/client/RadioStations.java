package ru.custommusic.client;

import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/** Radio Browser catalogue: real broadcasts; the tuning scale is deliberately virtual. */
public final class RadioStations {
    public record Station(String uuid, String name, String url, String homepage, String tags, String country) {}
    public static final int MIN_FREQUENCY = 875, MAX_FREQUENCY = 1080;
    private static final List<String> SERVERS = List.of("https://de1.api.radio-browser.info", "https://nl1.api.radio-browser.info", "https://at1.api.radio-browser.info");
    private static final ExecutorService IO = Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r,"CustomMusic stations");t.setDaemon(true);return t;});
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private RadioStations() {}
    public static int frequency(int index, int count) {
        return count <= 1 ? MIN_FREQUENCY : MIN_FREQUENCY + (int)Math.round((MAX_FREQUENCY-MIN_FREQUENCY) * index/(double)(count-1));
    }
    public static int index(int frequency, int count) {
        return count <= 1 ? 0 : Math.clamp((int)Math.round((frequency-MIN_FREQUENCY) * (count-1)/(double)(MAX_FREQUENCY-MIN_FREQUENCY)),0,count-1);
    }
    static URI uri(String server,String query,boolean russian) {return uri(server,query,russian?"RU":"");}
 static URI uri(String server,String query,String countryCode) {return uri(server,query,countryCode,0);}
 static URI uri(String server,String query,String countryCode,int page) {return uri(server,query,countryCode,"",page);}
 static URI uri(String server,String query,String countryCode,String genre,int page) {
        if(page<0||page>20)throw new IllegalArgumentException("Station page is out of range");
        String filter=query==null?"":query.trim();
        String parameter=filter.startsWith("#")?"tag":"name";
        if(filter.startsWith("#"))filter=filter.substring(1);
        // An explicit #tag supersedes the preset instead of sending conflicting tag keys.
        String tag=genre==null?"":genre.trim().toLowerCase(Locale.ROOT);
        if(parameter.equals("tag")){tag=filter.trim();filter="";}
        // Radio Browser tags may contain '&' (R&B / rock & roll), punctuation and
        // non-Latin letters. URLEncoder safely escapes these for the query string.
        if(!tag.isEmpty()&&!tag.matches("[\\p{L}\\p{N} &+_'-]{1,32}"))throw new IllegalArgumentException("Invalid genre");
        return URI.create(server+"/json/stations/search?codec=MP3&hidebroken=true&limit=96&offset="+(96*page)+"&order=clickcount&reverse=true"
            +(countryCode!=null&&countryCode.matches("[A-Z]{2}")?"&countrycode="+countryCode:"")
            +(tag.isEmpty()?"":"&tag="+URLEncoder.encode(tag,StandardCharsets.UTF_8))
            +(filter.isEmpty()?"":("&"+parameter+"="+URLEncoder.encode(filter,StandardCharsets.UTF_8))));
    }
    public static CompletableFuture<List<Station>> search(String query,boolean russian) {return search(query,russian?"RU":"");}
 public static CompletableFuture<List<Station>> search(String query,String countryCode) {return search(query,countryCode,0);}
 public static CompletableFuture<List<Station>> search(String query,String countryCode,int page) {return search(query,countryCode,"",page);}
 public static CompletableFuture<List<Station>> search(String query,String countryCode,String genre,int page) {
        if(page<0||page>20)throw new IllegalArgumentException("Station page is out of range");
        CompletableFuture<List<Station>> result=new CompletableFuture<>();
        Future<?> worker=IO.submit(()->{
            Exception last=null;
            for(String server:SERVERS) {
                if(result.isCancelled())return;
                try {
                    HttpResponse<InputStream> response=HTTP.send(HttpRequest.newBuilder(uri(server,query,countryCode,genre,page)).timeout(Duration.ofSeconds(12)).header("User-Agent","CustomMusic/1.3.0 (Minecraft internet radio)").GET().build(),HttpResponse.BodyHandlers.ofInputStream());
                    try(InputStream input=response.body()) {
                        if(response.statusCode()!=200)throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m174")+response.statusCode());
                        byte[] bytes=input.readNBytes(2*1024*1024+1);
                        if(bytes.length>2*1024*1024)throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m084"));
                        List<Station> stations=parse(JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)));
                        result.complete(stations);return;
                    }
                }catch(InterruptedException ex){Thread.currentThread().interrupt();result.cancel(false);return;}
                catch(Exception ex){last=ex;}
            }
            result.completeExceptionally(last==null?new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m175")):last);
        });
        result.whenComplete((v,error)->{if(result.isCancelled())worker.cancel(true);});
        return result;
    }
    static List<Station> parse(JsonElement data) {
        if(!data.isJsonArray())throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m176"));
        List<Station> result=new ArrayList<>();Set<String> urls=new HashSet<>();
        for(JsonElement element:data.getAsJsonArray()) {
            if(!element.isJsonObject())continue;JsonObject station=element.getAsJsonObject();
            String url=text(station,"url_resolved");if(url.isBlank())url=text(station,"url");
            String codec=text(station,"codec");
            if(!codec.equalsIgnoreCase("MP3") || text(station,"hls").equals("1") || text(station,"lastcheckok").equals("0") || url.length()>256)continue;
            try {if(!LiveRadioStream.basicUrl(url))continue;}catch(Exception ex){continue;}
            if(!urls.add(url))continue;
            String name=text(station,"name").trim();if(name.isEmpty())continue;
            result.add(new Station(text(station,"stationuuid"),limit(name,64),url,text(station,"homepage"),limit(text(station,"tags"),120),text(station,"country")));
            if(result.size()==96)break;
        }
        return List.copyOf(result);
    }
    private static String text(JsonObject o,String key) {JsonElement v=o.get(key);return v!=null&&v.isJsonPrimitive()?v.getAsString():"";}
    private static String limit(String value,int length){return value.substring(0,Math.min(length,value.length()));}
}
