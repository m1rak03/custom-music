package ru.custommusic.testing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import ru.custommusic.*;
import ru.custommusic.client.*;
import java.nio.file.*;

@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class EngineeringUiSmoke {
    private static int stage,ticks,total;
    private static BlockPos pos;
    private static Path folder;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!Boolean.getBoolean("custommusic.engineeringSmoke"))return;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getOverlay()!=null||mc.getSingleplayerServer()==null)return;
        try{
            if(++total>1400)throw new IllegalStateException("GUI test timeout stage "+stage);
            if(stage==0){
                folder=mc.gameDirectory.toPath().resolve("engineering-captures");Files.createDirectories(folder);ClientModelChecks.verify(mc);pos=mc.player.blockPosition().offset(1,0,1);
                mc.getSingleplayerServer().execute(()->{
                    var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    p.serverLevel().setBlockAndUpdate(pos,CustomMusic.ENGINEERING.get().defaultBlockState());
                    p.getInventory().clearContent();
                    var key=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"radio");
                    var holder=p.serverLevel().getRecipeManager().byKey(key).orElseThrow();
                    var parts=((EngineeringRecipe)holder.value()).materials();
                    for(int i=0;i<parts.size();i++){
                        var part=parts.get(i);p.getInventory().setItem(i,part.ingredient().getItems()[0].copyWithCount(part.count()));
                    }
                    p.openMenu(new SimpleMenuProvider((id,inv,player)->new EngineeringMenu(id,inv,pos),Component.translatable("block.custommusic.engineering_table")),pos);
                });stage=1;ticks=0;return;
            }
            if(!(mc.screen instanceof EngineeringScreen screen))return;
            if(++ticks<25)return;ticks=0;
            var search=screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
            if(stage==1){if(!screen.getMenu().ready())throw new IllegalStateException("Client materials not synchronized");capture(mc,"01-ready");search.setValue("definitely_no_recipe");stage=2;return;}
            if(stage==2){capture(mc,"02-search-empty");long visible=screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).filter(b->b.visible&&b.getWidth()==106&&b.getMessage().getString().equals(new ItemStack(CustomMusic.RADIO_ITEM.get()).getHoverName().getString())).count();if(visible!=0)throw new IllegalStateException("Search did not filter");search.setValue("");
                Button category=screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).filter(b->b.getMessage().getString().equals(Component.translatable("engineering.custommusic.short.computers").getString())).findFirst().orElseThrow();category.onPress();stage=3;return;}
            if(stage==3){capture(mc,"03-empty-category");screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).filter(b->b.getMessage().getString().equals(Component.translatable("engineering.custommusic.short.computers").getString())).findFirst().orElseThrow().onPress();
                var craft=screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).filter(b->b.getMessage().getString().equals(Component.translatable("engineering.custommusic.craft").getString())).findFirst().orElseThrow();if(!craft.active)throw new IllegalStateException("Craft button disabled");craft.onPress();craft.onPress();stage=4;return;}
            if(stage==4){if(mc.player.getInventory().countItem(CustomMusic.RADIO_ITEM.get())!=1||screen.getMenu().ready()||screen.getMenu().selected().materials().stream().anyMatch(p->screen.getMenu().owned(p)!=0))throw new IllegalStateException("Craft result or duplicate protection failed");capture(mc,"04-crafted-missing");Files.writeString(folder.resolve("result.txt"),"PASS: textures, synchronized recipes, search, empty category, real GUI craft, double click protection and missing materials.");com.mojang.logging.LogUtils.getLogger().info("ENGINEERING_UI_SMOKE PASS");stage=5;mc.stop();}
        }catch(Exception ex){com.mojang.logging.LogUtils.getLogger().error("ENGINEERING_UI_SMOKE FAIL",ex);try{Files.writeString(mc.gameDirectory.toPath().resolve("engineering-failure.txt"),ex.toString());}catch(Exception ignored){}stage=5;mc.stop();}
    }
    private static void capture(Minecraft mc,String name)throws Exception{try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(folder.resolve(name+".png"));}}
}
