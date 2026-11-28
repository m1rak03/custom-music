package ru.custommusic.mixin;
import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.cef.browser.CefRequestContext;import ru.custommusic.browser.GuestBrowserContext;
@Mixin(value=com.cinemamod.mcef.MCEFBrowser.class,remap=false)
public abstract class GuestBrowserMixin {
 @ModifyArg(method="<init>",at=@At(value="INVOKE",target="Lorg/cef/browser/CefBrowserOsr;<init>(Lorg/cef/CefClient;Ljava/lang/String;ZLorg/cef/browser/CefRequestContext;)V"),index=3)
 private static CefRequestContext custommusic$guest(CefRequestContext previous){if(!GuestBrowserContext.CREATING.get())return previous;var context=CefRequestContext.createContext(null);GuestBrowserContext.CREATED.set(context);return context;}
}
