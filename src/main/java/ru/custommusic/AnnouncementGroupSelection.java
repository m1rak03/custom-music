package ru.custommusic;
import java.util.*;
import ru.custommusic.NamedOutputGroups.*;
/** Projects only exact already-visible members. Hidden member coordinates never enter the response. */
final class AnnouncementGroupSelection {
 record Result(List<Member> speakers,int excluded){Result{speakers=List.copyOf(speakers);}}
 static Result project(Ledger ledger,int mask,Set<Member> available){
  if(ledger==null||mask<=0||mask>65535||(mask>>>ledger.groups().size())!=0)return null;
  var union=new LinkedHashSet<Member>();for(int i=0;i<ledger.groups().size();i++)if((mask&(1<<i))!=0)union.addAll(ledger.groups().get(i).members());
  var visible=union.stream().filter(m->m.kind()==Kind.SPEAKER&&available.contains(m)).toList();
  return visible.isEmpty()||visible.size()>32?null:new Result(visible,union.size()-visible.size());
 }
}
