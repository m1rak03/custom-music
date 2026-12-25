package ru.custommusic;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import ru.custommusic.media.*;
import static org.junit.jupiter.api.Assertions.*;
class UnifiedMediaSearchTest{
 private final UUID me=UUID.randomUUID(),other=UUID.randomUUID(),hidden=UUID.randomUUID(),publicVideo=UUID.randomUUID(),ownAudio=UUID.randomUUID(),foreignAudio=UUID.randomUUID();
 private MediaCatalog.Entry video(UUID id,String name,boolean pub,Set<UUID> access){return new MediaCatalog.Entry(id,name,Path.of("synthetic-not-read"),pub,access,0);}
 private PublishedMediaStore.Item file(UUID id,UUID owner,String title){return new PublishedMediaStore.Item(id,owner,title,".mp3",3);}
 @Test void filtersPermissionsBeforeTotalAndNeverIncludesOthersPrivateAudioEvenForOperators(){
  var videos=List.of(video(hidden,"Alpha hidden",false,Set.of(other)),video(publicVideo,"Alpha movie",true,Set.of()));
  var sounds=List.of(file(ownAudio,me,"ALPHA tune"),file(foreignAudio,other,"ALPHA secret"));
  var query=new UnifiedMediaSearch.Query("alpha",null);
  var result=query.page(videos,sounds,me,false,0);
  assertEquals(2,result.total());assertEquals(Set.of(publicVideo,ownAudio),result.rows().stream().map(r->r.ref().id()).collect(java.util.stream.Collectors.toSet()));
  var audioOnly=new UnifiedMediaSearch.Query("alpha",null,UnifiedMediaSearch.Kind.AUDIO).page(videos,sounds,me,false,0);
  assertEquals(1,audioOnly.total());assertEquals(ownAudio,audioOnly.rows().getFirst().ref().id());
  var admin=query.page(videos,sounds,me,true,0);assertEquals(3,admin.total());assertTrue(admin.rows().stream().noneMatch(r->r.ref().id().equals(foreignAudio)));
  var guessed=new UnifiedMediaSearch.Query("",List.of(new UnifiedMediaSearch.Ref(hidden,UnifiedMediaSearch.Kind.VIDEO),new UnifiedMediaSearch.Ref(foreignAudio,UnifiedMediaSearch.Kind.AUDIO)));
  assertEquals(0,guessed.page(videos,sounds,me,false,0).total());
 }
 @Test void audioAndVideoWithSameUuidAreDistinctAndOwnVideoDeduplicates(){
  var n=UUID.randomUUID();var q=new UnifiedMediaSearch.Query("",null);
  var ownVideoFile=new PublishedMediaStore.Item(n,me,"my recorded clip",".webm",3);
  var rows=q.page(List.of(video(n,"other title",true,Set.of())),List.of(file(n,me,"my own tune"),ownVideoFile),me,false,0).rows();
  assertEquals(2,rows.size());assertEquals(2,rows.stream().map(UnifiedMediaSearch.Row::ref).distinct().count());
  assertTrue(rows.stream().allMatch(UnifiedMediaSearch.Row::ownPublication));
  assertTrue(rows.stream().noneMatch(r->r.title().equals("other title")));
 }
 @Test void boundedPagesAndExplicitEmptyFilterNeverBroaden(){
  var list=new ArrayList<MediaCatalog.Entry>();for(int i=0;i<22;i++)list.add(video(new UUID(2,i),"Media "+String.format("%02d",i),true,Set.of()));
  var q=new UnifiedMediaSearch.Query("media",null);
  assertEquals(UnifiedMediaSearch.PAGE_SIZE,q.page(list,List.of(),me,false,0).rows().size());
  assertEquals(22,q.page(list,List.of(),me,false,990).offset());assertEquals(0,q.page(list,List.of(),me,false,990).rows().size());
  assertEquals(0,new UnifiedMediaSearch.Query("",List.of()).page(list,List.of(),me,false,0).total());
  assertThrows(IllegalArgumentException.class,()->new UnifiedMediaSearch.Query("x".repeat(129),null));
 }
 @Test void permittedDurationComesOnlyFromCatalogueAndUnknownStaysUnknown(){
  var listed=new MediaCatalog.Entry(publicVideo,"Known",Path.of("not-opened"),true,Set.of(),123000);
  var unknown=video(hidden,"Unknown",true,Set.of());
  var r=UnifiedMediaSearch.visibleRows(List.of(listed,unknown),List.of(file(ownAudio,me,"Audio")),me,false);
  assertEquals(123000,r.get(new UnifiedMediaSearch.Ref(publicVideo,UnifiedMediaSearch.Kind.VIDEO)).durationMs());
  assertEquals(0,r.get(new UnifiedMediaSearch.Ref(hidden,UnifiedMediaSearch.Kind.VIDEO)).durationMs());
  assertEquals(0,r.get(new UnifiedMediaSearch.Ref(ownAudio,UnifiedMediaSearch.Kind.AUDIO)).durationMs());
 }
}
