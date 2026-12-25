package ru.custommusic.client;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class GameConsoleAttribution {
 @SubscribeEvent public static void tooltip(ItemTooltipEvent e){
  var item=e.getItemStack().getItem();
  if(Screen.hasShiftDown()&&(item==CustomMusic.AURORA_CONSOLE_ITEM.get()||item==CustomMusic.EMBER_CONSOLE_ITEM.get()||item==CustomMusic.CONSOLE_GAMEPAD.get()))
   e.getToolTip().add(Component.literal("by Naygiger"));
 }
}
