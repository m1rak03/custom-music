package ru.custommusic.testing;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.components.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import ru.custommusic.*;
import ru.custommusic.client.*;
import java.nio.file.*;

/** Opt-in real client check of the material-only table, including ordinary block interaction. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class EngineeringUiSmoke {
    private static final String WORLD="UiTest";
    private static int stage,ticks,total,frames;
    private static Path folder,world;
    private static boolean starting;
    @SubscribeEvent public static void frame(RenderFrameEvent.Post event){if(folder!=null&&stage<6)frames++;}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!Boolean.getBoolean("custommusic.engineeringSmoke")||stage>=6)return;
        var mc=Minecraft.getInstance();
        try{
            if(++total>6000)throw new IllegalStateException("GUI test timeout at stage "+stage+", screen="+mc.screen);
            if(mc.getOverlay()!=null)return;
            if(folder==null){
                // Test fixtures must never clear a player's live inventory, even if a stale launch flag remains.
                Path root=mc.gameDirectory.toPath().toRealPath(),saves=root.resolve("saves");
                if(!Files.isRegularFile(root.resolve("ENGINEERING_SMOKE_ALLOWED"),LinkOption.NOFOLLOW_LINKS)||Files.isSymbolicLink(saves))
                    throw new IllegalStateException("Refusing non-disposable game directory");
                world=saves.resolve(WORLD);
                if(Files.exists(world,LinkOption.NOFOLLOW_LINKS)||mc.level!=null)
                    throw new IllegalStateException("Refusing existing world; start with an empty disposable game directory");
                folder=Files.createDirectory(root.resolve("engineering-captures"));
            }
            if(mc.level==null){
                if(!starting&&mc.screen instanceof TitleScreen title){
                    starting=true;
                    mc.createWorldOpenFlows().createFreshLevel(WORLD,MinecraftServer.DEMO_SETTINGS,WorldOptions.DEMO_OPTIONS,
                            WorldPresets::createNormalWorldDimensions,title);
                }
                return;
            }
            if(mc.player==null||mc.getSingleplayerServer()==null)return;
            if(stage==0){
                if(!starting||!mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toRealPath().equals(world))
                    throw new IllegalStateException("Refusing to edit a non-fixture world");
                BlockPos pos=mc.player.blockPosition().offset(1,0,1);
                var playerId=mc.player.getUUID();var server=mc.getSingleplayerServer();
                server.execute(()->{
                    var p=server.getPlayerList().getPlayer(playerId);var level=p.serverLevel();
                    level.setBlockAndUpdate(pos,CustomMusic.ENGINEERING.get().defaultBlockState());
                    p.getInventory().clearContent();
                    var key=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"radio");
                    var parts=((EngineeringRecipe)level.getRecipeManager().byKey(key).orElseThrow().value()).materials();
                    for(int i=0;i<parts.size();i++){
                        var part=parts.get(i);p.getInventory().setItem(i,part.ingredient().getItems()[0].copyWithCount(part.count()));
                    }
                    var hit=new BlockHitResult(new Vec3(pos.getX()+.2,pos.getY()+1,pos.getZ()+.8),Direction.UP,pos,false);
                    level.getBlockState(pos).useWithoutItem(level,p,hit);
                });step(1);return;
            }
            if(!(mc.screen instanceof EngineeringScreen screen))return;
            if(++ticks==1)GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),1,1); // No tooltip may cover the probe.
            if(ticks<25||frames<3)return;
            var search=screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
            String radio=new ItemStack(CustomMusic.RADIO_ITEM.get()).getHoverName().getString();
            var craft=button(screen,Component.translatable("engineering.custommusic.craft").getString());
            var category=button(screen,Component.translatable("engineering.custommusic.short.computers").getString());
            if(stage==1){
                if(screen.getMenu().selected()==null||!screen.getMenu().selected().result().is(CustomMusic.RADIO_ITEM.get())||!screen.getMenu().ready())return;
                if(screen.getMenu().recipes.stream().anyMatch(r->CustomMusic.retiredCatalogueItem(r.value().result().getItem()))
                        ||screen.getMenu().recipes.stream().filter(r->r.value().result().is(CustomMusic.COMPUTER_ITEM.get())).count()!=2)
                    throw new IllegalStateException("Live menu materials or active recipe filter incorrect");
                // Six categories, five paginated rows, two page arrows, craft + two cosmetics.
                if(screen.children().stream().filter(Button.class::isInstance).count()!=16)
                    throw new IllegalStateException("Unexpected extra controls in ordinary engineering menu");
                capture(mc,"01-ready");search.setValue("definitely_no_recipe");step(2);return;
            }
            if(stage==2){
                capture(mc,"02-search-empty");
                if(visibleRows(screen)>0||craft.active)throw new IllegalStateException("Empty search still shows a recipe or enabled crafting");
                search.setValue("");click(screen,category);step(3);return;
            }
            if(stage==3){
                capture(mc,"03-computer-category");
                if(screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .anyMatch(b->b.visible&&b.getWidth()==106&&b.getMessage().getString().equals(radio)))
                    throw new IllegalStateException("Category did not filter radio");
                click(screen,category);search.setValue("custommusic:radio");
                click(screen,button(screen,radio));step(4);return;
            }
            if(stage==4){
                if(screen.getMenu().selected()==null||!screen.getMenu().selected().result().is(CustomMusic.RADIO_ITEM.get())||!craft.active)
                    throw new IllegalStateException("Actual radio selection or materials not synchronized");
                capture(mc,"04-radio-ready");checkRecipePixels(mc,screen,"04-radio-ready");click(screen,craft);click(screen,craft);step(5);return;
            }
            if(stage==5){
                if(mc.player.getInventory().countItem(CustomMusic.RADIO_ITEM.get())!=1||screen.getMenu().ready()||craft.active
                        ||screen.getMenu().selected().materials().stream().anyMatch(p->screen.getMenu().owned(p)!=0))
                    throw new IllegalStateException("Exact material debit or duplicate click protection failed");
                capture(mc,"05-crafted-missing");checkRecipePixels(mc,screen,"05-crafted-missing");
                Files.writeString(folder.resolve("result.txt"),"PASS: ordinary native table opening, expected controls, material recipe synchronization, actual framebuffer result icon, six material icons and counts, headings, frame and input/inventory slot wells (ready + missing), actual scaled category and recipe clicks, search, exact craft, double-click protection and missing-material UI.");
                com.mojang.logging.LogUtils.getLogger().info("ENGINEERING_UI_SMOKE PASS");step(6);mc.stop();
            }
        }catch(Exception ex){com.mojang.logging.LogUtils.getLogger().error("ENGINEERING_UI_SMOKE FAIL",ex);try{if(folder!=null)Files.writeString(folder.getParent().resolve("engineering-failure.txt"),ex.toString());}catch(Exception ignored){}step(6);mc.stop();}
    }
    private static void step(int next){stage=next;ticks=0;frames=0;}
    private static long visibleRows(EngineeringScreen screen){return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).filter(b->b.visible&&b.getWidth()==106).count();}
    private static Button button(EngineeringScreen screen,String label){return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).filter(b->b.visible&&b.getMessage().getString().equals(label)).findFirst().orElseThrow();}
    private static void click(EngineeringScreen s,Button b){
        int requested=100+25*Math.round((Math.clamp(ClientUiConfig.scale(),100,200)-100)/25f);
        double scale=Math.min(requested/100f,Math.min(s.width/310f,s.height/240f));
        double x=(b.getX()+b.getWidth()*.5)*scale,y=(b.getY()+b.getHeight()*.5)*scale;
        // The second craft click may have become disabled after immediate local refresh; server still owns the debit.
        if(b.active&&!s.mouseClicked(x,y,0))throw new IllegalStateException("Control missed its displayed location: "+b.getMessage().getString());
        s.mouseReleased(x,y,0);
    }
    /** Sample the pixels that survived *all* layers. Compare with the real menu's empty-search frame,
     * not a hand-drawn reference image. Works with different palettes, translations and framebuffer scales.
     * Sampling at logical pixel centers makes the count independent of display DPI. */
    private record Probe(NativeImage frame,float scale,double gui,int left,int top){
        int pixel(int x,int y){return frame.getPixelRGBA((int)Math.floor((left+x+.5)*scale*gui),(int)Math.floor((top+y+.5)*scale*gui));}
        void detail(String name,int x,int y,int w,int h){
            // Flat canvas or bare slot interiors are not item art, slot bevels, or text.
            int first=pixel(x,y);for(int dy=0;dy<h;dy++)for(int dx=0;dx<w;dx++)if(pixel(x+dx,y+dy)!=first)return;
            throw new IllegalStateException("Framebuffer: flat "+name+" at "+x+","+y);
        }
        void differs(Probe empty,String name,int x,int y,int w,int h){
            int changes=0;for(int dy=0;dy<h;dy++)for(int dx=0;dx<w;dx++)if(pixel(x+dx,y+dy)!=empty.pixel(x+dx,y+dy))changes++;
            if(changes<3)throw new IllegalStateException("Framebuffer: missing "+name+" ("+changes+" changed pixels)");
        }
    }
    private static Probe probe(NativeImage img,Minecraft mc,EngineeringScreen s){
        int requested=100+25*Math.round((Math.clamp(ClientUiConfig.scale(),100,200)-100)/25f);
        float scale=Math.min(requested/100f,Math.min(s.width/310f,s.height/240f));
        return new Probe(img,scale,mc.getWindow().getGuiScale(),s.getGuiLeft(),s.getGuiTop());
    }
    private static void checkRecipePixels(Minecraft mc,EngineeringScreen s,String selected)throws Exception{
        try(var a=Files.newInputStream(folder.resolve("02-search-empty.png"));var empty=NativeImage.read(a);
            var b=Files.newInputStream(folder.resolve(selected+".png"));var ready=NativeImage.read(b)){
            if(empty.getWidth()!=ready.getWidth()||empty.getHeight()!=ready.getHeight())throw new IllegalStateException("Display resized mid-probe");
            var base=probe(empty,mc,s);var frame=probe(ready,mc,s);
            frame.detail("panel title bevel",16,2,6,6); // Left of top-right buttons, above title glyphs.
            frame.detail("empty part slot rim",89,136,18,18);
            frame.detail("empty inventory slot rim",73,158,18,18);
            frame.detail("result icon",126,49,14,14);frame.differs(base,"result icon",125,48,16,16);
            frame.differs(base,"result name",145,51,150,10);frame.differs(base,"materials heading",125,65,168,10);
            var parts=s.getMenu().selected().materials();
            if(parts.size()!=6)throw new IllegalStateException("Expected the fixture radio's six materials");
            for(int i=0;i<parts.size();i++){
                int x=125+(i%3)*58,y=76+(i/3)*27;
                frame.detail("material icon "+i,x+2,y+2,12,12); // Never count the slot border as an icon.
                frame.differs(base,"material icon "+i,x+2,y+2,12,12);
                frame.differs(base,"material count "+i,x+19,y+4,35,10);
            }
        }
    }
    private static void capture(Minecraft mc,String name)throws Exception{try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(folder.resolve(name+".png"));}}
}
