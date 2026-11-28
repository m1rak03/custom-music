package ru.custommusic.testing;
import ru.custommusic.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class PortraitVideoGameTests {
 @GameTest(template="test_empty")
 public static void portraitAspectPersistsOnTvAndProjector(GameTestHelper h){
  var world=h.getLevel();var tvPos=h.absolutePos(new BlockPos(1,1,1));var projectorPos=tvPos.east(2);
  world.setBlockAndUpdate(tvPos,CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  world.setBlockAndUpdate(projectorPos,CustomMusic.PROJECTOR.get().defaultBlockState());
  var tv=(DisplayEntity)world.getBlockEntity(tvPos);
  var projector=(ProjectorEntity)world.getBlockEntity(projectorPos);
  tv.aspect=4;projector.aspect=4;
  var tvReload=new DisplayEntity(tvPos,tv.getBlockState());
  tvReload.loadWithComponents(tv.saveWithoutMetadata(world.registryAccess()),world.registryAccess());
  var projectorReload=new ProjectorEntity(projectorPos,projector.getBlockState());
  projectorReload.loadWithComponents(projector.saveWithoutMetadata(world.registryAccess()),world.registryAccess());
  h.assertTrue(tvReload.aspect==4,"TV portrait 9:16 mode survives world reload");
  h.assertTrue(projectorReload.aspect==4,"Projector portrait 9:16 mode survives world reload");
  h.succeed();
 }
}
