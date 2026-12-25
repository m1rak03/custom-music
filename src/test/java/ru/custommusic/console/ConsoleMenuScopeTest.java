package ru.custommusic.console;
import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
final class ConsoleMenuScopeTest {
 record World(String key){} record Console(String id){}
 @Test void exactServerInstanceAndWorldRequiredEvenWhenPersistentIdentityMatches(){
  var original=new World("same-key");var sameKeyNewWorld=new World("same-key");var old=new Console("same-uuid");var reloaded=new Console("same-uuid");
  var generation=new Object();var scope=new ConsoleMenuScope(original,old,generation,false);
  assertTrue(scope.accepts(original,old,generation));assertFalse(scope.accepts(original,old,new Object()));assertFalse(scope.accepts(original,reloaded,generation));
  assertFalse(scope.accepts(sameKeyNewWorld,old,generation));assertFalse(scope.accepts(original,null,generation));
  assertFalse(new ConsoleMenuScope(original,null,null,false).accepts(original,old,generation));
 }
 @Test void clientCanWaitForTrackingButCannotCrossWorld(){
  var world=new Object();var console=new Object();var scope=new ConsoleMenuScope(world,null,null,true);
  assertTrue(scope.accepts(world,console,null));assertFalse(scope.accepts(world,null,null));assertFalse(scope.accepts(new Object(),console,null));
 }
}
