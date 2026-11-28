package ru.custommusic;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class HeadphonePairingsTest {
 @Test void multiplePlayersCanPairWithoutReplacingOneAnother(){
  var pairings=new HeadphonePairings();var ids=new ArrayList<UUID>();
  for(int i=0;i<HeadphonePairings.MAX_LISTENERS;i++){
   var id=UUID.randomUUID();ids.add(id);assertTrue(pairings.add(id));
  }
  assertEquals(HeadphonePairings.MAX_LISTENERS,pairings.size());
  assertFalse(pairings.add(ids.get(0)));
  assertFalse(pairings.add(UUID.randomUUID()));
  assertEquals(ids,pairings.ids());
  assertTrue(pairings.remove(ids.get(2)));
  assertTrue(pairings.contains(ids.get(0)));
  assertTrue(pairings.contains(ids.get(7)));
  assertTrue(pairings.add(UUID.randomUUID()));
 }
 @Test void saveReloadAndLegacyMigrationKeepsOrderAndDeduplicates(){
  var a=UUID.randomUUID();var b=UUID.randomUUID();
  var list=new HeadphonePairings();list.load(List.of(a,b,a));
  assertEquals(List.of(a,b),list.ids());
  var restored=new HeadphonePairings();restored.load(list.ids());
  assertEquals(list.ids(),restored.ids());
  restored.load(List.of(a));assertEquals(List.of(a),restored.ids());
  assertEquals(a,restored.first());
 }
 @Test void doesNotLeakMutablePairingCollection(){
  var pairings=new HeadphonePairings();pairings.add(UUID.randomUUID());
  assertThrows(UnsupportedOperationException.class,()->pairings.ids().clear());
  pairings.load(null);assertTrue(pairings.isEmpty());
 }
}
