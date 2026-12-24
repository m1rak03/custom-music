package ru.custommusic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

/** Non-blocking, localized toast. Emit only in the current player's authenticated session. */
final class UploadNotices{
 private static final UploadNoticeState state=new UploadNoticeState();
 private static final SystemToast.SystemToastId type=new SystemToast.SystemToastId(4500L);
 private static void sync(Minecraft mc){if(state.session(mc.getConnection(),mc.level,mc.player))SystemToast.forceHide(mc.getToasts(),type);}
 static void record(UploadNoticeState.Outcome outcome){var mc=Minecraft.getInstance();sync(mc);state.add(outcome);}
 static void tick(){
  var mc=Minecraft.getInstance();sync(mc);
  // Also bound the vanilla HUD queue if another toast or a hidden HUD delays display.
  if(mc.getToasts().getToast(SystemToast.class,type)!=null)return;
  var b=state.take(System.nanoTime());if(b==null)return;
  var body=Component.translatable("space.custommusic.events",b.confirmed(),b.unconfirmed(),b.stopped());
  mc.getToasts().addToast(SystemToast.multiline(mc,type,Component.translatable("space.custommusic.title"),body));
 }
 static void logout(){state.session(null,null,null);SystemToast.forceHide(Minecraft.getInstance().getToasts(),type);}
 private UploadNotices(){}
}
