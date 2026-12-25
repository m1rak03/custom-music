package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import java.util.IdentityHashMap;
import static org.junit.jupiter.api.Assertions.*;

class SpeakerMediaClaimsTest {
 @Test void selectedWebOrDesktopClaimSuppressesOnlyMatchingLegacyOutput(){
  var claims=new SpeakerMediaClaims<String,Object>();var routed=new Object();var nearby=new Object();
  var dest=new SpeakerMediaClaims.Route(UUID.randomUUID(),42);var wrong=new SpeakerMediaClaims.Route(dest.device(),43);
  var candidates=new IdentityHashMap<Object,SpeakerMediaClaims.Route>();candidates.put(routed,dest);
  claims.replace("web",candidates,()->true);
  assertTrue(claims.ready(routed,dest));assertFalse(claims.ready(nearby,dest));assertFalse(claims.ready(routed,wrong));
  assertTrue(SpeakerMediaClaims.mediaWins(true,true,claims.ready(routed,dest)));
  assertFalse(SpeakerMediaClaims.mediaWins(true,true,claims.ready(nearby,dest)));
 }
 @Test void pausedOrStalePcmReleasesClaimWithoutCreatingAnything(){
  var claims=new SpeakerMediaClaims<String,Object>();var speaker=new Object();var dest=new SpeakerMediaClaims.Route(UUID.randomUUID(),42);
  boolean[] pcm={true};var candidates=new IdentityHashMap<Object,SpeakerMediaClaims.Route>();candidates.put(speaker,dest);
  claims.replace("desktop",candidates,()->pcm[0]);assertTrue(claims.owns("desktop",speaker,dest));
  pcm[0]=false;assertFalse(claims.ready(speaker,dest));assertFalse(claims.owns("desktop",speaker,dest));
  assertFalse(SpeakerMediaClaims.mediaWins(true,true,claims.ready(speaker,dest)));
  // A retired candidate does not become active just because the decoder reports more samples.
  claims.clear("desktop");pcm[0]=true;assertFalse(claims.ready(speaker,dest));
 }
 @Test void otherProducerDoesNotInheritReplacedIdentity(){
  var claims=new SpeakerMediaClaims<String,Object>();var speaker=new Object();var dest=new SpeakerMediaClaims.Route(UUID.randomUUID(),42);
  var c=new IdentityHashMap<Object,SpeakerMediaClaims.Route>();c.put(speaker,dest);
  claims.replace("video",c,()->true);claims.replace("desktop",c,()->true);
  claims.clear("video");assertFalse(claims.owns("video",speaker,dest));assertTrue(claims.owns("desktop",speaker,dest));
  c.clear();assertTrue(claims.ready(speaker,dest));claims.replace("desktop",c,()->true);assertFalse(claims.ready(speaker,dest));
 }
 @Test void withdrawingAnOutputDoesNotRetireOtherSpeakersOrProducers(){
  var claims=new SpeakerMediaClaims<String,Object>();var a=new Object();var b=new Object();var dest=new SpeakerMediaClaims.Route(UUID.randomUUID(),42);
  var c=new IdentityHashMap<Object,SpeakerMediaClaims.Route>();c.put(a,dest);c.put(b,dest);
  claims.replace("desktop",c,()->true);claims.replace("video",c,()->true);
  claims.withdraw(a);assertFalse(claims.ready(a,dest));assertTrue(claims.owns("desktop",b,dest));assertTrue(claims.owns("video",b,dest));
 }
 @Test void priorityCannotCreateMediaAndNormalLegacyWinsWhenPlaying(){
  assertFalse(SpeakerMediaClaims.mediaWins(true,false,false));assertFalse(SpeakerMediaClaims.mediaWins(true,true,false));
  assertFalse(SpeakerMediaClaims.mediaWins(false,true,true));assertTrue(SpeakerMediaClaims.mediaWins(false,false,true));
  assertTrue(SpeakerMediaClaims.mediaWins(true,true,true));
 }
 @Test void releaseLegacyOnlyForTheExactCurrentVoice(){
  var disposed=new java.util.ArrayList<Object>();var registry=new PlaybackSessions<Integer,Object>(disposed::add);var old=new Object();var replacement=new Object();
  registry.ensure(1,"a",1,()->old);assertFalse(registry.removeIf(1,o->o==replacement));assertEquals(1,registry.size());
  assertTrue(registry.removeIf(1,o->o==old));assertEquals(java.util.List.of(old),disposed);
  registry.ensure(1,"b",2,()->replacement);assertFalse(registry.removeIf(1,o->o==old));assertEquals(1,registry.size());
 }
}
