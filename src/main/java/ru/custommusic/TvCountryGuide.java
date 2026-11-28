package ru.custommusic;
import java.util.*;
/** A directory of official broadcaster websites; entries are pages, NOT video URLs. */
public final class TvCountryGuide {
 private TvCountryGuide(){}
 public record Channel(String name,String officialPage,String directStream){
  public Channel(String name,String officialPage){this(name,officialPage,"");}
  public boolean playable(){return !directStream.isBlank();}
 }
 /** Published open HLS endpoints. Availability and territorial rights can change. */
 private static final Map<String,String> OPEN_STREAMS=Map.of(
  "FR/France 24", "https://live.france24.com/hls/live/2037179-b/F24_FR_HI_HLS/master_2300.m3u8",
  "FR/ARTE", "https://artesimulcast.akamaized.net/hls/live/2031003/artelive_fr/index.m3u8",
  "DE/DW", "https://dwamdstream102.akamaized.net/hls/live/2015525/dwstream102/index.m3u8",
  "DE/ARTE", "https://artesimulcast.akamaized.net/hls/live/2030993/artelive_de/index.m3u8",
  "ES/France 24 Español", "https://live.france24.com/hls/live/2037220-b/F24_ES_HI_HLS/master_2300.m3u8",
  "JP/NHK WORLD-JAPAN", "https://master.nhkworld.jp/nhkworld-tv/playlist/live.m3u8"
 );
 /** Optional fallbacks must be from the same broadcaster, never supplied by the client. */
 private static final Map<String,List<String>> FALLBACK_STREAMS=Map.of(
  "https://master.nhkworld.jp/nhkworld-tv/playlist/live.m3u8",
  List.of("https://media-tyo.hls.nhkworld.jp/hls/w/live/master.m3u8",
          "https://media-osa.hls.nhkworld.jp/hls/w/live/master.m3u8")
 );
 /** Fallbacks are client-side only: a fallback never changes server permissions or the saved channel. */
 public static List<String> fallbackStreams(String primary){return FALLBACK_STREAMS.getOrDefault(primary,List.of());}
 public record Match(String country,int index,Channel channel){}
 /** Accent-insensitive directory search: channel, country name, or ISO country code. */
 public static List<Match> search(String query){
  String needle=normalize(query);var found=new ArrayList<Match>();
  for(var country:COUNTRIES)for(int i=0;i<country.channels().size();i++){
   var channel=country.channels().get(i);
   if(needle.isEmpty()||normalize(country.name()).contains(needle)||normalize(country.code()).contains(needle)||normalize(channel.name()).contains(needle))
    found.add(new Match(country.code(),i,channel));
  }
  return List.copyOf(found);
 }
 private static String normalize(String value){
  if(value==null)return "";
  return java.text.Normalizer.normalize(value.strip().toLowerCase(Locale.ROOT),java.text.Normalizer.Form.NFD)
   .replaceAll("\\p{M}+","");
 }
 public static Channel find(String code,int index){
  if(code==null)return null;
  for(Country c:COUNTRIES)if(c.code().equalsIgnoreCase(code))return index>=0&&index<c.channels().size()?c.channels().get(index):null;
  return null;
 }
 /** Accept only the exact currently selected, built-in stream as a standalone TV signal. */
 public static boolean isKnownStream(String url){return url!=null&&!url.isBlank()&&OPEN_STREAMS.containsValue(url);}
 public static boolean matchesStream(String code,int index,String url){
  Channel c=find(code,index);return c!=null&&c.playable()&&c.directStream().equals(url);
 }

 public record Country(String code,String name,List<Channel> channels){}
 private static Country country(String code,String name,String... namesAndUrls){var channels=new ArrayList<Channel>();for(int i=0;i+1<namesAndUrls.length;i+=2)channels.add(new Channel(namesAndUrls[i],namesAndUrls[i+1],OPEN_STREAMS.getOrDefault(code+"/"+namesAndUrls[i],"")));return new Country(code,name,List.copyOf(channels));}
 public static final List<Country> COUNTRIES=List.of(
  country("RU","Russia","Channel One","https://www.1tv.ru/live","Russia 24","https://smotrim.ru/live/21"),
  country("ES","España","La 1","https://www.rtve.es/play/directo/la1/","La 2","https://www.rtve.es/play/directo/la2/","France 24 Español","https://www.france24.com/es/en-vivo","24 Horas","https://www.rtve.es/play/directo/24h/"),
  country("PT","Portugal","RTP1","https://www.rtp.pt/play/direto/rtp1","RTP2","https://www.rtp.pt/play/direto/rtp2"),
  country("FR","France","France 24","https://www.france24.com/fr/direct","ARTE","https://www.arte.tv/fr/direct/","Franceinfo","https://www.franceinfo.fr/en-direct/tv.html"),
  country("DE","Deutschland","DW","https://www.dw.com/en/live-tv/s-100825","ARTE","https://www.arte.tv/de/live/","Tagesschau24","https://www.ardmediathek.de/live"),
  country("GB","United Kingdom","BBC iPlayer","https://www.bbc.co.uk/iplayer/live","Sky News","https://news.sky.com/watch-live"),
  country("US","United States","PBS","https://www.pbs.org/livestream/","ABC News","https://abcnews.go.com/Live"),
  country("BR","Brasil","TV Brasil","https://tvbrasil.ebc.com.br/webtv","Globo","https://globoplay.globo.com/agora-na-tv/"),
  country("IT","Italia","Rai 1","https://www.raiplay.it/dirette/rai1","Rai News 24","https://www.rainews.it/notiziari/rainews24"),
  country("JP","日本","NHK WORLD-JAPAN","https://www3.nhk.or.jp/nhkworld/en/live/"),
  country("KR","대한민국","KBS WORLD","https://world.kbs.co.kr/service/index.htm?lang=e"),
  country("CN","中国","CGTN","https://www.cgtn.com/tv"),
  country("IN","भारत","DD News","https://ddnews.gov.in/"),
  country("TR","Türkiye","TRT 1","https://www.trt1.com.tr/canli-izle"),
  country("PL","Polska","TVP Info","https://www.tvp.info/"),
  country("UA","Ukraine","Suspilne","https://suspilne.media/"),
  country("ID","Indonesia","TVRI","https://tvri.go.id/"),
  country("VN","Việt Nam","VTV","https://vtvgo.vn/"),
  country("TH","ประเทศไทย","Thai PBS","https://www.thaipbs.or.th/live"),
  country("NL","Nederland","NPO 1","https://npo.nl/start/live"),
  country("SE","Sverige","SVT","https://www.svtplay.se/kanaler")
 );
}
