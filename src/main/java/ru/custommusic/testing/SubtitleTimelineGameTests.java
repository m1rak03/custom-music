package ru.custommusic.testing;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import ru.custommusic.*;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class SubtitleTimelineGameTests{
 @GameTest(template="test_empty",batch="local_caption_timing") public static void captionUsesActualDisplayTimelineWithoutMedia(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,2));l.setBlockAndUpdate(at,CustomMusic.PROJECTOR.get().defaultBlockState());
  var d=(DisplayEntity)l.getBlockEntity(at);String opaque="storage:"+UUID.randomUUID();var s=d.sharedVideo;s.source(opaque,1000);
  var track=LocalSubtitleTrack.parse("WEBVTT\n\n00:01.000 --> 00:02.000\nA brass switch.\n\n00:03.000 --> 00:04.000\nThe indicator lights up.","vtt");
  var key=new LocalSubtitleTrack.Key(l.dimension().location().toString(),d.id,at.asLong(),s.session(),s.url());
  s.command(SharedPlayback.PLAYING,1000,1000);h.assertTrue(track.linesAt(s.position(1500)).equals(List.of("A brass switch.")),"Active caption uses live server playhead");
  s.command(SharedPlayback.PAUSED,1500,1500);h.assertTrue(track.linesAt(s.position(9000)).equals(List.of("A brass switch.")),"Paused playhead holds caption");
  s.command(SharedPlayback.PAUSED,3500,9000);h.assertTrue(track.linesAt(s.position(12000)).equals(List.of("The indicator lights up.")),"Seek changes caption without a decoder");
  h.assertTrue(key.matches(l.dimension().location().toString(),d.id,at.asLong(),s.session(),s.url(),true),"Authorized same placement/session");
  s.source(opaque,13000);h.assertTrue(!key.matches(l.dimension().location().toString(),d.id,at.asLong(),s.session(),s.url(),true),"Even same logical source in new session cannot reuse local captions");
  h.assertTrue(!key.matches(l.dimension().location().toString(),d.id,at.asLong(),key.session(),key.source(),false),"Revoked watch prevents caption");h.succeed();
 }
}
