package ru.custommusic;

import java.util.*;
import ru.custommusic.media.MediaCatalog;
import ru.custommusic.media.PublishedMediaStore;

/** Metadata-only union of the viewer's permitted video catalogue and their own audio/video publications. */
public final class UnifiedMediaSearch {
    public static final int PAGE_SIZE=8,MAX_SEARCH=128,MAX_FILTER=64,MAX_TOTAL=LibraryBrowseQuery.MAX_TOTAL+PublishedMediaStore.MAX_OWNER_FILES;
    public enum Kind{VIDEO,AUDIO}
    public record Ref(UUID id,Kind kind){
        public Ref{if(id==null||id.equals(new UUID(0,0))||kind==null)throw new IllegalArgumentException("Invalid media reference");}
    }
    public record Row(Ref ref,String title,boolean ownPublication,long durationMs){
        public Row(Ref ref,String title,boolean ownPublication){this(ref,title,ownPublication,0);}
        public Row{Objects.requireNonNull(ref);if(title==null||title.isBlank()||title.length()>128||durationMs<0||durationMs>SharedPlayback.MAX_POSITION||ref.kind()==Kind.AUDIO&&durationMs!=0)throw new IllegalArgumentException("Invalid title/duration");}
    }
    public record Page(int offset,int total,List<Row> rows){
        public Page{rows=List.copyOf(rows);if(offset<0||total<offset||total>MAX_TOTAL||rows.size()>PAGE_SIZE||rows.size()>total-offset)throw new IllegalArgumentException("Invalid media page");}
    }
    public record Query(String search,List<Ref> refs,Kind kind){
        public Query(String search,List<Ref> refs){this(search,refs,null);}
        public Query{
            if(search==null||search.length()>MAX_SEARCH||search.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Invalid search");
            if(refs!=null){if(refs.size()>MAX_FILTER||refs.stream().anyMatch(Objects::isNull))throw new IllegalArgumentException("Invalid filter");refs=List.copyOf(refs);}
        }
        public Page page(Collection<MediaCatalog.Entry> videos,Collection<PublishedMediaStore.Item> owned,UUID viewer,boolean operator,int requestedOffset){
            var visible=visibleRows(videos,owned,viewer,operator);
            Set<Ref> filter=refs==null?null:new HashSet<>(refs);String needle=search.toLowerCase(Locale.ROOT);
            var result=visible.values().stream().filter(r->kind==null||r.ref.kind==kind)
                .filter(r->filter==null||filter.contains(r.ref)).filter(r->r.title.toLowerCase(Locale.ROOT).contains(needle))
                .sorted(Comparator.comparing(Row::title,String.CASE_INSENSITIVE_ORDER).thenComparing(r->r.ref.kind).thenComparing(r->r.ref.id)).toList();
            if(result.size()>MAX_TOTAL)throw new IllegalArgumentException("Catalogue cap");
            int offset=Math.clamp(requestedOffset,0,result.size());
            return new Page(offset,result.size(),result.stream().skip(offset).limit(PAGE_SIZE).toList());
        }
    }
    /** Current permitted read-only metadata projection, also used for shared group authorization. */
    public static Map<Ref,Row> visibleRows(Collection<MediaCatalog.Entry> videos,Collection<PublishedMediaStore.Item> owned,UUID viewer,boolean operator){
        if(viewer==null||videos.size()>LibraryBrowseQuery.MAX_TOTAL||owned.size()>PublishedMediaStore.MAX_FILES)throw new IllegalArgumentException("Invalid catalogue");
        var visible=new HashMap<Ref,Row>();
        for(var item:videos){
            if(!item.allowed(viewer,operator))continue;
            add(visible,item.id(),Kind.VIDEO,item.title(),false,item.durationMs());
        }
        // Even an accidentally too-broad owned() input cannot leak another publisher's audio or label it as owned.
        for(var item:owned){
            if(!viewer.equals(item.owner()))continue;
            add(visible,item.id(),item.extension().equals(".mp3")?Kind.AUDIO:Kind.VIDEO,item.title(),true,item.durationMs());
        }
        if(visible.size()>MAX_TOTAL)throw new IllegalArgumentException("Catalogue cap");
        return Map.copyOf(visible);
    }
    private static void add(Map<Ref,Row> visible,UUID id,Kind kind,String title,boolean owned,long duration){
        // Catalog display titles only. Never project file paths, lease URL, owner ID or ACL members.
        if(id==null||id.equals(new UUID(0,0))||title==null||title.isBlank()||title.length()>128)return;
        String clean=title.codePoints().collect(StringBuilder::new,(b,c)->{if(!Character.isISOControl(c)&&Character.getType(c)!=Character.FORMAT)b.appendCodePoint(c);},StringBuilder::append).toString().strip();
        if(clean.isBlank())return;
        Ref ref=new Ref(id,kind);visible.put(ref,new Row(ref,clean,owned,kind==Kind.VIDEO&&duration>0&&duration<=SharedPlayback.MAX_POSITION?duration:0));
    }
    private UnifiedMediaSearch(){}
}
