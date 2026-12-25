package ru.custommusic.client;
import org.cef.*;import org.cef.browser.*;import org.cef.handler.*;
public final class BrowserPopupRouter extends CefLifeSpanHandlerAdapter {
 private final CefLifeSpanHandler previous;private BrowserPopupRouter(CefLifeSpanHandler previous){this.previous=previous;}
 public static void install(Object wrapper)throws ReflectiveOperationException{CefClient client=(CefClient)wrapper.getClass().getMethod("getHandle").invoke(wrapper);var field=CefClient.class.getDeclaredField("lifeSpanHandler_");field.setAccessible(true);var old=(CefLifeSpanHandler)field.get(client);if(!(old instanceof BrowserPopupRouter))field.set(client,new BrowserPopupRouter(old));}
 public boolean onBeforePopup(CefBrowser browser,CefFrame frame,String url,String name){
  if(BrowserPopupDispatch.queueOwnedPopup(browser,url,BrowserScreen::ownerOf,BrowserScreen::acceptsPopupFrom,BrowserScreen::openPopup,task->net.minecraft.client.Minecraft.getInstance().execute(task)))return true;
  return previous!=null&&previous.onBeforePopup(browser,frame,url,name);
 }
 public void onAfterCreated(CefBrowser b){if(previous!=null)previous.onAfterCreated(b);}public void onAfterParentChanged(CefBrowser b){if(previous!=null)previous.onAfterParentChanged(b);}public boolean doClose(CefBrowser b){return previous!=null&&previous.doClose(b);}public void onBeforeClose(CefBrowser b){if(previous!=null)previous.onBeforeClose(b);}
}
