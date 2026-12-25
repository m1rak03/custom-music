package ru.custommusic;

import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import ru.custommusic.media.MediaCatalog;
import static org.junit.jupiter.api.Assertions.*;

class LibraryBrowseQueryTest {
 private static final UUID VIEWER=new UUID(1,0),OTHER=new UUID(2,0);
 private static UUID id(int n){return new UUID(0,n);}
 private static MediaCatalog.Entry entry(int n,String title,boolean publicAccess,Set<UUID> viewers){
  return new MediaCatalog.Entry(id(n),title,Path.of("synthetic-private-path-not-read.mp4"),publicAccess,viewers,30_000);
 }
 @Test void legacyAndEncodedSearchRoundTripWithoutChangingSelection(){
  assertEquals(new LibraryBrowseQuery("plain: поИск",null),LibraryBrowseQuery.decode("plain: поИск"));
  for(String search:List.of("","Урок: выбор, *", "cmq1:*,","Ж".repeat(128))){
   for(List<UUID> ids:Arrays.asList(null,List.<UUID>of(),List.of(id(1),id(2)))){
    var q=LibraryBrowseQuery.decode(LibraryBrowseQuery.encode(search,ids));
    assertEquals(search,q.search());assertEquals(ids,q.ids());
   }
  }
  var maxIds=new ArrayList<UUID>();for(int i=0;i<32;i++)maxIds.add(id(i));
  String maxQuery=LibraryBrowseQuery.encode("Ж".repeat(128),maxIds);
  assertTrue(maxQuery.length()<2048);assertEquals(maxIds,LibraryBrowseQuery.decode(maxQuery).ids());
  var mutable=new ArrayList<>(maxIds);var immutable=new LibraryBrowseQuery("",mutable);mutable.clear();assertEquals(32,immutable.ids().size());
 }
 @Test void malformedOrOversizedQueriesNeverBecomeAnUnfilteredSearch(){
  String canonical=id(1).toString();
  var overIds=new ArrayList<UUID>();for(int i=0;i<33;i++)overIds.add(id(i));
  for(String bad:List.of("cmq1:", "cmq1:*", "cmq1:garbage:", "cmq1:"+canonical+",:", "cmq1:*,"+canonical+":", "cmq1:1-1-1-1-1:", "cmq1:"+String.join(",",Collections.nCopies(33,canonical))+":", "cmq1:*:"+"x".repeat(129), "x".repeat(129), "x".repeat(2049))){
   assertThrows(IllegalArgumentException.class,()->LibraryBrowseQuery.decode(bad),bad);
  }
  assertThrows(IllegalArgumentException.class,()->LibraryBrowseQuery.encode("",overIds));
  assertThrows(IllegalArgumentException.class,()->LibraryBrowseQuery.encode("x".repeat(129),null));
  assertThrows(IllegalArgumentException.class,()->LibraryBrowseQuery.encode("",Arrays.asList(id(1),null)));
 }
 @Test void aclAndSearchAreAppliedBeforeIdFilterAndPage(){
  var catalog=List.of(entry(1,"Movie A",true,Set.of()),entry(2,"Movie B",false,Set.of(VIEWER)),entry(3,"Movie C",false,Set.of(OTHER)),entry(4,"Other",true,Set.of()));
  var query=LibraryBrowseQuery.decode(LibraryBrowseQuery.encode("mOvIE",List.of(id(1),id(2),id(3),id(4),id(99),id(1))));
  var page=query.page(catalog,VIEWER,false,0);
  assertEquals(2,page.total());assertEquals(List.of(id(1),id(2)),page.entries().stream().map(LibraryBrowseQuery.Item::id).toList());
  assertEquals(3,query.page(catalog,VIEWER,true,0).total());
  assertEquals(0,LibraryBrowseQuery.decode(LibraryBrowseQuery.encode("",List.of())).page(catalog,VIEWER,false,0).total());
  assertEquals(0,LibraryBrowseQuery.decode(LibraryBrowseQuery.encode("",List.of(id(3),id(99)))).page(catalog,VIEWER,false,0).total());
  assertEquals(3,LibraryBrowseQuery.decode("").page(catalog,VIEWER,false,0).total());
  assertFalse(page.toString().contains("synthetic-private-path"));
 }
 @Test void paginationUsesStableTitleThenUuidOrderAndClampsOffset(){
  var catalog=new ArrayList<MediaCatalog.Entry>();for(int i=15;i>=1;i--)catalog.add(entry(i,"Same title",true,Set.of()));
  var query=LibraryBrowseQuery.decode("");
  var first=query.page(catalog,VIEWER,false,Long.MIN_VALUE);var second=query.page(catalog,VIEWER,false,8);
  assertEquals(0,first.offset());assertEquals(15,first.total());assertEquals(8,first.entries().size());
  assertEquals(8,second.offset());assertEquals(7,second.entries().size());
  var ids=new ArrayList<UUID>();first.entries().forEach(x->ids.add(x.id()));second.entries().forEach(x->ids.add(x.id()));
  assertEquals(java.util.stream.IntStream.rangeClosed(1,15).mapToObj(LibraryBrowseQueryTest::id).toList(),ids);
  Collections.shuffle(catalog,new Random(17));assertEquals(first,query.page(catalog,VIEWER,false,0));
  var past=query.page(catalog,VIEWER,false,Long.MAX_VALUE);assertEquals(15,past.offset());assertTrue(past.entries().isEmpty());
 }
 @Test void entireCombinedAdminAndPublishedBoundIsVisibleWithoutLeakingPrivateEntries(){
  var catalog=new ArrayList<MediaCatalog.Entry>();for(int i=1;i<=2048;i++)catalog.add(entry(i,"Synthetic",i!=2047,Set.of(OTHER)));
  var query=LibraryBrowseQuery.decode("");
  var ownerPage=query.page(catalog,OTHER,false,2040);
  assertEquals(2048,ownerPage.total());assertEquals(8,ownerPage.entries().size());assertEquals(id(2048),ownerPage.entries().getLast().id());
  var viewerPage=query.page(catalog,VIEWER,false,2040);
  assertEquals(2047,viewerPage.total());assertEquals(7,viewerPage.entries().size());assertFalse(viewerPage.entries().stream().anyMatch(x->x.id().equals(id(2047))));
  catalog.add(entry(2049,"Too many",true,Set.of()));
  assertThrows(IllegalArgumentException.class,()->query.page(catalog,VIEWER,false,0));
 }
}
