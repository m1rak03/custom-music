package ru.custommusic.client;

/** Queues popup ownership checks without loading any optional CEF classes. */
final class BrowserPopupDispatch {
 private BrowserPopupDispatch(){}
 static <S,O> boolean queueOwnedPopup(S source,String url,java.util.function.Function<S,O> lookup,
     java.util.function.BiPredicate<O,S> active,java.util.function.BiConsumer<O,String> open,java.util.function.Consumer<Runnable> enqueue){
  O owner=lookup.apply(source);if(owner==null)return false;
  // Ownership may change between CEF's callback and the Minecraft
  // thread. Consume a stale owned popup rather than opening it elsewhere.
  enqueue.accept(()->{if(lookup.apply(source)==owner&&active.test(owner,source))open.accept(owner,url);});
  return true;
 }
}
