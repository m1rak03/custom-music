package ru.custommusic;
import java.util.*;
import ru.custommusic.NamedOutputGroups.*;
public class AnnouncementGroupsSmoke {
 static void check(boolean yes){if(!yes)throw new AssertionError();}
 static Member speaker(int i){return new Member("minecraft:overworld",i,new UUID(0,i),Kind.SPEAKER);}
 public static void main(String[] args){
  var a=speaker(1);var b=speaker(2);var 숨=speaker(3);var d=new Member("minecraft:overworld",10,new UUID(1,10),Kind.DISPLAY);
  var groups=List.of(new Group(UUID.randomUUID(),"A",List.of(a,b,d)),new Group(UUID.randomUUID(),"B",List.of(b,숨)));
  var ledger=new Ledger(2,groups);var r=AnnouncementGroupSelection.project(ledger,3,Set.of(a,b));
  check(r!=null&&r.speakers().equals(List.of(a,b))&&r.excluded()==2);check(AnnouncementGroupSelection.project(ledger,0,Set.of(a))==null);check(AnnouncementGroupSelection.project(ledger,4,Set.of(a))==null);check(AnnouncementGroupSelection.project(ledger,1,Set.of())==null);
  var chosen=new ArrayList<Group>();var all=new HashSet<Member>();for(int i=0;i<3;i++){var ms=new ArrayList<Member>();for(int j=0;j<16;j++)ms.add(speaker(100+i*16+j));all.addAll(ms);chosen.add(new Group(UUID.randomUUID(),""+i,ms));}
  check(AnnouncementGroupSelection.project(new Ledger(0,chosen),7,all)==null);check(AnnouncementGroupSelection.project(new Ledger(0,chosen),3,all).speakers().size()==32);System.out.println("6/6 real named-group scope and limit checks passed");
 }
}
