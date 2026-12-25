package ru.custommusic;

import java.util.*;
import java.util.stream.Collectors;
import ru.custommusic.media.MediaCatalog;

/** Bounded metadata query carried in the existing control request's URL field. */
public record LibraryBrowseQuery(String search,List<UUID> ids) {
 public static final int MAX_SEARCH=128,MAX_IDS=32,PAGE_SIZE=8,MAX_TOTAL=2048; // 1024 administrator + 1024 published entries
 private static final String PREFIX="cmq1:";
 private static final int MAX_WIRE=PREFIX.length()+MAX_IDS*37+1+MAX_SEARCH;
 public LibraryBrowseQuery {
  if(search==null||search.length()>MAX_SEARCH)throw new IllegalArgumentException("Invalid catalog search");
  if(ids!=null){
   if(ids.size()>MAX_IDS||ids.stream().anyMatch(Objects::isNull))throw new IllegalArgumentException("Invalid catalog filter");
   ids=List.copyOf(ids);
  }
 }

 /** null ids means all authorized entries; an empty list means no entries. */
 public static String encode(String search,List<UUID> ids){
  var query=new LibraryBrowseQuery(search,ids);
  return PREFIX+(query.ids==null?"*":query.ids.stream().map(UUID::toString).collect(Collectors.joining(",")))+":"+query.search;
 }

 /** Legacy plain searches are literal, not oversized/wrong-version fallbacks to all. */
 public static LibraryBrowseQuery decode(String value){
  if(value==null||value.length()>MAX_WIRE)throw new IllegalArgumentException("Invalid catalog query");
  if(!value.startsWith(PREFIX))return new LibraryBrowseQuery(value,null);
  int separator=value.indexOf(':',PREFIX.length());
  if(separator<0)throw new IllegalArgumentException("Missing catalog filter separator");
  String filter=value.substring(PREFIX.length(),separator);
  List<UUID> ids=null;
  if(!filter.equals("*")){
   ids=new ArrayList<>();
   if(!filter.isEmpty()){
    String[] fields=filter.split(",",-1);
    if(fields.length>MAX_IDS)throw new IllegalArgumentException("Too many catalog IDs");
    for(String field:fields){
     if(field.length()!=36)throw new IllegalArgumentException("Invalid catalog UUID");
     UUID id=UUID.fromString(field);
     if(!field.equals(id.toString()))throw new IllegalArgumentException("Non-canonical catalog UUID");
     ids.add(id);
    }
   }
  }
  return new LibraryBrowseQuery(value.substring(separator+1),ids);
 }

 /** The page DTO contains only display titles and opaque UUIDs, never files or capabilities. */
 public record Item(UUID id,String title){}
 public record Page(int offset,int total,List<Item> entries){public Page{entries=List.copyOf(entries);}}

 /** Use a current immutable server catalogue snapshot; filter permissions before pagination. */
 public Page page(Collection<MediaCatalog.Entry> catalog,UUID viewer,boolean operator,long requestedOffset){
  if(catalog.size()>MAX_TOTAL)throw new IllegalArgumentException("Oversized server catalogue");
  Set<UUID> selected=ids==null?null:new HashSet<>(ids);
  String needle=search.toLowerCase(Locale.ROOT);
  var visible=catalog.stream()
   .filter(entry->entry.allowed(viewer,operator))
   .filter(entry->selected==null||selected.contains(entry.id()))
   .filter(entry->entry.title().toLowerCase(Locale.ROOT).contains(needle))
   .sorted(Comparator.comparing(MediaCatalog.Entry::title).thenComparing(MediaCatalog.Entry::id))
   .toList();
  int offset=(int)Math.clamp(requestedOffset,0,visible.size());
  var entries=visible.stream().skip(offset).limit(PAGE_SIZE).map(entry->new Item(entry.id(),entry.title())).toList();
  return new Page(offset,visible.size(),entries);
 }
}
