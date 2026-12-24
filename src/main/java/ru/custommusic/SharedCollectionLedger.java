package ru.custommusic;
import java.util.*;
import ru.custommusic.UnifiedMediaSearch.*;

/** World-local group roles, separate from every user's private profile and media source ACL. */
public final class SharedCollectionLedger {
    public static final int MAX_GROUPS=128,MAX_OWN=12,MAX_VISIBLE=32,MAX_MEMBERS=32,MAX_GRANTS=8,MAX_NAME=40;
    public enum Role{OWNER,EDITOR,VIEWER}
    public record Grant(UUID player,String name,Role role){
        public Grant{if(!valid(player)||name==null||!name.matches("[A-Za-z0-9_]{1,16}")||role==null||role==Role.OWNER)throw new IllegalArgumentException("Invalid grant");}
    }
    public record Group(UUID id,UUID owner,String name,long revision,List<Ref> refs,List<Grant> grants){
        public Group{
            if(!valid(id)||!valid(owner)||revision<1||!validName(name))throw new IllegalArgumentException("Invalid group");
            refs=List.copyOf(refs);grants=List.copyOf(grants);
            if(refs.size()>MAX_MEMBERS||grants.size()>MAX_GRANTS||new HashSet<>(refs).size()!=refs.size()||grants.stream().anyMatch(g->g.player().equals(owner))||grants.stream().map(Grant::player).distinct().count()!=grants.size())throw new IllegalArgumentException("Invalid group members");
        }
        Role role(UUID actor){
            if(owner.equals(actor))return Role.OWNER;
            return grants.stream().filter(g->g.player().equals(actor)).map(Grant::role).findFirst().orElse(null);
        }
    }
    public record Summary(UUID id,String name,Role role){
        public Summary{if(!valid(id)||!validName(name)||role==null)throw new IllegalArgumentException("Invalid visible group");}
    }
    public record View(List<Summary> groups,Summary selected,long revision,List<Row> rows,List<Grant> grants){
        public View{
            groups=List.copyOf(groups);rows=List.copyOf(rows);grants=List.copyOf(grants);
            if(groups.size()>MAX_VISIBLE||rows.size()>MAX_MEMBERS||grants.size()>MAX_GRANTS||selected==null&&(revision!=0||!rows.isEmpty()||!grants.isEmpty())||selected!=null&&(revision<1||!groups.contains(selected)||selected.role()!=Role.OWNER&&!grants.isEmpty()))throw new IllegalArgumentException("Invalid group view");
        }
    }
    public record Change(boolean ok,UUID selected){}
    private final LinkedHashMap<UUID,Group> groups=new LinkedHashMap<>();
    private static boolean valid(UUID id){return id!=null&&!id.equals(new UUID(0,0));}
    public static boolean validName(String name){
        return name!=null&&!name.isBlank()&&name.length()<=MAX_NAME&&name.codePoints().noneMatch(c->Character.isISOControl(c)||Character.getType(c)==Character.FORMAT||Character.getType(c)==Character.SURROGATE||c==0xa7||Character.getType(c)==Character.LINE_SEPARATOR||Character.getType(c)==Character.PARAGRAPH_SEPARATOR);
    }
    private long ownCount(UUID actor){return groups.values().stream().filter(g->g.owner.equals(actor)).count();}
    private long visibleCount(UUID actor){return groups.values().stream().filter(g->g.role(actor)!=null).count();}
    private boolean duplicateName(UUID owner,String name,UUID except){return groups.values().stream().anyMatch(g->g.owner.equals(owner)&&!g.id.equals(except)&&g.name.equalsIgnoreCase(name));}
    public List<Group> stored(){return List.copyOf(groups.values());}
    public static SharedCollectionLedger restore(Collection<Group> stored){
        if(stored.size()>MAX_GROUPS)throw new IllegalArgumentException("Too many groups");
        var l=new SharedCollectionLedger();
        for(var g:stored){
            if(l.groups.containsKey(g.id)||l.duplicateName(g.owner,g.name,g.id)||l.ownCount(g.owner)>=MAX_OWN||l.visibleCount(g.owner)>=MAX_VISIBLE||g.grants.stream().anyMatch(v->l.visibleCount(v.player())>=MAX_VISIBLE))throw new IllegalArgumentException("Invalid ledger");
            l.groups.put(g.id,g);
        }return l;
    }
    public UUID create(UUID actor,String name,List<Ref> selected,Map<Ref,Row> permitted){
        if(!valid(actor)||!validName(name)||selected==null||selected.size()>MAX_MEMBERS||selected.stream().anyMatch(r->r==null||!permitted.containsKey(r))||new HashSet<>(selected).size()!=selected.size()||groups.size()>=MAX_GROUPS||ownCount(actor)>=MAX_OWN||visibleCount(actor)>=MAX_VISIBLE||duplicateName(actor,name.strip(),null))return null;
        UUID id;do{id=UUID.randomUUID();}while(groups.containsKey(id));
        groups.put(id,new Group(id,actor,name.strip(),1,selected,List.of()));return id;
    }
    private Group current(UUID actor,UUID id,long revision,boolean ownerOnly){
        var g=groups.get(id);if(g==null||g.revision!=revision||g.revision==Long.MAX_VALUE)return null;
        Role r=g.role(actor);return r==Role.OWNER||!ownerOnly&&r==Role.EDITOR?g:null;
    }
    public boolean ownsCurrent(UUID actor,UUID id,long revision){return current(actor,id,revision,true)!=null;}
    private void replace(Group g,String name,List<Ref> refs,List<Grant> grants){groups.put(g.id,new Group(g.id,g.owner,name,g.revision+1,refs,grants));}
    public boolean add(UUID actor,UUID id,long revision,Ref ref,Map<Ref,Row> permitted){
        var g=current(actor,id,revision,false);
        if(g==null||ref==null||!permitted.containsKey(ref)||g.refs.contains(ref)||g.refs.size()>=MAX_MEMBERS)return false;
        var refs=new ArrayList<>(g.refs);refs.add(ref);replace(g,g.name,refs,g.grants);return true;
    }
    public boolean remove(UUID actor,UUID id,long revision,Ref ref,Map<Ref,Row> permitted){
        var g=current(actor,id,revision,false);
        if(g==null||ref==null||!permitted.containsKey(ref)||!g.refs.contains(ref))return false;
        var refs=new ArrayList<>(g.refs);refs.remove(ref);replace(g,g.name,refs,g.grants);return true;
    }
    public boolean rename(UUID actor,UUID id,long revision,String name){
        var g=current(actor,id,revision,true);if(g==null||!validName(name)||duplicateName(actor,name.strip(),id))return false;
        replace(g,name.strip(),g.refs,g.grants);return true;
    }
    public boolean delete(UUID actor,UUID id,long revision){if(current(actor,id,revision,true)==null)return false;groups.remove(id);return true;}
    public boolean grant(UUID actor,UUID id,long revision,Grant grant){
        var g=current(actor,id,revision,true);
        if(g==null||grant==null||g.owner.equals(grant.player))return false;
        var grants=new ArrayList<>(g.grants);boolean known=grants.removeIf(v->v.player.equals(grant.player));
        if(!known&&(grants.size()>=MAX_GRANTS||visibleCount(grant.player)>=MAX_VISIBLE))return false;
        grants.add(grant);replace(g,g.name,g.refs,grants);return true;
    }
    public boolean revoke(UUID actor,UUID id,long revision,UUID target){
        var g=current(actor,id,revision,true);if(g==null)return false;var grants=new ArrayList<>(g.grants);
        if(!grants.removeIf(v->v.player.equals(target)))return false;replace(g,g.name,g.refs,grants);return true;
    }
    public View view(UUID actor,UUID selected,Map<Ref,Row> permitted){
        var visible=groups.values().stream().filter(g->g.role(actor)!=null).map(g->new Summary(g.id,g.name,g.role(actor))).toList();
        var pick=visible.stream().filter(g->g.id.equals(selected)).findFirst().orElse(null);
        if(pick==null)return new View(visible,null,0,List.of(),List.of());
        var group=groups.get(pick.id);
        // The group grant is not a grant to any referenced media. Do not expose absent entries or hidden counts.
        var rows=group.refs.stream().map(permitted::get).filter(Objects::nonNull).toList();
        return new View(visible,pick,group.revision,rows,pick.role==Role.OWNER?group.grants:List.of());
    }
}
