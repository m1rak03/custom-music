package ru.custommusic.testing;

import net.minecraft.client.Minecraft;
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
    private static int stage,ticks,total;
    private static Path folder;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!Boolean.getBoolean("custommusic.engineeringSmoke"))return;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getOverlay()!=null||mc.getSingleplayerServer()==null)return;
        try{
            if(++total>1400)throw new IllegalStateException("GUI test timeout stage "+stage);
            if(stage==0){
                folder=mc.gameDirectory.toPath().resolve("engineering-captures");Files.createDirectories(folder);ClientModelChecks.verify(mc);
                BlockPos pos=mc.player.blockPosition().offset(1,0,1);
                mc.getSingleplayerServer().execute(()->{
                    var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());var level=p.serverLevel();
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
            if(!(mc.screen instanceof EngineeringScreen screen)||++ticks<25)return;
            var search=screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
            String radio=new ItemStack(CustomMusic.RADIO_ITEM.get()).getHoverName().getString();
            var craft=button(screen,Component.translatable("engineering.custommusic.craft").getString());
            var category=button(screen,Component.translatable("engineering.custommusic.short.computers").getString());
            if(stage==1){
                if(!screen.getMenu().ready()||screen.getMenu().recipes.stream().anyMatch(r->CustomMusic.retiredCatalogueItem(r.value().result().getItem()))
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
                capture(mc,"04-radio-ready");click(screen,craft);click(screen,craft);step(5);return;
            }
            if(stage==5){
                if(mc.player.getInventory().countItem(CustomMusic.RADIO_ITEM.get())!=1||screen.getMenu().ready()||craft.active
                        ||screen.getMenu().selected().materials().stream().anyMatch(p->screen.getMenu().owned(p)!=0))
                    throw new IllegalStateException("Exact material debit or duplicate click protection failed");
                capture(mc,"05-crafted-missing");
                Files.writeString(folder.resolve("result.txt"),"PASS: ordinary native table opening, expected controls, material recipe synchronization, actual scaled category and recipe clicks, search, exact craft, double-click protection and missing-material UI.");
                com.mojang.logging.LogUtils.getLogger().info("ENGINEERING_UI_SMOKE PASS");step(6);mc.stop();
            }
        }catch(Exception ex){com.mojang.logging.LogUtils.getLogger().error("ENGINEERING_UI_SMOKE FAIL",ex);try{Files.writeString(mc.gameDirectory.toPath().resolve("engineering-failure.txt"),ex.toString());}catch(Exception ignored){}step(6);mc.stop();}
    }
    private static void step(int next){stage=next;ticks=0;}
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
    private static void capture(Minecraft mc,String name)throws Exception{try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(folder.resolve(name+".png"));}}
}
