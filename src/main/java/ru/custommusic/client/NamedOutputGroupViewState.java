package ru.custommusic.client;

import java.util.*;

/** Local editor only. No draft or selected handle is portable to another server snapshot. */
final class NamedOutputGroupViewState {
    static final int MAX_NAME=32,MAX_MEMBERS=16;
    enum Edit { NONE,CREATE,RENAME,ADD,REMOVE,DELETE,ENABLE,DISABLE }
    private Object source;
    private boolean contextLost;
    private Set<UUID> groups=Set.of();
    private UUID selected;
    private Edit edit=Edit.NONE;
    private Set<Integer> candidates=Set.of();
    private final SortedSet<Integer> chosen=new TreeSet<>();
    private int limit;
    private String name="";
    void clear(){
        source=null;groups=Set.of();selected=null;cancel();
    }
    void bind(Object source,List<UUID> groups){
        if(contextLost)throw new IllegalStateException("Editor context ended");
        clear();this.source=Objects.requireNonNull(source);this.groups=Set.copyOf(groups);
    }
    boolean contextCurrent(boolean powered){return powered&&!contextLost;}
    boolean contextLost(){return contextLost;}
    void loseContext(){contextLost=true;clear();}
    private boolean valid(Object candidate){return !contextLost&&source!=null&&source==candidate;}
    UUID selected(){return selected;}
    Edit edit(){return edit;}
    boolean pick(Object snapshot,UUID group){
        if(!valid(snapshot)||edit!=Edit.NONE||!groups.contains(group))return false;
        selected=group;return true;
    }
    boolean start(Object snapshot,Edit next,List<Integer> eligible,int max,String initial){
        if(!valid(snapshot)||edit!=Edit.NONE||next==Edit.NONE||next!=Edit.CREATE&&selected==null
                ||max<0||max>MAX_MEMBERS||eligible.stream().anyMatch(h->h==null||h<=0)||!safeName(initial))return false;
        edit=next;candidates=Set.copyOf(eligible);limit=max;name=initial;return true;
    }
    void cancel(){edit=Edit.NONE;candidates=Set.of();chosen.clear();limit=0;name="";}
    boolean toggle(Object snapshot,int handle){
        if(!valid(snapshot)||!candidates.contains(handle))return false;
        if(chosen.remove(handle))return true;
        if(chosen.size()>=limit)return false;
        chosen.add(handle);return true;
    }
    boolean selectAll(Object snapshot,List<Integer> handles){
        if(!valid(snapshot)||!candidates.containsAll(handles))return false;
        var next=new TreeSet<>(chosen);next.addAll(handles);
        if(next.size()>limit)return false;
        chosen.addAll(next);return true;
    }
    List<Integer> handles(Object snapshot){return valid(snapshot)?List.copyOf(chosen):List.of();}
    boolean name(Object snapshot,String next){
        if(!valid(snapshot)||(edit!=Edit.CREATE&&edit!=Edit.RENAME)||!safeName(next))return false;
        name=next;return true;
    }
    String name(Object snapshot){return valid(snapshot)?name.strip():"";}
    String rawName(Object snapshot){return valid(snapshot)?name:"";}
    static boolean safeName(String text){
        return text!=null&&text.length()<=MAX_NAME&&text.codePoints().noneMatch(c->Character.isISOControl(c)
                ||Character.getType(c)==Character.FORMAT||Character.getType(c)==Character.SURROGATE
                ||Character.getType(c)==Character.LINE_SEPARATOR||Character.getType(c)==Character.PARAGRAPH_SEPARATOR||c==0x00a7);
    }
    static boolean nonblank(String text){return !text.codePoints().allMatch(c->Character.isWhitespace(c)||Character.isSpaceChar(c));}
    boolean ready(Object snapshot){
        if(!valid(snapshot))return false;
        return switch(edit){
            case NONE -> false;
            case CREATE,RENAME -> nonblank(name);
            case ADD,REMOVE -> !chosen.isEmpty();
            case DELETE,ENABLE,DISABLE -> true;
        };
    }
    record Layout(float scale,int width,int height,int x,int content,int leftWidth,int rightX,int rightWidth){
        static Layout fit(int width,int height){return fit(width,height,100);}
        static Layout fit(int width,int height,int percent){
            // Same logical minimum/content width as the topology map, without scaling the map itself.
            var viewport=UiViewport.fit(width,height,600,395,percent);
            int content=Math.min(860,viewport.width()-24),x=(viewport.width()-content)/2;
            int left=(content-8)*35/100;
            return new Layout(viewport.scale(),viewport.width(),viewport.height(),x,content,left,x+left+8,content-left-8);
        }
        int panelTop(){return 54;}
        int pagesY(){return height-150;}
        int rows(){return Math.max(1,(pagesY()-rowY(0)-4)/20);}
        int rowY(int i){return panelTop()+22+20*i;}
        int editorY(){return height-126;}
        int actionsY(){return height-102;}
        int statusY(){return height-76;}
        int footerY(){return height-27;}
    }
}
