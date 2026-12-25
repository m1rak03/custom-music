package ru.custommusic;
import org.junit.jupiter.api.Test;
import java.util.*;
import ru.custommusic.UnifiedMediaSearch.*;
import ru.custommusic.SharedCollectionLedger.*;
import static org.junit.jupiter.api.Assertions.*;
class SharedCollectionLedgerTest {
 final UUID owner=UUID.randomUUID(),viewer=UUID.randomUUID(),editor=UUID.randomUUID(),outsider=UUID.randomUUID();
 final Ref open=new Ref(UUID.randomUUID(),Kind.VIDEO),secret=new Ref(UUID.randomUUID(),Kind.AUDIO),another=new Ref(UUID.randomUUID(),Kind.VIDEO);
 private Map<Ref,Row> media(Ref... refs){var m=new HashMap<Ref,Row>();for(Ref r:refs)m.put(r,new Row(r,r==secret?"private audio":"visible",false));return m;}
 @Test void rolesAndSourceAclNeverLeakHiddenMembershipOrOtherGroups(){
  var l=new SharedCollectionLedger();UUID id=l.create(owner,"Friends",List.of(open,secret),media(open,secret));assertNotNull(id);
  assertTrue(l.grant(owner,id,1,new Grant(viewer,"Viewer",Role.VIEWER)));
  assertTrue(l.grant(owner,id,2,new Grant(editor,"Editor",Role.EDITOR)));
  var visible=l.view(viewer,id,media(open));assertEquals(List.of(open),visible.rows().stream().map(Row::ref).toList());assertTrue(visible.grants().isEmpty());
  assertTrue(l.view(outsider,id,media(open,secret)).groups().isEmpty());assertNull(l.view(outsider,id,media(open,secret)).selected());
  assertFalse(l.add(viewer,id,3,another,media(another)));assertFalse(l.remove(editor,id,3,secret,media(open)));
  assertTrue(l.add(editor,id,3,another,media(another)));assertFalse(l.grant(editor,id,4,new Grant(outsider,"Other",Role.EDITOR)));
  assertFalse(l.remove(owner,id,3,open,media(open))); // stale revision
  assertTrue(l.revoke(owner,id,4,viewer));assertTrue(l.view(viewer,id,media(open,secret)).groups().isEmpty());
  assertFalse(l.add(viewer,id,5,open,media(open)));
  assertEquals(Set.of(open,secret,another),Set.copyOf(l.view(owner,id,media(open,secret,another)).rows().stream().map(Row::ref).toList()));
 }
 @Test void createCopiesOnlyExplicitPermittedRefsAndOwnerOnlyCanDelete(){
  var l=new SharedCollectionLedger();assertNull(l.create(owner,"Not allowed",List.of(secret),media(open)));
  UUID id=l.create(owner,"Empty",List.of(),Map.of());assertNotNull(id);
  assertTrue(l.grant(owner,id,1,new Grant(editor,"Editor",Role.EDITOR)));
  assertFalse(l.delete(editor,id,2));assertFalse(l.rename(editor,id,2,"Stolen"));
  assertTrue(l.rename(owner,id,2,"Renamed"));assertTrue(l.delete(owner,id,3));assertTrue(l.view(editor,id,media(open)).groups().isEmpty());
 }
 @Test void ownerGrantIsImpossibleAndGroupAndRoleLimitsAreBounded(){
  var l=new SharedCollectionLedger();UUID id=l.create(owner,"Friends",List.of(),Map.of());
  assertThrows(IllegalArgumentException.class,()->new Grant(viewer,"Viewer",Role.OWNER));
  for(int i=0;i<SharedCollectionLedger.MAX_GRANTS;i++)assertTrue(l.grant(owner,id,i+1,new Grant(new UUID(9,i),"Player"+i,Role.VIEWER)));
  assertFalse(l.grant(owner,id,SharedCollectionLedger.MAX_GRANTS+1,new Grant(editor,"Editor",Role.EDITOR)));
  assertFalse(l.grant(owner,id,SharedCollectionLedger.MAX_GRANTS+1,new Grant(owner,"Owner",Role.EDITOR)));
 }
}
