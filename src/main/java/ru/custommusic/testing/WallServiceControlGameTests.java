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
 public static void realRaisedKeycapInterceptsObliqueRayAcrossFourFacings(GameTestHelper h){
   var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var block=CustomMusic.WEB_KEYBOARD.get();
   for(Direction f:Direction.Plane.HORIZONTAL){
     var state=block.defaultBlockState().setValue(WebKeyboardBlock.FACING,f);l.setBlockAndUpdate(p,state);
     // Independent authored keycap centre at 3.38px. The old y=3 plane
     // lets this shallow ray slip across a button edge into the keyboard body.
     for(double u:new double[]{4.75,8.25}){
       var from=switch(f){case NORTH->new Vec3(u,3.9,10.5);case EAST->new Vec3(5.5,3.9,u);case SOUTH->new Vec3(16-u,3.9,5.5);case WEST->new Vec3(10.5,3.9,16-u);default->throw new AssertionError();};
       var side=Vec3.atLowerCornerOf(f.getClockWise().getNormal());
       var top=new Vec3(from.x(),3.38,from.z()).scale(1/16d).add(Vec3.atLowerCornerOf(p));
       // Approach along the cap while aiming just 0.25px from its trailing edge.
       var rayStart=top.subtract(side.scale(.10)).add(0,.032,0);
       var rayEnd=top.add(side.scale(.10)).add(0,-.032,0);
       var hit=state.getShape(l,p).clip(rayStart,rayEnd,p);
       h.assertTrue(hit!=null&&hit.getDirection()==Direction.UP&&Math.abs(hit.getLocation().y-p.getY()-3.38/16)<.0001,"Ray hits visible raised cap at exact top "+f);
       var q=hit.getLocation().subtract(Vec3.atLowerCornerOf(p));
       var expected=u<5?WallPanelGeometry.K.LINK:WallPanelGeometry.K.CHECK;
       h.assertTrue(WallPanelGeometry.key(WallPanelGeometry.D.KEYBOARD,WallPanelGeometry.F.valueOf(f.name()),hit.getDirection().name(),q.x,q.y,q.z)==expected,"Proper visible key classified "+f+" "+expected);
       h.assertTrue(state.getCollisionShape(l,p).bounds().maxY==3./16,"Physical collision remains original");
     }
   }h.succeed();
 }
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
   var a=new Actor(l);a.setPos(p.getCenter());a.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(CustomMusic.WEB_KEYBOARD.get()));var menu=a.containerMenu;var check=hit(p,Direction.UP,7,3.38,10.5);var pair=hit(p,Direction.UP,3.5,3.38,10.5);
   h.assertTrue(WallPhysicalControls.interact(l,ks,kb,p,a,check)==UNAVAILABLE&&kb.target==null,"Status does not auto-pair");long nav=wall.navigation;
   ks.useWithoutItem(l,a,pair);h.assertTrue(wall.anchor.equals(kb.target)&&wall.surface.equals(kb.surface),"Native key binds exact loaded wall");
   h.assertTrue(WallPhysicalControls.interact(l,ks,kb,p,a,check)==CHECKED,"Check uses the matching block in hand");a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(CustomMusic.WEB_DISPLAY.get()));h.assertTrue(WallPhysicalControls.interact(l,ws,wall,t,a,hit(t,Direction.NORTH,2,1,7))==INFO,"Existing binding and wall dimensions are verified without a menu");
   a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(CustomMusic.WEB_KEYBOARD.get()));var identity=kb.surface;l.removeBlock(t,false);WebDisplayNetworks.flush(l);l.setBlockAndUpdate(t,ws);WebDisplayNetworks.flush(l);
   h.assertTrue(WallPhysicalControls.interact(l,ks,kb,p,a,check)==UNAVAILABLE&&identity.equals(kb.surface),"A replaced wall does not inherit the original keyboard assertion");
   a.setPos(p.east(20).getCenter());h.assertTrue(WallPhysicalControls.interact(l,ks,kb,p,a,pair)==DENIED&&identity.equals(kb.surface),"Distant player cannot re-pair");
   h.assertTrue(a.containerMenu==menu&&wall.navigation==nav,"No service key opened a browser or issued navigation");h.succeed();
 }
}
