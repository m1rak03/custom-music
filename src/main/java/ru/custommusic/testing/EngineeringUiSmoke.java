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
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.components.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import com.sun.net.httpserver.HttpServer;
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
    private static final int DONE=99;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static BlockPos fixturePos;
    private static int displayIndex,displayTicks,displayFrames;
    private static boolean reopening;
    private static volatile boolean displayPlaced;
    private static volatile Throwable displaySetupError;
    private static HttpServer fixtureHttp;
    private static String fixtureUrl;
    private static int savedScale,savedGuiScale,cancelPass;
    private static CancelInit cancellation;
    /** Cancel exactly one disposable screen initialization, not any genuine player GUI. */
    public static final class CancelInit {
        final Class<?> screenType;boolean canceled;
        CancelInit(Class<?> target){screenType=target;}
        @SubscribeEvent public void onPre(ScreenEvent.Init.Pre event){
            if(!canceled&&screenType.isInstance(event.getScreen())){event.setCanceled(true);canceled=true;}
        }
    }
    private static int stage,ticks,total,frames;
    private static Path folder,world;
    private static boolean starting;
    @SubscribeEvent public static void frame(RenderFrameEvent.Post event){if(folder!=null&&stage<DONE){frames++;if(stage>=6)displayFrames++;}}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!Boolean.getBoolean("custommusic.engineeringSmoke")||stage==DONE)return;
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
                BlockPos pos=fixturePos=mc.player.blockPosition().offset(1,0,1);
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
            if(stage>=6){displaySmoke(mc);return;}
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
                Files.writeString(folder.resolve("engineering-result.txt"),"PASS: ordinary native table opening, expected controls, material recipe synchronization, actual framebuffer result icon, six material icons and counts, headings, frame and input/inventory slot wells (ready + missing), actual scaled category and recipe clicks, search, exact craft, double-click protection and missing-material UI.");
                LOG.info("ENGINEERING_UI_SMOKE engineering PASS; starting wired displays");
                savedScale=ClientUiConfig.scale();savedGuiScale=mc.options.guiScale().get();
                screen.onClose();
                // Default auto-scale can clamp both requested menu sizes to the very same value.
                // Small GUI units in this isolated root make the second render genuinely larger.
                mc.options.guiScale().set(1);mc.resizeDisplay();
                displayStep(6);return;
            }
        }catch(Exception|LinkageError ex){LOG.error("ENGINEERING_UI_SMOKE FAIL (stage={}, display={}, reopening={})",stage,displayIndex,reopening,ex);try{if(folder!=null)Files.writeString(folder.getParent().resolve("engineering-failure.txt"),"stage="+stage+", display="+displayIndex+", reopening="+reopening+"\n"+ex);}catch(Exception ignored){}finish(mc);}
    }
    private static void finish(Minecraft mc){
        if(fixtureHttp!=null){fixtureHttp.stop(0);fixtureHttp=null;}
        if(cancellation!=null){NeoForge.EVENT_BUS.unregister(cancellation);cancellation=null;}
        if(stage>=6&&stage<DONE){ClientUiConfig.apply(savedScale);mc.options.guiScale().set(savedGuiScale);mc.resizeDisplay();}
        step(DONE);mc.stop();
    }
    /** Actual block clicks, vanilla packets, native menu construction and rendered frames, no media downloads. */
    private static void displaySmoke(Minecraft mc)throws Exception {
        final var types=DisplayType.values();
        final boolean web=displayIndex==types.length;
        final String name=web?"web_display":types[displayIndex].id;
        if(++displayTicks>500)throw new IllegalStateException("Timed out waiting for "+name+" at stage "+stage+", screen="+mc.screen);
        if(stage==6){
            // Wait for the previous closing packet; re-use only the table's scratch block, never another world.
            if(mc.screen!=null)return;
            if(web&&fixtureHttp==null){
                fixtureHttp=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
                fixtureHttp.createContext("/fixture",exchange->{
                    byte[] page="<!doctype html><meta charset=utf-8><title>Offline web test</title><body>CustomMusic test</body>".getBytes(StandardCharsets.UTF_8);
                    try(exchange){exchange.getResponseHeaders().set("Content-Type","text/html; charset=utf-8");exchange.sendResponseHeaders(200,page.length);exchange.getResponseBody().write(page);}
                });
                fixtureHttp.start();fixtureUrl="http://127.0.0.1:"+fixtureHttp.getAddress().getPort()+"/fixture";
            }
            displayPlaced=false;displaySetupError=null;
            var server=mc.getSingleplayerServer();var playerId=mc.player.getUUID();
            BlockState state=web?CustomMusic.WEB_DISPLAY.get().defaultBlockState():CustomMusic.DISPLAYS.get(types[displayIndex]).get().defaultBlockState();
            LOG.info("ENGINEERING_UI_SMOKE placing {}",name);appendDisplay("placing "+name);
            server.execute(()->{
                try{
                    var player=server.getPlayerList().getPlayer(playerId);var level=player.serverLevel();
                    player.getInventory().clearContent();
                    level.setBlockAndUpdate(fixturePos,state);
                    if(web){
                        // Set the local URL and owner before any client watches the new wall. No Google / external media.
                        var wall=(WebDisplayEntity)level.getBlockEntity(fixturePos);wall.owner=playerId;wall.url=fixtureUrl;wall.sync();
                        ru.custommusic.network.WebDisplayNetworks.flush(level);
                        if(!wall.controller()||!wall.url.equals(fixtureUrl))throw new IllegalStateException("Invalid single-cell web fixture");
                    }else{
                        var entity=(DisplayEntity)level.getBlockEntity(fixturePos);entity.owner=playerId;entity.sync();
                    }
                    displayPlaced=true;
                }catch(Exception|LinkageError ex){displaySetupError=ex;}
            });
            displayStep(7);return;
        }
        if(displaySetupError!=null)throw new IllegalStateException("Could not place "+name,displaySetupError);
        if(stage==7){
            if(!displayPlaced||mc.screen!=null||!mc.player.getMainHandItem().isEmpty())return;
            if(web){if(!(mc.level.getBlockEntity(fixturePos) instanceof WebDisplayEntity wall)||!wall.controller()||!fixtureUrl.equals(wall.url))return;}
            else if(!(mc.level.getBlockEntity(fixturePos) instanceof DisplayEntity d)||!(d.getBlockState().getBlock() instanceof DisplayBlock b)||b.type!=types[displayIndex])return;
            LOG.info("ENGINEERING_UI_SMOKE click {} (reopen={},scale={})",name,reopening,ClientUiConfig.scale());
            appendDisplay("click "+name+" reopen="+reopening+" scale="+ClientUiConfig.scale());
            var shape=mc.level.getBlockState(fixturePos).getShape(mc.level,fixturePos,CollisionContext.of(mc.player));
            // Shape ray through the center of the NORTH-facing cabinet, safely above its physical knobs.
            Vec3 from=Vec3.atCenterOf(fixturePos).add(0,0,-2),to=Vec3.atCenterOf(fixturePos).add(0,0,2);
            BlockHitResult hit=shape.clip(from,to,fixturePos);
            if(hit==null||hit.getDirection()!=Direction.NORTH)throw new IllegalStateException("No real cabinet hit for "+name);
            if(web&&(cancelPass==1||cancelPass==2)){
                cancellation=new CancelInit(cancelPass==1?WebMenuScreen.class:WebControlScreen.class);
                NeoForge.EVENT_BUS.register(cancellation);
            }
            var result=mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit);
            if(result==net.minecraft.world.InteractionResult.FAIL)throw new IllegalStateException("Block click rejected: "+name);
            displayStep(8);return;
        }
        if(stage==8){
            if(displayTicks<40||displayFrames<3)return;
            String png="display-"+name+(reopening?"-reopened":cancelPass==3?"-recovered":"");
            // Remain in the real screen over several frames, including asynchronous web lease/host bootstrap.
            if(web){
                if(!(mc.screen instanceof WebMenuScreen screen)||!screen.getMenu().target.equals(fixturePos)||mc.player.containerMenu!=screen.getMenu()||!screen.getMenu().stillValid(mc.player))return;
                if(cancelPass==1||cancelPass==2){
                    if(cancellation==null||!cancellation.canceled)throw new IllegalStateException("Cancellation probe never fired (pass="+cancelPass+")");
                    NeoForge.EVENT_BUS.unregister(cancellation);cancellation=null;
                    String fallback="display-web-canceled-"+(cancelPass==1?"outer":"inner");
                    capture(mc,fallback);
                    try(var in=Files.newInputStream(folder.resolve(fallback+".png"));var img=NativeImage.read(in)){
                        // Fallback content must survive multiple real frames and be visible in the central area.
                        var check=new Probe(img,1,mc.getWindow().getGuiScale(),0,0);
                        int w=Math.min(screen.width-10,250);
                        check.detail("safe canceled init message",(screen.width-w)/2,Math.max(0,screen.height/2-24),w,48);
                    }
                    if(!screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0)||mc.screen==screen)throw new IllegalStateException("Escape failed after canceled init");
                    appendDisplay("PASS init cancellation "+fallback+".png; Escape safely closed menu");
                    cancelPass++;displayStep(9);return;
                }
                var wall=(WebDisplayEntity)mc.level.getBlockEntity(fixturePos);
                var browser=WebWallClient.browser(wall.surface);
                if(browser==null)return; // Wait for the actual host object after the lease, even with no native CEF.
                if(displayTicks<100)return;
                boolean mcefPresent=true;try{Class.forName("com.cinemamod.mcef.MCEF",false,EngineeringUiSmoke.class.getClassLoader());}
                catch(ClassNotFoundException absent){mcefPresent=false;}
                appendDisplay("holder reached browser host; MCEF="+mcefPresent+", native CEF opened="+browser.hasBrowser()+", status="+WebWallClient.error(wall.surface));
                capture(mc,png);
                try(var in=Files.newInputStream(folder.resolve(png+".png"));var img=NativeImage.read(in)){
                    float scale=scaleFor(screen.width,screen.height,360,270);
                    var check=new Probe(img,scale,mc.getWindow().getGuiScale(),0,0);
                    check.detail("web address field border and text",6,30,70,21);
                    check.detail("web toolbar controls",8,6,26,20);
                }
                screen.onClose();
            }else{
                if(!(mc.screen instanceof DisplayScreen screen)||!screen.getMenu().pos.equals(fixturePos)||mc.player.containerMenu!=screen.getMenu()||!screen.getMenu().stillValid(mc.player))return;
                if(screen.getMenu().display()==null)return;
                int expected=types[displayIndex]==DisplayType.CHANNELS?9:7;
                if(screen.children().stream().filter(Button.class::isInstance).count()!=expected)throw new IllegalStateException("Unexpected controls for "+name);
                capture(mc,png);
                try(var in=Files.newInputStream(folder.resolve(png+".png"));var img=NativeImage.read(in)){
                    float scale=scaleFor(screen.width,screen.height,250,240);
                    var check=new Probe(img,scale,mc.getWindow().getGuiScale(),screen.getGuiLeft(),screen.getGuiTop());
                    check.detail("display frame bevel",16,2,6,6);
                    check.detail("display status panel border",6,204,6,6);
                    check.detail("display status",10,211,200,9);
                }
                screen.onClose();
            }
            appendDisplay("PASS "+name+" "+png+".png");
            if(!reopening&&cancelPass==0&&(web||types[displayIndex]==DisplayType.MONITOR)){
                // Reopen the two likely "display" variants at enlarged native menu scale.
                if(!ClientUiConfig.apply(savedScale==200?100:200))throw new IllegalStateException("Could not adjust private fixture UI scale");
                reopening=true;displayStep(9);return;
            }
            if(reopening){if(!ClientUiConfig.apply(savedScale))throw new IllegalStateException("Could not restore private fixture UI scale");reopening=false;}
            if(web){
                if(cancelPass==0){cancelPass=1;displayStep(9);return;}
                Files.writeString(folder.resolve("result.txt"),"PASS: engineering real framebuffer + exact crafting; all six wired display menus and composite web menu opened through ordinary client right-click packets, and monitor and web menu safely reopened at a different scale. Both cancellable init paths survived rendering, Escape, and an ordinary recovery open. Web menu host and UI are checked, not Windows CEF playback. See display-progress.txt.");
                LOG.info("ENGINEERING_UI_SMOKE PASS (including display opens)");finish(mc);return;
            }
            displayIndex++;displayStep(6);return;
        }
        if(stage==9){if(mc.screen==null&&displayTicks>=3)displayStep(7);}
    }
    private static void displayStep(int next){step(next);displayTicks=0;displayFrames=0;}
    private static void appendDisplay(String message)throws Exception{Files.writeString(folder.resolve("display-progress.txt"),message+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}
    private static float scaleFor(int w,int h,int pw,int ph){int requested=100+25*Math.round((Math.clamp(ClientUiConfig.scale(),100,200)-100)/25f);return Math.min(requested/100f,Math.min(w/(float)pw,h/(float)ph));}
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
