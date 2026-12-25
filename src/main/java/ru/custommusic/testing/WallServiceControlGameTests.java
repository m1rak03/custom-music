package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;
import ru.custommusic.network.WebDisplayNetworks;
import static ru.custommusic.WallPhysicalControls.Result.*;
import java.util.*;

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class WallServiceControlGameTests {
 private static final class Actor extends FakePlayer{
   boolean spectator;Component last;
   Actor(ServerLevel level){super(level,new GameProfile(UUID.randomUUID(),"panelService"));}
   @Override public boolean isSpectator(){return spectator;}
   @Override public void displayClientMessage(Component c,boolean overlay){last=c;}
 }
 private static BlockHitResult hit(BlockPos p,Direction d,double x,double y,double z){return new BlockHitResult(new Vec3(p.getX()+x/16,p.getY()+y/16,p.getZ()+z/16),d,p,false);}
 @GameTest(template="test_empty",batch="physical_wall_keys")
 public static void realProjectionTileTracksTestPatternButDoesNotSaveIt(GameTestHelper h){
   var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var s=CustomMusic.PROJECTION_SCREEN.get().defaultBlockState();l.setBlockAndUpdate(p,s);
   var tile=(ProjectionScreenEntity)l.getBlockEntity(p);var a=new Actor(l);a.setPos(p.north().getCenter());var key=hit(p,Direction.NORTH,2,1,7.5);var projector=tile.projector;a.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
   s.useWithoutItem(l,a,key);
   h.assertTrue(WallPanelGeometry.on(l.getGameTime(),tile.calibrationUntil())&&tile.getUpdateTag(l.registryAccess()).contains("CalibrationUntil")&&!tile.saveWithoutMetadata(l.registryAccess()).contains("CalibrationUntil"),"Explicit native use sends a temporary grid without writing it to world saves");
   s.useWithoutItem(l,a,key);h.assertTrue(tile.calibrationUntil()==0&&Objects.equals(projector,tile.projector),"Second press removes it without assigning a source");
   a.spectator=true;s.useWithoutItem(l,a,key);h.assertTrue(tile.calibrationUntil()==0,"Spectators cannot activate service pattern");a.spectator=false;
   l.removeBlock(p,false);l.setBlockAndUpdate(p,s);h.assertTrue(WallPhysicalControls.interact(l,s,tile,p,a,key)==DENIED,"Replacing a tile invalidates captured control state");h.succeed();
 }
 @GameTest(template="test_empty",batch="physical_wall_keys")
 public static void pairAndCheckAreExplicitNeverOpenBrowserOrCommandWall(GameTestHelper h){
   var l=h.getLevel();var p=h.absolutePos(new BlockPos(3,1,3));var t=p.north();var ks=CustomMusic.WEB_KEYBOARD.get().defaultBlockState();var ws=CustomMusic.WEB_DISPLAY.get().defaultBlockState();
   l.setBlockAndUpdate(t,ws);l.setBlockAndUpdate(p,ks);WebDisplayNetworks.flush(l);var wall=(WebDisplayEntity)l.getBlockEntity(t);var kb=(WebKeyboardEntity)l.getBlockEntity(p);
   var a=new Actor(l);a.setPos(p.getCenter());a.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));var menu=a.containerMenu;var check=hit(p,Direction.UP,7,3,10.5);var pair=hit(p,Direction.UP,3.5,3,10.5);
   h.assertTrue(WallPhysicalControls.interact(l,ks,kb,p,a,check)==UNAVAILABLE&&kb.target==null,"Status does not auto-pair");long nav=wall.navigation;
   ks.useWithoutItem(l,a,pair);h.assertTrue(wall.anchor.equals(kb.target)&&wall.surface.equals(kb.surface),"Native key binds exact loaded wall");
   h.assertTrue(WallPhysicalControls.interact(l,ks,kb,p,a,check)==CHECKED&&WallPhysicalControls.interact(l,ws,wall,t,a,hit(t,Direction.NORTH,2,1,7))==INFO,"Existing binding and wall dimensions are verified without a menu");
   var identity=kb.surface;l.removeBlock(t,false);WebDisplayNetworks.flush(l);l.setBlockAndUpdate(t,ws);WebDisplayNetworks.flush(l);
   h.assertTrue(WallPhysicalControls.interact(l,ks,kb,p,a,check)==UNAVAILABLE&&identity.equals(kb.surface),"A replaced wall does not inherit the original keyboard assertion");
   a.setPos(p.east(20).getCenter());h.assertTrue(WallPhysicalControls.interact(l,ks,kb,p,a,pair)==DENIED&&identity.equals(kb.surface),"Distant player cannot re-pair");
   h.assertTrue(a.containerMenu==menu&&wall.navigation==nav,"No service key opened a browser or issued navigation");h.succeed();
 }
}
