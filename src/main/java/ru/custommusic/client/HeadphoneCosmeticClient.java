package ru.custommusic.client;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import ru.custommusic.*;
/** Model overrides remain client-side. Only specific owner-approved cosmetics have attribution. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class HeadphoneCosmeticClient {
 private HeadphoneCosmeticClient(){}
 @EventBusSubscriber(modid=CustomMusic.ID,bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
 public static final class Models{
  @SubscribeEvent public static void register(FMLClientSetupEvent e){
   e.enqueueWork(()->ItemProperties.register(CustomMusic.HEADPHONES.get(),ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"shower_head"),
       (stack,level,entity,seed)->HeadphonesItem.skin(stack)==HeadphoneFinish.Style.SHOWER_HEAD?1f:0f));
  }
 }
 @SubscribeEvent public static void tooltip(ItemTooltipEvent e){
  var stack=e.getItemStack();if(!stack.is(CustomMusic.HEADPHONES.get()))return;
  var style=HeadphonesItem.skin(stack);if(style==HeadphoneFinish.Style.STANDARD)return;
  e.getToolTip().add(Component.translatable("cosmetic.custommusic.shower_head").withStyle(ChatFormatting.AQUA));
  if(Screen.hasShiftDown()&&style.author()!=null)e.getToolTip().add(Component.literal("by "+style.author()).withStyle(ChatFormatting.GRAY));
  else e.getToolTip().add(Component.translatable("cosmetic.custommusic.credit_hint").withStyle(ChatFormatting.DARK_GRAY));
 }
}
