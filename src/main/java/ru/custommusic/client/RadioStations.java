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
    static URI uri(String server,String query,boolean russian) {
        String filter=query==null?"":query.trim();
        String parameter=filter.startsWith("#")?"tag":"name";
        if(filter.startsWith("#"))filter=filter.substring(1);
        return URI.create(server+"/json/stations/search?codec=MP3&hidebroken=true&limit=24&order=clickcount&reverse=true"
            +(russian?"&countrycode=RU":"")+"&"+parameter+"="+URLEncoder.encode(filter,StandardCharsets.UTF_8));
    }
    public static CompletableFuture<List<Station>> search(String query,boolean russian) {
        CompletableFuture<List<Station>> result=new CompletableFuture<>();
        Future<?> worker=IO.submit(()->{
            Exception last=null;
            for(String server:SERVERS) {
                if(result.isCancelled())return;
                try {
                    HttpResponse<InputStream> response=HTTP.send(HttpRequest.newBuilder(uri(server,query,russian)).timeout(Duration.ofSeconds(12)).header("User-Agent","CustomMusic/1.3.0 (Minecraft internet radio)").GET().build(),HttpResponse.BodyHandlers.ofInputStream());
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
            if(result.size()==24)break;
        }
        return List.copyOf(result);
    }
    private static String text(JsonObject o,String key) {JsonElement v=o.get(key);return v!=null&&v.isJsonPrimitive()?v.getAsString():"";}
    private static String limit(String value,int length){return value.substring(0,Math.min(length,value.length()));}
}
