package ru.custommusic.client;
import org.cef.*;import org.cef.browser.*;import org.cef.handler.*;
public final class BrowserPopupRouter extends CefLifeSpanHandlerAdapter {
 private final CefLifeSpanHandler previous;private BrowserPopupRouter(CefLifeSpanHandler previous){this.previous=previous;}
 public static void install(Object wrapper)throws ReflectiveOperationException{CefClient client=(CefClient)wrapper.getClass().getMethod("getHandle").invoke(wrapper);var field=CefClient.class.getDeclaredField("lifeSpanHandler_");field.setAccessible(true);var old=(CefLifeSpanHandler)field.get(client);if(!(old instanceof BrowserPopupRouter))field.set(client,new BrowserPopupRouter(old));}
 public boolean onBeforePopup(CefBrowser browser,CefFrame frame,String url,String name){
  if(queueOwnedPopup(browser,url,BrowserScreen::ownerOf,BrowserScreen::acceptsPopupFrom,BrowserScreen::openPopup,task->net.minecraft.client.Minecraft.getInstance().execute(task)))return true;
  return previous!=null&&previous.onBeforePopup(browser,frame,url,name);
 }
 static <S,O> boolean queueOwnedPopup(S source,String url,java.util.function.Function<S,O> lookup,
     java.util.function.BiPredicate<O,S> active,java.util.function.BiConsumer<O,String> open,java.util.function.Consumer<Runnable> enqueue){
  O owner=lookup.apply(source);if(owner==null)return false;
  // Ownership may change between CEF's callback and the Minecraft
  // thread. Consume a stale owned popup rather than opening it elsewhere.
  enqueue.accept(()->{if(lookup.apply(source)==owner&&active.test(owner,source))open.accept(owner,url);});
  return true;
 }
 public void onAfterCreated(CefBrowser b){if(previous!=null)previous.onAfterCreated(b);}public void onAfterParentChanged(CefBrowser b){if(previous!=null)previous.onAfterParentChanged(b);}public boolean doClose(CefBrowser b){return previous!=null&&previous.doClose(b);}public void onBeforeClose(CefBrowser b){if(previous!=null)previous.onBeforeClose(b);}
}
